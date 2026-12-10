package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * A git repository opened through libgit2 ({@code git_repository}, git2-rs {@code Repository}).
 *
 * <p>Closing it also frees every handle created from it that is still open ({@link Remote}, {@link
 * GitObject}, {@link Commit}, {@link Reference}, {@link Config}); close handles yourself to free
 * memory sooner. Use a repository and its handles from one thread at a time. The object format is
 * detected on open and clone; only {@link InitOptions#objectFormat} chooses it.
 */
public final class Repository extends NativeHandle {

  private final Set<NativeHandle> openHandles = new LinkedHashSet<>();

  Repository(MemorySegment pointer) {
    super(pointer, null, ptr -> git2().git_repository_free(ptr));
  }

  /** {@code git init <path>}: an empty non-bare SHA-1 repository, creating missing directories. */
  public static Repository init(Path path) {
    return init(path, new InitOptions());
  }

  /** {@code git init [--bare] [--object-format=<format>] [--initial-branch=<name>] <path>}. */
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
   * Opens a working tree containing {@code .git}, or a bare repository directory, without searching
   * parent directories.
   *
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

  /** {@code git clone <url> <path>}; see {@link CloneBuilder} for depth, revision and credentials. */
  public static Repository clone(String url, Path path) {
    return new CloneBuilder().clone(url, path);
  }

  /** {@code git rev-parse --show-object-format}. */
  public ObjectFormat objectFormat() {
    return ObjectFormat.fromOidType(git2().git_repository_oid_type(requireOpenPointer()));
  }

  /** {@code git rev-parse --is-bare-repository}. */
  public boolean isBare() {
    return git2().git_repository_is_bare(requireOpenPointer()) == 1;
  }

  /** {@code git rev-parse --is-shallow-repository}. */
  public boolean isShallow() {
    return Native.check(git2().git_repository_is_shallow(requireOpenPointer())) == 1;
  }

  /** {@code git rev-parse --git-dir}: {@code .git}, or the repository directory if bare. */
  public Path gitDir() {
    return Path.of(Native.readCStringOrNull(git2().git_repository_path(requireOpenPointer())));
  }

  /** {@code git rev-parse --show-toplevel}; empty if bare. */
  public Optional<Path> workTree() {
    return Optional.ofNullable(
            Native.readCStringOrNull(git2().git_repository_workdir(requireOpenPointer())))
        .map(Path::of);
  }

  /**
   * The reference HEAD resolves to, such as {@code refs/heads/main}, or HEAD itself when detached.
   *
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
   * {@code git rev-parse <spec>}, accepting every form in {@code gitrevisions(7)}.
   *
   * @throws GitException {@link ErrorCode#NOT_FOUND} if no object matches, {@link
   *     ErrorCode#AMBIGUOUS} if an abbreviated id matches more than one, {@link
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
   * {@code git remote add <name> <url>}.
   *
   * @throws GitException {@link ErrorCode#EXISTS} if the remote exists, {@link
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

  /** @throws GitException {@link ErrorCode#NOT_FOUND} if there is no such remote */
  public Remote findRemote(String name) {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = Native.allocateOutPointer(arena);
      Native.check(
          git2().git_remote_lookup(out, requireOpenPointer(), arena.allocateFrom(name)));
      return new Remote(Native.readPointer(out), this);
    }
  }

  /** {@link #checkoutTree(GitObject, CheckoutOptions)} with a safe checkout. */
  public void checkoutTree(GitObject treeish) {
    checkoutTree(treeish, new CheckoutOptions());
  }

  /**
   * {@code git checkout <treeish> -- .}: updates the working tree and index without moving HEAD; pair
   * it with {@link #setHeadDetached}.
   *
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
   * {@code git update-ref --no-deref HEAD <commit>}; the working tree is untouched.
   *
   * @throws GitException {@link ErrorCode#NOT_FOUND} if the commit is not in the repository
   */
  public void setHeadDetached(Oid commit) {
    try (Arena arena = Arena.ofConfined()) {
      Native.check(
          git2().git_repository_set_head_detached(
              requireOpenPointer(), Native.allocateNativeOid(arena, commit)));
    }
  }

  /** {@code git config}: repository, global and system files combined, writing to {@code .git/config}. */
  public Config config() {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = Native.allocateOutPointer(arena);
      Native.check(git2().git_repository_config(out, requireOpenPointer()));
      return new Config(Native.readPointer(out), this);
    }
  }

  /**
   * {@code git submodule status}: the submodules in {@code .gitmodules} or the index, which need no
   * closing.
   *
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

  void trackOpenHandle(NativeHandle handle) {
    openHandles.add(handle);
  }

  void disown(NativeHandle handle) {
    openHandles.remove(handle);
  }

  int openHandleCount() {
    return openHandles.size();
  }

  /** Frees the repository and every handle created from it that is still open, newest first. */
  @Override
  public void close() {
    for (NativeHandle handle : List.copyOf(openHandles).reversed()) {
      handle.close();
    }
    super.close();
  }
}
