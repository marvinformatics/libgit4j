package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.Optional;
import java.util.function.Function;

/**
 * A submodule of a repository ({@code git_submodule}, git2-rs {@code Submodule}). It needs no
 * closing: each method looks it up by name, so it sees the current {@code .gitmodules} and config.
 */
public final class Submodule {

  private final Repository repository;
  private final String name;

  Submodule(Repository repository, String name) {
    this.repository = repository;
    this.name = name;
  }

  /** The key in {@code .gitmodules}, as in {@code submodule.<name>.*}. */
  public String name() {
    return name;
  }

  /** The working tree, relative to the parent's. */
  public String path() {
    return withLookedUpSubmodule(sm -> Native.readCStringOrNull(git2().git_submodule_path(sm)));
  }

  /**
   * The URL the next {@link #update} clones from: {@code submodule.<name>.url} from the config, else
   * the one in {@code .gitmodules}.
   */
  public String url() {
    try (Config config = repository.config()) {
      return config
          .get("submodule." + name + ".url")
          .orElseGet(
              () -> withLookedUpSubmodule(sm -> Native.readCStringOrNull(git2().git_submodule_url(sm))));
    }
  }

  /** The commit the parent's HEAD records; empty if none. */
  public Optional<Oid> headId() {
    return Optional.ofNullable(
        withLookedUpSubmodule(sm -> Native.toOidOrNull(git2().git_submodule_head_id(sm))));
  }

  /** The commit checked out in the submodule; empty if it is not cloned. */
  public Optional<Oid> workTreeId() {
    return Optional.ofNullable(
        withLookedUpSubmodule(sm -> Native.toOidOrNull(git2().git_submodule_wd_id(sm))));
  }

  /** {@code git submodule init}, replacing a configured URL only if {@code overwrite}. */
  public void init(boolean overwrite) {
    withLookedUpSubmodule(sm -> Native.check(git2().git_submodule_init(sm, overwrite ? 1 : 0)));
  }

  /** {@link #update(FetchOptions)} with default options. */
  public void update() {
    update(new FetchOptions());
  }

  /**
   * {@code git submodule update --init}, without recursing. Credentials go only to the origin of the
   * parent's {@code origin} remote, and nowhere without one. Before a retry, and when the update fails
   * for good, whatever it created in the submodule's path and in {@code .git/modules/<path>} is
   * removed.
   *
   * @throws IllegalStateException if the submodule's path would put its git directory outside the
   *     parent's {@code modules} directory
   * @throws GitException {@link ErrorCode#NOT_FOUND} if the submodule has no URL; {@link
   *     ErrorCode#EXISTS}, like {@code git submodule update}, if the
   *     submodule is not cloned yet and its path is neither absent nor an empty directory; {@link
   *     ErrorCode#NOT_SUPPORTED} if the submodule URL is a local path or a
   *     {@code file://} URL and {@link FetchOptions#allowFileProtocol} is not set; {@link
   *     ErrorCode#AUTH} if credentials are rejected or refused; see {@link
   *     GitException#isTransientNetworkFailure()} and {@link GitException#isCancelled()}
   */
  public void update(FetchOptions options) {
    boolean alreadyCloned = workTreeId().isPresent();
    String path = path();
    Path workTree = repository.workTree().orElseThrow().resolve(path);
    Path modules = repository.gitDir().resolve("modules").normalize();
    Path gitdir = modules.resolve(path).normalize();
    if (!gitdir.startsWith(modules) || gitdir.equals(modules)) {
      throw new IllegalStateException("Submodule path escapes " + modules + ": " + path);
    }
    if (!alreadyCloned) {
      Directories.requireAbsentOrEmpty(workTree);
    }
    boolean workTreeExisted = Files.exists(workTree, LinkOption.NOFOLLOW_LINKS);
    boolean gitdirExisted = Files.exists(gitdir, LinkOption.NOFOLLOW_LINKS);
    String credentialUrl;
    try (Config config = repository.config()) {
      credentialUrl = config.get("remote.origin.url").orElse(null);
    }
    String submoduleUrl = url();
    if (submoduleUrl == null) {
      throw new GitException(
          ErrorCode.NOT_FOUND, ErrorClass.SUBMODULE, "no URL found for " + this + " at path '" + path + "'", false);
    }
    boolean relative = submoduleUrl.startsWith("./") || submoduleUrl.startsWith("../");
    boolean local = relative ? credentialUrl == null || Urls.isLocal(credentialUrl) : Urls.isLocal(submoduleUrl);
    if (local && !options.allowFileProtocol()) {
      throw new GitException(
          ErrorCode.NOT_SUPPORTED,
          ErrorClass.SUBMODULE,
          "transport 'file' not allowed for " + this + " at " + Urls.redact(submoduleUrl)
              + "; allow it with FetchOptions.allowFileProtocol(true), like git -c protocol.file.allow=always",
          false);
    }
    Runnable removeWhatThisUpdateCreated =
        () -> {
          if (!alreadyCloned) {
            Directories.removeWhatWasCreated(workTree, workTreeExisted);
            if (!gitdirExisted) {
              Directories.removeWhatWasCreated(gitdir, false);
            }
          }
        };
    try {
      NetworkOperationRunner.runWithRetriesAndLogging(
          new Operation.SubmoduleUpdate(name, submoduleUrl, headId().orElse(null), options.depth()),
          options,
          runner -> withLookedUpSubmodule(sm -> updateOnce(sm, options, runner, credentialUrl)),
          removeWhatThisUpdateCreated);
    } catch (RuntimeException | Error failure) {
      Directories.cleanUpAfter(failure, removeWhatThisUpdateCreated);
      throw failure;
    }
  }

  private Void updateOnce(
      MemorySegment submodule,
      FetchOptions options,
      NetworkOperationRunner runner,
      String credentialUrl) {
    NetworkCall.run(
        options,
        runner,
        credentialUrl,
        (arena, callbacks) -> {
          MemorySegment updateOptions = git2().git_submodule_update_options$allocate(arena);
          Native.check(
              git2()
                  .git_submodule_update_options_init(
                      updateOptions, git2().GIT_SUBMODULE_UPDATE_OPTIONS_VERSION()));
          callbacks.fetchOptions(git2().git_submodule_update_options$fetch_opts(updateOptions));
          callbacks.installCheckoutProgress(
              git2().git_submodule_update_options$checkout_opts(updateOptions));
          return git2().git_submodule_update(submodule, 1, updateOptions);
        });
    return null;
  }

  @Override
  public String toString() {
    return "submodule " + name;
  }

  private <T> T withLookedUpSubmodule(Function<MemorySegment, T> action) {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = Native.allocateOutPointer(arena);
      Native.check(
          git2().git_submodule_lookup(out, repository.requireOpenPointer(), arena.allocateFrom(name)));
      MemorySegment submodule = Native.readPointer(out);
      try {
        return action.apply(submodule);
      } finally {
        git2().git_submodule_free(submodule);
      }
    }
  }
}
