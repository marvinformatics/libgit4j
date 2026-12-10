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
 * A submodule of a repository, as listed by {@link Repository#submodules()} and {@code git submodule
 * status}.
 *
 * <p>A {@code Submodule} holds no native memory and needs no closing: each method looks the
 * submodule up by name when it runs, so it always sees the current {@code .gitmodules} and config,
 * for example a {@code submodule.<name>.url} set through {@link Repository#config()}. Corresponds to
 * libgit2's {@code git_submodule} and git2-rs {@code Submodule}.
 */
public final class Submodule {

  private final Repository repository;
  private final String name;

  Submodule(Repository repository, String name) {
    this.repository = repository;
    this.name = name;
  }

  /**
   * Returns the submodule's name.
   *
   * @return the key in {@code .gitmodules}, as in {@code submodule.<name>.*}
   */
  public String name() {
    return name;
  }

  /**
   * Returns where the submodule is checked out.
   *
   * @return the submodule's working tree, relative to the parent's working tree
   */
  public String path() {
    return withLookedUpSubmodule(sm -> Native.readCStringOrNull(git2().git_submodule_path(sm)));
  }

  /**
   * Returns the URL the next {@link #update} clones from. It is {@code submodule.<name>.url} from the
   * repository config if that key is set, which {@link #init} or an update does. If it is not set,
   * it is the URL in {@code .gitmodules}.
   *
   * @return the URL the submodule is cloned from
   */
  public String url() {
    try (Config config = repository.config()) {
      return config
          .get("submodule." + name + ".url")
          .orElseGet(
              () -> withLookedUpSubmodule(sm -> Native.readCStringOrNull(git2().git_submodule_url(sm))));
    }
  }

  /**
   * Returns the commit the parent's HEAD records for this submodule.
   *
   * @return the recorded commit; empty if HEAD has none
   */
  public Optional<Oid> headId() {
    return Optional.ofNullable(
        withLookedUpSubmodule(sm -> Native.toOidOrNull(git2().git_submodule_head_id(sm))));
  }

  /**
   * Returns the commit checked out in the submodule's working tree.
   *
   * @return the checked-out commit; empty if the submodule is not cloned
   */
  public Optional<Oid> workTreeId() {
    return Optional.ofNullable(
        withLookedUpSubmodule(sm -> Native.toOidOrNull(git2().git_submodule_wd_id(sm))));
  }

  /**
   * Copies the submodule's URL from {@code .gitmodules} into the repository config, like {@code git
   * submodule init}.
   *
   * @param overwrite replace a URL that is already configured
   */
  public void init(boolean overwrite) {
    withLookedUpSubmodule(sm -> Native.check(git2().git_submodule_init(sm, overwrite ? 1 : 0)));
  }

  /**
   * Clones the submodule if needed and checks out the commit the parent records, with default
   * options; see {@link #update(FetchOptions)}.
   *
   * @throws GitException see {@link #update(FetchOptions)}
   */
  public void update() {
    update(new FetchOptions());
  }

  /**
   * Clones the submodule if needed and checks out the commit the parent records, like {@code git
   * submodule update --init}. It does not recurse into the submodule's own submodules. The options
   * apply to the submodule's fetch, including credentials, retries, logging and cancellation by thread
   * interrupt. Credentials go only to the origin (scheme, host and port) of the parent's {@code
   * origin} remote, never to a submodule hosted elsewhere; without an {@code origin} remote they are
   * sent nowhere. Before a retry, whatever the failed attempt cloned is removed.
   *
   * @param options the fetch options
   * @throws IllegalStateException if the submodule's path would put its git directory outside the
   *     parent's {@code modules} directory
   * @throws GitException {@link ErrorCode#NOT_SUPPORTED} if the submodule URL is a local path or a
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
    boolean gitdirExisted = Files.exists(gitdir, LinkOption.NOFOLLOW_LINKS);
    String credentialUrl;
    try (Config config = repository.config()) {
      credentialUrl = config.get("remote.origin.url").orElse(null);
    }
    String submoduleUrl = url();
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
    NetworkOperationRunner.runWithRetriesAndLogging(
        new Operation.SubmoduleUpdate(name, url(), headId().orElse(null), options.depth()),
        options,
        runner -> withLookedUpSubmodule(sm -> updateOnce(sm, options, runner, credentialUrl)),
        () -> {
          if (!alreadyCloned) {
            Directories.deleteContents(workTree);
            if (!gitdirExisted) {
              Directories.deleteContents(gitdir);
            }
          }
        });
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
