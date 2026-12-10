package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.internal.ffi.git2_h.GIT_CLONE_OPTIONS_VERSION;
import static com.marvinformatics.libgit4j.internal.ffi.git2_h.git_checkout_tree;
import static com.marvinformatics.libgit4j.internal.ffi.git2_h.git_clone;
import static com.marvinformatics.libgit4j.internal.ffi.git2_h.git_clone_options_init;
import static com.marvinformatics.libgit4j.internal.ffi.git2_h.GIT_DIRECTION_FETCH;
import static com.marvinformatics.libgit4j.internal.ffi.git2_h.git_remote_connect;
import static com.marvinformatics.libgit4j.internal.ffi.git2_h.git_remote_create;
import static com.marvinformatics.libgit4j.internal.ffi.git2_h.git_remote_create_detached;
import static com.marvinformatics.libgit4j.internal.ffi.git2_h.git_remote_disconnect;
import static com.marvinformatics.libgit4j.internal.ffi.git2_h.git_remote_free;
import static com.marvinformatics.libgit4j.internal.ffi.git2_h.git_remote_oid_type;
import static java.lang.foreign.ValueLayout.JAVA_INT;
import static com.marvinformatics.libgit4j.internal.ffi.git2_h.git_remote_lookup;
import static com.marvinformatics.libgit4j.internal.ffi.git2_h.git_repository_config;
import static com.marvinformatics.libgit4j.internal.ffi.git2_h.git_repository_free;
import static com.marvinformatics.libgit4j.internal.ffi.git2_h.git_repository_head;
import static com.marvinformatics.libgit4j.internal.ffi.git2_h.git_repository_init_ext;
import static com.marvinformatics.libgit4j.internal.ffi.git2_h.git_repository_is_bare;
import static com.marvinformatics.libgit4j.internal.ffi.git2_h.git_repository_is_shallow;
import static com.marvinformatics.libgit4j.internal.ffi.git2_h.git_repository_oid_type;
import static com.marvinformatics.libgit4j.internal.ffi.git2_h.git_repository_open;
import static com.marvinformatics.libgit4j.internal.ffi.git2_h.git_repository_path;
import static com.marvinformatics.libgit4j.internal.ffi.git2_h.git_repository_set_head_detached;
import static com.marvinformatics.libgit4j.internal.ffi.git2_h.git_repository_workdir;
import static com.marvinformatics.libgit4j.internal.ffi.git2_h.git_revparse_single;
import static com.marvinformatics.libgit4j.internal.ffi.git2_h.git_submodule_foreach;

import com.marvinformatics.libgit4j.internal.ffi.git_clone_options;
import com.marvinformatics.libgit4j.internal.ffi.git_fetch_options;
import com.marvinformatics.libgit4j.internal.ffi.git_repository_create_cb;
import com.marvinformatics.libgit4j.internal.ffi.git_submodule_cb;
import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * A git repository opened through libgit2.
 *
 * <p>Close it when done. Closing also frees every handle created from it ({@link Remote}, {@link
 * GitObject}, {@link Commit}, {@link Reference}, {@link Config}) that is still open, so those only
 * need closing to release memory early. After close, every handle from this repository throws
 * {@link IllegalStateException}.
 *
 * <p>Not thread-safe: use a repository and its handles from one thread at a time. Two threads may
 * open the same path as two {@code Repository} instances.
 *
 * <p>The object format (SHA-1 or SHA-256) is detected when opening or cloning; only {@link
 * InitOptions#objectFormat} chooses it. Corresponds to libgit2's {@code git_repository} and git2-rs
 * {@code Repository}.
 */
public final class Repository extends NativeHandle {

  private final Set<NativeHandle> handles = new LinkedHashSet<>();

  private Repository(MemorySegment pointer) {
    super(pointer, null, ptr -> git_repository_free(ptr));
  }

  /**
   * Creates an empty non-bare SHA-1 repository, like {@code git init <path>}, creating missing
   * directories.
   *
   * @throws GitException if the directory cannot be created or written
   */
  public static Repository init(Path path) {
    return init(path, new InitOptions());
  }

  /**
   * Creates an empty repository with the given options, like {@code git init [--bare]
   * [--object-format=<format>] [--initial-branch=<name>] <path>}.
   *
   * @throws GitException if the directory cannot be created or written
   */
  public static Repository init(Path path, InitOptions options) {
    Libgit2.init();
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = Native.out(arena);
      Native.check(
          git_repository_init_ext(out, arena.allocateFrom(path.toString()), options.toNative(arena)));
      return new Repository(Native.pointer(out));
    }
  }

  /**
   * Opens an existing repository: a working directory containing {@code .git}, or a bare repository
   * directory. Does not search parent directories.
   *
   * @throws GitException {@link ErrorCode#NOT_FOUND} if {@code path} is not a repository
   */
  public static Repository open(Path path) {
    Libgit2.init();
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = Native.out(arena);
      Native.check(git_repository_open(out, arena.allocateFrom(path.toString())));
      return new Repository(Native.pointer(out));
    }
  }

  /**
   * Clones {@code url} into {@code path} with default options, like {@code git clone <url> <path>}.
   * Use {@link CloneBuilder} for depth, a revision, credentials or a bare clone.
   *
   * @throws GitException see {@link CloneBuilder#clone(String, Path)}
   */
  public static Repository clone(String url, Path path) {
    return new CloneBuilder().clone(url, path);
  }

  static Repository cloneWith(
      String url, Path path, boolean bare, String branch, FetchOptions fetch, Reporting reporting) {
    Libgit2.init();
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment options = git_clone_options.allocate(arena);
      Native.check(git_clone_options_init(options, GIT_CLONE_OPTIONS_VERSION()));
      git_clone_options.bare(options, bare ? 1 : 0);
      if (branch != null) {
        git_clone_options.checkout_branch(options, arena.allocateFrom(branch));
      }
      if (fetch.depth() > 0) {
        createWithRemoteFormat(options, remoteFormat(url, fetch, reporting, arena), bare, arena);
      }
      RemoteCallbacks callbacks =
          fetch.applyTo(git_clone_options.fetch_opts(options), arena, reporting);
      callbacks.installCheckoutProgress(git_clone_options.checkout_opts(options));
      MemorySegment out = Native.out(arena);
      callbacks.finish(
          git_clone(out, arena.allocateFrom(url), arena.allocateFrom(path.toString()), options));
      return new Repository(Native.pointer(out));
    }
  }

  /*
   * libgit2 2.0.0-rc.1 switches a cloned repository to the remote's object format after loading
   * its shallow file as SHA-1, so a shallow SHA-256 clone fails with "invalid parent OID". Creating
   * the repository in the remote's format up front avoids the switch.
   */
  private static void createWithRemoteFormat(
      MemorySegment cloneOptions, ObjectFormat format, boolean bare, Arena arena) {
    MemorySegment initOptions = new InitOptions().bare(bare).objectFormat(format).toNative(arena);
    git_repository_create_cb.Function create =
        (out, path, isBare, payload) -> git_repository_init_ext(out, path, initOptions);
    git_clone_options.repository_cb(cloneOptions, git_repository_create_cb.allocate(create, arena));
  }

  private static ObjectFormat remoteFormat(
      String url, FetchOptions fetch, Reporting reporting, Arena arena) {
    MemorySegment out = Native.out(arena);
    Native.check(git_remote_create_detached(out, arena.allocateFrom(url)));
    MemorySegment remote = Native.pointer(out);
    try {
      MemorySegment fetchOptions = git_fetch_options.allocate(arena);
      RemoteCallbacks callbacks = fetch.applyTo(fetchOptions, arena, reporting);
      callbacks.finish(
          git_remote_connect(
              remote,
              GIT_DIRECTION_FETCH(),
              git_fetch_options.callbacks(fetchOptions),
              MemorySegment.NULL,
              MemorySegment.NULL));
      MemorySegment oidType = arena.allocate(JAVA_INT);
      Native.check(git_remote_oid_type(oidType, remote));
      return ObjectFormat.fromOidType(oidType.get(JAVA_INT, 0));
    } finally {
      git_remote_disconnect(remote);
      git_remote_free(remote);
    }
  }

  /** Returns whether ids are SHA-1 or SHA-256, like {@code git rev-parse --show-object-format}. */
  public ObjectFormat objectFormat() {
    return ObjectFormat.fromOidType(git_repository_oid_type(pointer()));
  }

  /** Returns whether the repository has no working directory, like {@code git rev-parse --is-bare-repository}. */
  public boolean isBare() {
    return git_repository_is_bare(pointer()) == 1;
  }

  /** Returns whether history is truncated by a depth-limited fetch, like {@code git rev-parse --is-shallow-repository}. */
  public boolean isShallow() {
    return Native.check(git_repository_is_shallow(pointer())) == 1;
  }

  /** Returns the {@code .git} directory, or the repository directory if bare, like {@code git rev-parse --git-dir}. */
  public Path path() {
    return Path.of(Native.string(git_repository_path(pointer())));
  }

  /** Returns the working directory, like {@code git rev-parse --show-toplevel}; empty if bare. */
  public Optional<Path> workdir() {
    return Optional.ofNullable(Native.string(git_repository_workdir(pointer()))).map(Path::of);
  }

  /**
   * Returns the reference HEAD resolves to, such as {@code refs/heads/main}, or HEAD itself when
   * detached. The reference is owned by this repository.
   *
   * @throws GitException {@link ErrorCode#UNBORN_BRANCH} if the branch has no commits yet
   */
  public Reference head() {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = Native.out(arena);
      Native.check(git_repository_head(out, pointer()));
      return new Reference(Native.pointer(out), this);
    }
  }

  /**
   * Resolves a revision to an object, like {@code git rev-parse <spec>}: full or abbreviated ids,
   * branch and tag names, {@code origin/<branch>}, {@code HEAD~2}, {@code <id>^{commit}} and the
   * other forms in {@code gitrevisions(7)}. The object is owned by this repository.
   *
   * @throws GitException {@link ErrorCode#NOT_FOUND} if nothing matches, {@link
   *     ErrorCode#AMBIGUOUS} if an abbreviated id matches several objects, {@link
   *     ErrorCode#INVALID_SPEC} if {@code spec} is malformed
   */
  public GitObject revParse(String spec) {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = Native.out(arena);
      Native.check(git_revparse_single(out, pointer(), arena.allocateFrom(spec)));
      return new GitObject(Native.pointer(out), this);
    }
  }

  /**
   * Adds a remote with the default fetch refspec, like {@code git remote add <name> <url>}. The remote
   * is owned by this repository.
   *
   * @throws GitException {@link ErrorCode#EXISTS} if a remote with that name exists, {@link
   *     ErrorCode#INVALID_SPEC} if the name is not valid
   */
  public Remote addRemote(String name, String url) {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = Native.out(arena);
      Native.check(
          git_remote_create(out, pointer(), arena.allocateFrom(name), arena.allocateFrom(url)));
      return new Remote(Native.pointer(out), this);
    }
  }

  /**
   * Looks up a configured remote by name. The remote is owned by this repository.
   *
   * @throws GitException {@link ErrorCode#NOT_FOUND} if there is no such remote
   */
  public Remote findRemote(String name) {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = Native.out(arena);
      Native.check(git_remote_lookup(out, pointer(), arena.allocateFrom(name)));
      return new Remote(Native.pointer(out), this);
    }
  }

  /**
   * Updates the working directory and index to match {@code treeish} with a safe checkout; see {@link
   * #checkoutTree(GitObject, CheckoutOptions)}.
   *
   * @throws GitException {@link ErrorCode#CONFLICT} if local changes are in the way, {@link
   *     ErrorCode#BARE_REPO} in a bare repository
   */
  public void checkoutTree(GitObject treeish) {
    checkoutTree(treeish, new CheckoutOptions());
  }

  /**
   * Updates the working directory and index to match {@code treeish} (a commit, tag or tree) without
   * moving HEAD, like {@code git checkout <treeish> -- .}. Pair it with {@link #setHeadDetached} to
   * check out a detached commit.
   *
   * @throws GitException {@link ErrorCode#CONFLICT} if local changes are in the way and {@link
   *     CheckoutOptions#force} is not set, {@link ErrorCode#BARE_REPO} in a bare repository
   */
  public void checkoutTree(GitObject treeish, CheckoutOptions options) {
    try (Arena arena = Arena.ofConfined()) {
      Native.check(git_checkout_tree(pointer(), treeish.pointer(), options.toNative(arena)));
    }
  }

  /**
   * Points HEAD directly at a commit, like {@code git update-ref --no-deref HEAD <id>}. Does not touch
   * the working directory; see {@link #checkoutTree}.
   *
   * @throws GitException {@link ErrorCode#NOT_FOUND} if the commit is not in the repository
   */
  public void setHeadDetached(Oid commit) {
    try (Arena arena = Arena.ofConfined()) {
      Native.check(git_repository_set_head_detached(pointer(), Native.gitOid(arena, commit)));
    }
  }

  /**
   * Returns the repository's configuration: the repository, global and system files combined, writing
   * to the repository's {@code .git/config}. The config is owned by this repository.
   */
  public Config config() {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = Native.out(arena);
      Native.check(git_repository_config(out, pointer()));
      return new Config(Native.pointer(out), this);
    }
  }

  /**
   * Lists the submodules declared in {@code .gitmodules} or the index, like {@code git submodule
   * status}. Submodules need no closing.
   */
  public List<Submodule> submodules() {
    List<String> names = new ArrayList<>();
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment callback =
          git_submodule_cb.allocate(
              (submodule, name, payload) -> {
                names.add(Native.string(name));
                return 0;
              },
              arena);
      Native.check(git_submodule_foreach(pointer(), callback, MemorySegment.NULL));
    }
    return names.stream().map(name -> new Submodule(this, name)).toList();
  }

  void checkoutDetached(Oid commit) {
    if (!isBare()) {
      try (GitObject object = revParse(commit.toString())) {
        checkoutTree(object, new CheckoutOptions().force(true));
      }
    }
    setHeadDetached(commit);
  }

  void adopt(NativeHandle handle) {
    handles.add(handle);
  }

  void release(NativeHandle handle) {
    handles.remove(handle);
  }

  /** Frees the repository and every handle created from it that is still open. */
  @Override
  public void close() {
    for (NativeHandle handle : List.copyOf(handles).reversed()) {
      handle.close();
    }
    super.close();
  }
}
