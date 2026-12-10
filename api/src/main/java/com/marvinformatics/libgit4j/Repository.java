package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.lang.ref.ReferenceQueue;
import java.lang.ref.WeakReference;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * A git repository opened through libgit2.
 *
 * <p>Close the repository when you are done. Closing it also frees every handle created from it that
 * is still open ({@link Remote}, {@link GitObject}, {@link Commit}, {@link Reference}, {@link
 * Config}). You only need to close those handles yourself to free memory sooner. After the
 * repository is closed, every handle from it throws {@link IllegalStateException}.
 *
 * <p>Not thread-safe: use a repository and its handles from one thread at a time. Two threads may
 * open the same path as two separate {@code Repository} instances.
 *
 * <p>The object format (SHA-1 or SHA-256) is detected when a repository is opened or cloned; only
 * {@link InitOptions#objectFormat} chooses it. Corresponds to libgit2's {@code git_repository} and
 * git2-rs {@code Repository}.
 */
public final class Repository extends NativeHandle {

  private final Set<WeakReference<NativeHandle>> openHandles = new LinkedHashSet<>();
  private final ReferenceQueue<NativeHandle> collectedHandles = new ReferenceQueue<>();

  Repository(MemorySegment pointer) {
    super(pointer, null, ptr -> git2().git_repository_free(ptr));
  }

  /**
   * Creates an empty non-bare SHA-1 repository, like {@code git init <path>}, creating missing
   * directories.
   *
   * @param path the working tree to create the repository in
   * @return the new repository, which the caller must close
   * @throws GitException if the directory cannot be created or written
   */
  public static Repository init(Path path) {
    return init(path, new InitOptions());
  }

  /**
   * Creates an empty repository with the given options, like {@code git init [--bare]
   * [--object-format=<format>] [--initial-branch=<name>] <path>}.
   *
   * @param path the working tree, or the repository directory if bare
   * @param options the init options
   * @return the new repository, which the caller must close
   * @throws GitException if the directory cannot be created or written
   */
  public static Repository init(Path path, InitOptions options) {
    Libgit4j.init();
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = Native.allocateOutPointer(arena);
      Native.check(
          git2().git_repository_init_ext(out, arena.allocateFrom(path.toString()), options.toNative(arena)));
      return new Repository(Native.readPointer(out));
    }
  }

  /**
   * Opens an existing repository: a working tree containing {@code .git}, or a bare repository
   * directory. Does not search parent directories.
   *
   * @param path the working tree or bare repository directory
   * @return the repository, which the caller must close
   * @throws GitException {@link ErrorCode#NOT_FOUND} if {@code path} is not a repository
   */
  public static Repository open(Path path) {
    Libgit4j.init();
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = Native.allocateOutPointer(arena);
      Native.check(git2().git_repository_open(out, arena.allocateFrom(path.toString())));
      return new Repository(Native.readPointer(out));
    }
  }

  /**
   * Clones {@code url} into {@code path} with default options, like {@code git clone <url> <path>}.
   * Use {@link CloneBuilder} for depth, a revision, credentials or a bare clone.
   *
   * @param url the remote URL
   * @param path the directory to clone into; must not exist or be an empty directory
   * @return the cloned repository, which the caller must close
   * @throws GitException see {@link CloneBuilder#clone(String, Path)}
   */
  public static Repository clone(String url, Path path) {
    return new CloneBuilder().clone(url, path);
  }

  /**
   * Returns the hash used for object ids, like {@code git rev-parse --show-object-format}.
   *
   * @return {@link ObjectFormat#SHA1} or {@link ObjectFormat#SHA256}
   */
  public ObjectFormat objectFormat() {
    return ObjectFormat.fromOidType(git2().git_repository_oid_type(requireOpenPointer()));
  }

  /**
   * Returns whether the repository has no working tree, like {@code git rev-parse
   * --is-bare-repository}.
   *
   * @return {@code true} for a bare repository
   */
  public boolean isBare() {
    return git2().git_repository_is_bare(requireOpenPointer()) == 1;
  }

  /**
   * Returns whether history is truncated by a depth-limited fetch, like {@code git rev-parse
   * --is-shallow-repository}.
   *
   * @return {@code true} for a shallow repository
   */
  public boolean isShallow() {
    return Native.check(git2().git_repository_is_shallow(requireOpenPointer())) == 1;
  }

  /**
   * Returns the git directory, like {@code git rev-parse --git-dir}.
   *
   * @return the {@code .git} directory, or the repository directory if bare
   */
  public Path gitDir() {
    return Path.of(Native.readCStringOrNull(git2().git_repository_path(requireOpenPointer())));
  }

  /**
   * Returns the working tree, like {@code git rev-parse --show-toplevel} ({@code --work-tree}).
   *
   * @return the working tree; empty if the repository is bare
   */
  public Optional<Path> workTree() {
    return Optional.ofNullable(
            Native.readCStringOrNull(git2().git_repository_workdir(requireOpenPointer())))
        .map(Path::of);
  }

  /**
   * Returns the reference HEAD resolves to, such as {@code refs/heads/main}, or HEAD itself when
   * detached. The reference is owned by this repository.
   *
   * @return the HEAD reference
   * @throws GitException {@link ErrorCode#UNBORN_BRANCH} if the branch has no commits yet
   */
  public Reference head() {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = Native.allocateOutPointer(arena);
      Native.check(git2().git_repository_head(out, requireOpenPointer()));
      return new Reference(Native.readPointer(out), this);
    }
  }

  /**
   * Finds the object a revision names, like {@code git rev-parse <spec>}. It accepts full or
   * abbreviated ids, branch and tag names, {@code origin/<branch>}, {@code HEAD~2}, {@code
   * <id>^{commit}} and the other forms in {@code gitrevisions(7)}. The returned object is owned by
   * this repository.
   *
   * @param spec the revision
   * @return the object
   * @throws GitException {@link ErrorCode#NOT_FOUND} if no object matches, {@link
   *     ErrorCode#AMBIGUOUS} if an abbreviated id matches more than one object, {@link
   *     ErrorCode#INVALID_SPEC} if {@code spec} is malformed
   */
  public GitObject revParse(String spec) {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = Native.allocateOutPointer(arena);
      Native.check(
          git2().git_revparse_single(out, requireOpenPointer(), arena.allocateFrom(spec)));
      return new GitObject(Native.readPointer(out), this);
    }
  }

  /**
   * Adds a remote with the default fetch refspec, like {@code git remote add <name> <url>}. The remote
   * is owned by this repository.
   *
   * @param name the remote name, such as {@code origin}
   * @param url the remote URL
   * @return the new remote
   * @throws GitException {@link ErrorCode#EXISTS} if a remote with that name exists, {@link
   *     ErrorCode#INVALID_SPEC} if the name is not valid
   */
  public Remote addRemote(String name, String url) {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = Native.allocateOutPointer(arena);
      Native.check(
          git2().git_remote_create(
              out, requireOpenPointer(), arena.allocateFrom(name), arena.allocateFrom(url)));
      return new Remote(Native.readPointer(out), this);
    }
  }

  /**
   * Looks up a configured remote by name. The remote is owned by this repository.
   *
   * @param name the remote name, such as {@code origin}
   * @return the remote
   * @throws GitException {@link ErrorCode#NOT_FOUND} if there is no such remote
   */
  public Remote findRemote(String name) {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = Native.allocateOutPointer(arena);
      Native.check(
          git2().git_remote_lookup(out, requireOpenPointer(), arena.allocateFrom(name)));
      return new Remote(Native.readPointer(out), this);
    }
  }

  /**
   * Updates the working tree and index to match {@code treeish} with a safe checkout; see {@link
   * #checkoutTree(GitObject, CheckoutOptions)}.
   *
   * @param treeish a commit, tag or tree
   * @throws GitException {@link ErrorCode#CONFLICT} if local changes are in the way, {@link
   *     ErrorCode#BARE_REPO} in a bare repository
   */
  public void checkoutTree(GitObject treeish) {
    checkoutTree(treeish, new CheckoutOptions());
  }

  /**
   * Updates the working tree and index to match {@code treeish} (a commit, tag or tree) without
   * moving HEAD, like {@code git checkout <treeish> -- .}. Pair it with {@link #setHeadDetached} to
   * check out a detached commit.
   *
   * @param treeish a commit, tag or tree
   * @param options the checkout options
   * @throws GitException {@link ErrorCode#CONFLICT} if local changes are in the way and {@link
   *     CheckoutOptions#force} is not set, {@link ErrorCode#BARE_REPO} in a bare repository
   */
  public void checkoutTree(GitObject treeish, CheckoutOptions options) {
    try (Arena arena = Arena.ofConfined()) {
      Native.check(
          git2().git_checkout_tree(
              requireOpenPointer(), treeish.requireOpenPointer(), options.toNative(arena)));
    }
  }

  /**
   * Points HEAD directly at a commit, like {@code git update-ref --no-deref HEAD <id>}. Does not touch
   * the working tree; see {@link #checkoutTree}.
   *
   * @param commit the commit id
   * @throws GitException {@link ErrorCode#NOT_FOUND} if the commit is not in the repository
   */
  public void setHeadDetached(Oid commit) {
    try (Arena arena = Arena.ofConfined()) {
      Native.check(
          git2().git_repository_set_head_detached(
              requireOpenPointer(), Native.allocateNativeOid(arena, commit)));
    }
  }

  /**
   * Returns the repository's configuration, like {@code git config}: the repository, global and
   * system files combined, writing to the repository's {@code .git/config}. The config is owned by
   * this repository.
   *
   * @return the configuration
   */
  public Config config() {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = Native.allocateOutPointer(arena);
      Native.check(git2().git_repository_config(out, requireOpenPointer()));
      return new Config(Native.readPointer(out), this);
    }
  }

  /**
   * Lists the submodules declared in {@code .gitmodules} or the index, like {@code git submodule
   * status}. Submodules need no closing.
   *
   * @return the submodules, in libgit2's order
   * @throws GitException if the repository is bare
   */
  public List<Submodule> submodules() {
    List<String> names = new ArrayList<>();
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment callback =
          git2().git_submodule_cb$allocate(
              (submodule, name, payload) -> {
                names.add(Native.readCStringOrNull(name));
                return 0;
              },
              arena);
      Native.check(
          git2().git_submodule_foreach(requireOpenPointer(), callback, MemorySegment.NULL));
    }
    return names.stream().map(name -> new Submodule(this, name)).toList();
  }

  WeakReference<NativeHandle> trackOpenHandle(NativeHandle handle) {
    for (Object collected = collectedHandles.poll(); collected != null; collected = collectedHandles.poll()) {
      openHandles.remove(collected);
    }
    WeakReference<NativeHandle> tracked = new WeakReference<>(handle, collectedHandles);
    openHandles.add(tracked);
    return tracked;
  }

  void disown(WeakReference<NativeHandle> tracked) {
    openHandles.remove(tracked);
  }

  int trackedHandleCount() {
    return openHandles.size();
  }

  /** Frees the repository and every handle created from it that is still open. */
  @Override
  public void close() {
    for (WeakReference<NativeHandle> tracked : List.copyOf(openHandles).reversed()) {
      NativeHandle handle = tracked.get();
      if (handle != null) {
        handle.close();
      }
    }
    openHandles.clear();
    super.close();
  }
}
