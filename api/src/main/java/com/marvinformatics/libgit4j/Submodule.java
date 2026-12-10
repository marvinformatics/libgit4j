package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.internal.ffi.git2_h.GIT_SUBMODULE_UPDATE_OPTIONS_VERSION;
import static com.marvinformatics.libgit4j.internal.ffi.git2_h.git_submodule_free;
import static com.marvinformatics.libgit4j.internal.ffi.git2_h.git_submodule_head_id;
import static com.marvinformatics.libgit4j.internal.ffi.git2_h.git_submodule_init;
import static com.marvinformatics.libgit4j.internal.ffi.git2_h.git_submodule_lookup;
import static com.marvinformatics.libgit4j.internal.ffi.git2_h.git_submodule_path;
import static com.marvinformatics.libgit4j.internal.ffi.git2_h.git_submodule_update;
import static com.marvinformatics.libgit4j.internal.ffi.git2_h.git_submodule_update_options_init;
import static com.marvinformatics.libgit4j.internal.ffi.git2_h.git_submodule_url;
import static com.marvinformatics.libgit4j.internal.ffi.git2_h.git_submodule_wd_id;

import com.marvinformatics.libgit4j.internal.ffi.git_submodule_update_options;
import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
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
    return lookup(sm -> Native.string(git_submodule_path(sm)));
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
          .orElseGet(() -> lookup(sm -> Native.string(git_submodule_url(sm))));
    }
  }

  /** Returns the commit the parent's HEAD records for this submodule; empty if HEAD has none. */
  public Optional<Oid> headId() {
    return Optional.ofNullable(lookup(sm -> Native.oid(git_submodule_head_id(sm))));
  }

  /** Returns the commit checked out in the submodule's working directory; empty if it is not cloned. */
  public Optional<Oid> workdirId() {
    return Optional.ofNullable(lookup(sm -> Native.oid(git_submodule_wd_id(sm))));
  }

  /**
   * Copies the submodule's URL from {@code .gitmodules} into the repository config, like {@code git
   * submodule init}.
   *
   * @param overwrite replace a URL that is already configured
   */
  public void init(boolean overwrite) {
    lookup(sm -> Native.check(git_submodule_init(sm, overwrite ? 1 : 0)));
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
   * interrupt. Before a retry, whatever the failed attempt cloned is removed.
   *
   * @throws GitException {@link ErrorCode#AUTH} if credentials are rejected; see {@link
   *     GitException#isNetwork()} and {@link GitException#isCancelled()}
   */
  public void update(FetchOptions options) {
    boolean cloned = workdirId().isPresent();
    Path workdir = repository.workdir().orElseThrow().resolve(path());
    Path gitdir = repository.path().resolve("modules").resolve(name);
    Operation operation =
        new Operation(
            Operation.Kind.SUBMODULE_UPDATE,
            url(),
            headId().map(Oid::toString).orElse(null),
            repository.objectFormat(),
            options.depth(),
            name);
    Reporting.run(
        operation,
        options,
        reporting -> lookup(sm -> updateOnce(sm, options, reporting)),
        () -> {
          if (!cloned) {
            Reporting.deleteContents(workdir);
            Reporting.deleteContents(gitdir);
          }
        });
  }

  private int updateOnce(MemorySegment submodule, FetchOptions options, Reporting reporting) {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment updateOptions = git_submodule_update_options.allocate(arena);
      Native.check(
          git_submodule_update_options_init(updateOptions, GIT_SUBMODULE_UPDATE_OPTIONS_VERSION()));
      RemoteCallbacks callbacks =
          options.applyTo(git_submodule_update_options.fetch_opts(updateOptions), arena, reporting);
      callbacks.installCheckoutProgress(git_submodule_update_options.checkout_opts(updateOptions));
      return callbacks.finish(git_submodule_update(submodule, 1, updateOptions));
    }
  }

  @Override
  public String toString() {
    return "submodule " + name;
  }

  private <T> T lookup(Function<MemorySegment, T> action) {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = Native.out(arena);
      Native.check(
          git_submodule_lookup(out, repository.pointer(), arena.allocateFrom(name)));
      MemorySegment submodule = Native.pointer(out);
      try {
        return action.apply(submodule);
      } finally {
        git_submodule_free(submodule);
      }
    }
  }
}
