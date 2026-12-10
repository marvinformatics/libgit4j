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

  /** Returns the submodule's name, the key in {@code .gitmodules} ({@code submodule.<name>.*}). */
  public String name() {
    return name;
  }

  /** Returns the path of the submodule's working directory, relative to the parent's working directory. */
  public String path() {
    return lookup(sm -> Native.string(git2().git_submodule_path(sm)));
  }

  /**
   * Returns the URL the next {@link #update} clones from: {@code submodule.<name>.url} from the
   * repository config once the submodule is initialized or the key is set, otherwise the URL in
   * {@code .gitmodules}.
   */
  public String url() {
    try (Config config = repository.config()) {
      return config
          .get("submodule." + name + ".url")
          .orElseGet(() -> lookup(sm -> Native.string(git2().git_submodule_url(sm))));
    }
  }

  /** Returns the commit the parent's HEAD records for this submodule; empty if HEAD has none. */
  public Optional<Oid> headId() {
    return Optional.ofNullable(lookup(sm -> Native.oid(git2().git_submodule_head_id(sm))));
  }

  /** Returns the commit checked out in the submodule's working directory; empty if it is not cloned. */
  public Optional<Oid> workdirId() {
    return Optional.ofNullable(lookup(sm -> Native.oid(git2().git_submodule_wd_id(sm))));
  }

  /**
   * Copies the submodule's URL from {@code .gitmodules} into the repository config, like {@code git
   * submodule init}.
   *
   * @param overwrite replace a URL that is already configured
   */
  public void init(boolean overwrite) {
    lookup(sm -> Native.check(git2().git_submodule_init(sm, overwrite ? 1 : 0)));
  }

  /**
   * Clones the submodule if needed and checks out the commit the parent records, with default
   * options; see {@link #update(FetchOptions)}.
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
   * @throws GitException {@link ErrorCode#AUTH} if credentials are rejected or refused; see {@link
   *     GitException#isNetwork()} and {@link GitException#isCancelled()}
   */
  public void update(FetchOptions options) {
    boolean cloned = workdirId().isPresent();
    String path = path();
    Path workdir = repository.workdir().orElseThrow().resolve(path);
    Path modules = repository.path().resolve("modules").normalize();
    Path gitdir = modules.resolve(path).normalize();
    if (!gitdir.startsWith(modules) || gitdir.equals(modules)) {
      throw new IllegalStateException("Submodule path escapes " + modules + ": " + path);
    }
    boolean gitdirExisted = Files.exists(gitdir, LinkOption.NOFOLLOW_LINKS);
    String credentialUrl;
    try (Config config = repository.config()) {
      credentialUrl = config.get("remote.origin.url").orElse(null);
    }
    Reporting.run(
        new Operation.SubmoduleUpdate(name, url(), headId().orElse(null), options.depth()),
        options,
        reporting -> lookup(sm -> updateOnce(sm, options, reporting, credentialUrl)),
        () -> {
          if (!cloned) {
            Directories.deleteContents(workdir);
            if (!gitdirExisted) {
              Directories.deleteContents(gitdir);
            }
          }
        });
  }

  private Void updateOnce(
      MemorySegment submodule, FetchOptions options, Reporting reporting, String credentialUrl) {
    NetworkCall.run(
        options,
        reporting,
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

  private <T> T lookup(Function<MemorySegment, T> action) {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = Native.out(arena);
      Native.check(
          git2().git_submodule_lookup(out, repository.pointer(), arena.allocateFrom(name)));
      MemorySegment submodule = Native.pointer(out);
      try {
        return action.apply(submodule);
      } finally {
        git2().git_submodule_free(submodule);
      }
    }
  }
}
