package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;

import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

/**
 * A git repository opened through libgit2 ({@code git_repository}, git2-rs {@code Repository}).
 *
 * <p>Closing it also frees every handle created from it that is still open ({@link Remote}, {@link
 * GitObject}, {@link Commit}, {@link Tag}, {@link Reference}, {@link Branch}, {@link Config}, {@link
 * Index}, {@link TreeBuilder}); close handles yourself to free memory sooner. Use a repository and its handles
 * from one thread at a time. The object format is detected on open and clone; only {@link
 * InitOptions#objectFormat} chooses it.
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

  public static Repository init(Path path, InitOptions options) {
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

  public ObjectFormat objectFormat() {
    return ObjectFormat.fromOidType(git2().git_repository_oid_type(requireOpenPointer()));
  }

  public boolean isBare() {
    return git2().git_repository_is_bare(requireOpenPointer()) == 1;
  }

  public boolean isShallow() {
    return Native.check(git2().git_repository_is_shallow(requireOpenPointer())) == 1;
  }

  /** {@code git rev-parse --git-dir}: {@code .git}, or the repository directory if bare. */
  public Path gitDir() {
    return Path.of(Native.readCStringOrNull(git2().git_repository_path(requireOpenPointer())));
  }

  /**
   * {@code git rev-parse --git-common-dir}: the directory every worktree of the repository shares,
   * holding its objects, refs and config; the same as {@link #gitDir()} outside a linked worktree.
   */
  public Path commonDir() {
    return Path.of(Native.readCStringOrNull(git2().git_repository_commondir(requireOpenPointer())));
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
   * {@code git symbolic-ref HEAD <name>}: points HEAD at a reference, which may not exist yet, as on an
   * unborn branch. It does not touch the index or the work tree.
   *
   * @param name a full name, such as {@code refs/heads/main}; a name outside {@code refs/heads/} that
   *     points at a commit detaches HEAD there
   */
  public void setHead(String name) {
    try (Arena arena = Arena.ofConfined()) {
      Native.check(git2().git_repository_set_head(requireOpenPointer(), arena.allocateFrom(name)));
    }
  }

  /**
   * The reference with this full name, such as {@code refs/heads/main} or {@code HEAD}.
   *
   * @throws GitException {@link ErrorCode#NOT_FOUND} if there is none, {@link ErrorCode#INVALID_SPEC}
   *     if the name is not valid
   */
  public Reference findReference(String name) {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = Native.allocateOutPointer(arena);
      Native.check(git2().git_reference_lookup(out, requireOpenPointer(), arena.allocateFrom(name)));
      return new Reference(Native.readPointer(out), this);
    }
  }

  /**
   * The reference a short name means, as git reads {@code main}, {@code origin/main} or {@code v1.0}
   * on the command line ({@code git_reference_dwim}).
   *
   * @throws GitException {@link ErrorCode#NOT_FOUND} if no reference matches
   */
  public Reference resolveReferenceFromShortName(String shortName) {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = Native.allocateOutPointer(arena);
      Native.check(git2().git_reference_dwim(out, requireOpenPointer(), arena.allocateFrom(shortName)));
      return new Reference(Native.readPointer(out), this);
    }
  }

  /**
   * {@code git rev-parse --verify <name>}: the id a reference leads to, following symbolic ones.
   *
   * @throws GitException {@link ErrorCode#NOT_FOUND} if there is no such reference
   */
  public Oid referenceNameToId(String name) {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment id = git2().git_oid$allocate(arena);
      Native.check(git2().git_reference_name_to_id(id, requireOpenPointer(), arena.allocateFrom(name)));
      return Native.toOidOrNull(id);
    }
  }

  /**
   * {@code git for-each-ref --format=%(refname) [<glob>]}: the full name of every reference, HEAD
   * excluded. A glob whose leading directories lie outside {@code refs/}, such as {@code ../*},
   * matches nothing, without reading those directories.
   *
   * @param glob such as {@code refs/tags/*}, or {@code null} for all
   */
  public List<String> referenceNames(String glob) {
    if (glob != null && !literalDirectoriesStayUnderRefs(glob)) {
      return List.of();
    }
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment iteratorOut = Native.allocateOutPointer(arena);
      Native.check(
          glob == null
              ? git2().git_reference_iterator_new(iteratorOut, requireOpenPointer())
              : git2().git_reference_iterator_glob_new(iteratorOut, requireOpenPointer(), arena.allocateFrom(glob)));
      MemorySegment iterator = Native.readPointer(iteratorOut);
      try {
        List<String> names = new ArrayList<>();
        MemorySegment name = Native.allocateOutPointer(arena);
        int result;
        while ((result = git2().git_reference_next_name(name, iterator)) == 0) {
          names.add(Native.readCStringOrNull(Native.readPointer(name)));
        }
        if (result != ErrorCode.ITERATION_OVER.libgit2Value()) {
          Native.check(result);
        }
        return List.copyOf(names);
      } finally {
        git2().git_reference_iterator_free(iterator);
      }
    }
  }

  static boolean literalDirectoriesStayUnderRefs(String glob) {
    int literalEnd = 0;
    while (literalEnd < glob.length() && "?*[\\".indexOf(glob.charAt(literalEnd)) < 0) {
      literalEnd++;
    }
    String directories = glob.substring(0, glob.lastIndexOf('/', literalEnd - 1) + 1);
    if (directories.isEmpty()) {
      return true;
    }
    List<String> segments = List.of(directories.split("/"));
    return directories.startsWith("refs/") && !segments.contains("..") && !segments.contains(".");
  }

  /**
   * {@code git symbolic-ref <name> <target>}: creates or, with {@code force}, replaces a reference that
   * names another one.
   *
   * @param name a full name, such as {@code refs/remotes/origin/HEAD}
   * @param target the full name it points at, such as {@code refs/remotes/origin/main}
   * @param logMessage the reflog message, or {@code null} for none
   * @throws GitException {@link ErrorCode#EXISTS} if the reference exists and {@code force} is false,
   *     {@link ErrorCode#INVALID_SPEC} if a name is not valid
   */
  public Reference referenceSymbolic(String name, String target, boolean force, String logMessage) {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = Native.allocateOutPointer(arena);
      Native.check(
          git2().git_reference_symbolic_create(
              out,
              requireOpenPointer(),
              arena.allocateFrom(name),
              arena.allocateFrom(target),
              force ? 1 : 0,
              Native.allocateOrNull(arena, logMessage)));
      return new Reference(Native.readPointer(out), this);
    }
  }

  /**
   * {@code git branch --list}, {@code -r} or {@code -a}: every branch of a type, in no set order. Close
   * each, or let the repository close them.
   *
   * @param type {@code null} for local and remote-tracking branches
   */
  public List<Branch> branches(BranchType type) {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment iteratorOut = Native.allocateOutPointer(arena);
      Native.check(
          git2().git_branch_iterator_new(iteratorOut, requireOpenPointer(), BranchType.libgit2ValueOrAll(type)));
      MemorySegment iterator = Native.readPointer(iteratorOut);
      try {
        List<Branch> branches = new ArrayList<>();
        MemorySegment reference = Native.allocateOutPointer(arena);
        MemorySegment branchType = arena.allocate(ValueLayout.JAVA_INT);
        int result;
        while ((result = git2().git_branch_next(reference, branchType, iterator)) == 0) {
          branches.add(new Branch(new Reference(Native.readPointer(reference), this)));
        }
        if (result != ErrorCode.ITERATION_OVER.libgit2Value()) {
          GitException error = Native.lastError(result);
          branches.forEach(Branch::close);
          throw error;
        }
        return List.copyOf(branches);
      } finally {
        git2().git_branch_iterator_free(iterator);
      }
    }
  }

  /**
   * The branch with this short name, such as {@code main} or {@code origin/main}.
   *
   * @param type must not be null
   * @throws GitException {@link ErrorCode#NOT_FOUND} if there is none, {@link ErrorCode#INVALID_SPEC}
   *     if the name is not valid
   */
  public Branch findBranch(String name, BranchType type) {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = Native.allocateOutPointer(arena);
      Native.check(
          git2().git_branch_lookup(out, requireOpenPointer(), arena.allocateFrom(name), type.libgit2Value()));
      return new Branch(new Reference(Native.readPointer(out), this));
    }
  }

  /**
   * The remote-tracking branch a local branch follows, such as {@code refs/remotes/origin/main}.
   *
   * @param branch a full name, such as {@code refs/heads/main}
   * @throws GitException {@link ErrorCode#NOT_FOUND} if it has no upstream
   */
  public String branchUpstreamName(String branch) {
    return readBranchBuf(branch, (buf, repository, name) -> git2().git_branch_upstream_name(buf, repository, name));
  }

  /**
   * {@code branch.<name>.remote}: the remote a local branch follows, such as {@code origin}.
   *
   * @param branch a full name, such as {@code refs/heads/main}
   * @throws GitException {@link ErrorCode#NOT_FOUND} if it is not set
   */
  public String branchUpstreamRemote(String branch) {
    return readBranchBuf(branch, (buf, repository, name) -> git2().git_branch_upstream_remote(buf, repository, name));
  }

  /**
   * {@code branch.<name>.merge}: the remote's branch a local branch follows, such as {@code
   * refs/heads/main}.
   *
   * @param branch a full name, such as {@code refs/heads/main}
   * @throws GitException {@link ErrorCode#NOT_FOUND} if it is not set
   */
  public String branchUpstreamMerge(String branch) {
    return readBranchBuf(branch, (buf, repository, name) -> git2().git_branch_upstream_merge(buf, repository, name));
  }

  /**
   * The remote whose fetch refspec maps to a remote-tracking branch, such as {@code origin}.
   *
   * @param branch a full name, such as {@code refs/remotes/origin/main}
   * @throws GitException {@link ErrorCode#NOT_FOUND} if no remote maps to it, {@link
   *     ErrorCode#AMBIGUOUS} if more than one does
   */
  public String branchRemoteName(String branch) {
    return readBranchBuf(branch, (buf, repository, name) -> git2().git_branch_remote_name(buf, repository, name));
  }

  private interface BranchBufFunction {
    int apply(MemorySegment buf, MemorySegment repository, MemorySegment branch);
  }

  private String readBranchBuf(String branch, BranchBufFunction function) {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment buf = git2().git_buf$allocate(arena);
      Native.check(function.apply(buf, requireOpenPointer(), arena.allocateFrom(branch)));
      return Native.readAndDisposeGitBuf(buf);
    }
  }

  /**
   * {@code git rev-list --left-right --count <local>...<upstream>}: how many commits each side has
   * that the other lacks.
   */
  public AheadBehind graphAheadBehind(Oid local, Oid upstream) {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment ahead = arena.allocate(ValueLayout.JAVA_LONG);
      MemorySegment behind = arena.allocate(ValueLayout.JAVA_LONG);
      Native.check(
          git2().git_graph_ahead_behind(
              ahead,
              behind,
              requireOpenPointer(),
              Native.allocateNativeOid(arena, local),
              Native.allocateNativeOid(arena, upstream)));
      return new AheadBehind(ahead.get(ValueLayout.JAVA_LONG, 0), behind.get(ValueLayout.JAVA_LONG, 0));
    }
  }

  /**
   * {@code git merge-base --is-ancestor <ancestor> <commit>}, except that a commit is not its own
   * descendant.
   */
  public boolean graphDescendantOf(Oid commit, Oid ancestor) {
    try (Arena arena = Arena.ofConfined()) {
      return Native.check(
              git2().git_graph_descendant_of(
                  requireOpenPointer(),
                  Native.allocateNativeOid(arena, commit),
                  Native.allocateNativeOid(arena, ancestor)))
          == 1;
    }
  }

  /** Whether {@code commit} is one of {@code descendants} or an ancestor of any of them. */
  public boolean graphReachableFromAny(Oid commit, List<Oid> descendants) {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment ids = git2().git_oid$allocateArray(Math.max(1, descendants.size()), arena);
      for (int i = 0; i < descendants.size(); i++) {
        git2().git_oid$asSlice(ids, i).copyFrom(Native.allocateNativeOid(arena, descendants.get(i)));
      }
      return Native.check(
              git2().git_graph_reachable_from_any(
                  requireOpenPointer(), Native.allocateNativeOid(arena, commit), ids, descendants.size()))
          == 1;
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

  /** {@code git remote}: the names of the configured remotes, sorted. */
  public List<String> remotes() {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment names = git2().git_strarray$allocate(arena);
      Native.check(git2().git_remote_list(names, requireOpenPointer()));
      return Native.readAndDisposeGitStrarray(names);
    }
  }

  /**
   * {@code git remote remove <name>}: removes the remote's config, its remote-tracking branches and
   * the {@code branch.<b>.remote} settings that name it.
   *
   * @throws GitException {@link ErrorCode#NOT_FOUND} if there is no such remote
   */
  public void remoteDelete(String name) {
    try (Arena arena = Arena.ofConfined()) {
      Native.check(git2().git_remote_delete(requireOpenPointer(), arena.allocateFrom(name)));
    }
  }

  /**
   * {@code git remote rename <name> <newName>}: renames the remote, its remote-tracking branches and
   * its default fetch refspec.
   *
   * <p>libgit2 fails halfway through renaming a remote that has its default fetch refspec and others
   * too, and writes the remote's config values unescaped, which breaks {@code .git/config} when one
   * holds a backslash, as a Windows path does, a double quote or a control character. Such remotes are
   * refused before anything changes.
   *
   * @return the fetch refspecs that are not the default and were left as they were, which {@code git}
   *     warns about
   * @throws GitException {@link ErrorCode#NOT_FOUND} if there is no such remote, {@link
   *     ErrorCode#EXISTS} if {@code newName} exists, {@link ErrorCode#INVALID_SPEC} if it is not
   *     valid, {@link ErrorCode#NOT_SUPPORTED} if the remote has its default fetch refspec and others,
   *     or a config value libgit2 would write unescaped
   */
  public List<String> remoteRename(String name, String newName) {
    try (Remote remote = findRemote(name);
        Config config = config();
        Arena arena = Arena.ofConfined()) {
      List<String> fetchRefspecs = remote.fetchRefspecs();
      if (fetchRefspecs.size() > 1 && fetchRefspecs.contains("+refs/heads/*:refs/remotes/" + name + "/*")) {
        throw new GitException(
            ErrorCode.NOT_SUPPORTED,
            ErrorClass.CONFIG,
            "libgit2 cannot rename remote '" + name + "' with its default fetch refspec and others: " + fetchRefspecs,
            false);
      }
      String sectionPattern = "^remote\\." + name.replaceAll("[^A-Za-z0-9]", "\\\\$0") + "\\.";
      if (config.valuesOfKeysMatching(sectionPattern).stream().anyMatch(Repository::needsConfigEscape)) {
        throw new GitException(
            ErrorCode.NOT_SUPPORTED,
            ErrorClass.CONFIG,
            "libgit2 cannot rename remote '" + name
                + "' whose config holds a backslash, a double quote or a control character: it would write them"
                + " unescaped",
            false);
      }
      MemorySegment problems = git2().git_strarray$allocate(arena);
      Native.check(
          git2().git_remote_rename(
              problems, requireOpenPointer(), arena.allocateFrom(name), arena.allocateFrom(newName)));
      return Native.readAndDisposeGitStrarray(problems);
    }
  }

  /**
   * {@code git remote set-url <name> <url>}; a {@link Remote} opened before keeps the old URL.
   *
   * @throws GitException {@link ErrorCode#NOT_FOUND} if there is no such remote, {@link
   *     ErrorCode#INVALID_SPEC} if the name is not valid
   */
  public void remoteSetUrl(String name, String url) {
    try (Remote _ = findRemote(name);
        Arena arena = Arena.ofConfined()) {
      Native.check(
          git2().git_remote_set_url(
              requireOpenPointer(),
              arena.allocateFrom(name),
              arena.allocateFrom(Objects.requireNonNull(url, "url"))));
    }
  }

  /**
   * {@code git remote set-url --push <name> <url>}; {@code null} removes {@code remote.<name>.pushurl},
   * so pushes go to the URL again, and does nothing when it is not set.
   *
   * @throws GitException {@link ErrorCode#NOT_FOUND} if there is no such remote, {@link
   *     ErrorCode#INVALID_SPEC} if the name is not valid
   */
  public void remoteSetPushUrl(String name, String url) {
    try (Remote _ = findRemote(name);
        Arena arena = Arena.ofConfined()) {
      int result =
          git2().git_remote_set_pushurl(
              requireOpenPointer(),
              arena.allocateFrom(name),
              url == null ? MemorySegment.NULL : arena.allocateFrom(url));
      if (url != null || result != ErrorCode.NOT_FOUND.libgit2Value()) {
        Native.check(result);
      }
    }
  }

  /**
   * Adds a {@code remote.<name>.fetch} refspec, as {@code git remote set-branches --add} does.
   *
   * @throws GitException {@link ErrorCode#NOT_FOUND} if there is no such remote, {@link
   *     ErrorCode#INVALID_SPEC} if the name or the refspec is not valid
   */
  public void remoteAddFetch(String name, String refspec) {
    try (Remote _ = findRemote(name);
        Arena arena = Arena.ofConfined()) {
      Native.check(
          git2().git_remote_add_fetch(requireOpenPointer(), arena.allocateFrom(name), arena.allocateFrom(refspec)));
    }
  }

  /**
   * Adds a {@code remote.<name>.push} refspec, as {@code git config --add remote.<name>.push} does.
   *
   * @throws GitException {@link ErrorCode#NOT_FOUND} if there is no such remote, {@link
   *     ErrorCode#INVALID_SPEC} if the name or the refspec is not valid
   */
  public void remoteAddPush(String name, String refspec) {
    try (Remote _ = findRemote(name);
        Arena arena = Arena.ofConfined()) {
      Native.check(
          git2().git_remote_add_push(requireOpenPointer(), arena.allocateFrom(name), arena.allocateFrom(refspec)));
    }
  }

  /**
   * Sets {@code remote.<name>.tagOpt}, which fetches follow unless {@link FetchOptions#tags} says
   * otherwise: {@link Tags#NONE} is {@code --no-tags}, {@link Tags#ALL} is {@code --tags}, and {@link
   * Tags#AUTO} removes the setting.
   *
   * @throws GitException {@link ErrorCode#NOT_FOUND} if there is no such remote, {@link
   *     ErrorCode#INVALID_SPEC} if the name is not valid
   */
  public void remoteSetAutotag(String name, Tags tags) {
    try (Remote _ = findRemote(name);
        Arena arena = Arena.ofConfined()) {
      Native.check(
          git2().git_remote_set_autotag(requireOpenPointer(), arena.allocateFrom(name), tags.libgit2Value()));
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

  /** {@link #checkoutHead(CheckoutOptions)} with a safe checkout. */
  public void checkoutHead() {
    checkoutHead(new CheckoutOptions());
  }

  /**
   * {@code git checkout -- .} against HEAD: updates the index and work tree to the commit HEAD points
   * at. With {@link CheckoutOptions#force} and {@link CheckoutOptions#paths} it discards local changes
   * to those paths. Without {@code force}, {@link CheckoutOptions#removeUntracked} is {@code git clean
   * -f}: it removes untracked files and keeps changes to tracked ones.
   *
   * @throws GitException {@link ErrorCode#CONFLICT} if local changes are in the way and {@link
   *     CheckoutOptions#force} is not set, {@link ErrorCode#UNBORN_BRANCH} if HEAD has no commit
   */
  public void checkoutHead(CheckoutOptions options) {
    try (Arena arena = Arena.ofConfined()) {
      Native.check(git2().git_checkout_head(requireOpenPointer(), options.toNative(arena)));
    }
  }

  /**
   * {@code git checkout-index}: writes the work tree from an index, such as one {@link #index()}
   * returned after staging or a merge left.
   *
   * @param index {@code null} for this repository's index
   * @throws GitException {@link ErrorCode#CONFLICT} if local changes are in the way and {@link
   *     CheckoutOptions#force} is not set
   */
  public void checkoutIndex(Index index, CheckoutOptions options) {
    try (Arena arena = Arena.ofConfined()) {
      Native.check(
          git2().git_checkout_index(
              requireOpenPointer(),
              index == null ? MemorySegment.NULL : index.requireOpenPointer(),
              options.toNative(arena)));
    }
  }

  /** {@link #reset(GitObject, ResetType, CheckoutOptions)} with default options. */
  public void reset(GitObject target, ResetType type) {
    reset(target, type, new CheckoutOptions());
  }

  /**
   * {@code git reset --soft|--mixed|--hard <target>}: moves the branch HEAD names, or a detached HEAD,
   * to {@code target}, then resets the index for {@code MIXED} and the index and work tree for {@code
   * HARD}.
   *
   * @param target a commit, or a tag that leads to one
   * @param options used only for {@code HARD}, whose checkout is always forced: libgit2 replaces the
   *     strategy flags, so only {@link CheckoutOptions#paths} applies
   * @throws GitException {@link ErrorCode#BARE_REPO} for {@code MIXED} or {@code HARD} in a bare
   *     repository, {@link ErrorCode#UNMERGED} for {@code SOFT} during a merge
   */
  public void reset(GitObject target, ResetType type, CheckoutOptions options) {
    try (Arena arena = Arena.ofConfined()) {
      Native.check(
          git2().git_reset(
              requireOpenPointer(), target.requireOpenPointer(), type.libgit2Value(), options.toNative(arena)));
    }
  }

  /**
   * {@code git reset <target> -- <pathspec>...}: sets the index entries of these paths to {@code
   * target}'s, unstaging them; the work tree is untouched.
   *
   * @param target a commit or tree, or {@code null} to remove the paths from the index, as on an
   *     unborn branch
   * @throws IllegalArgumentException if {@code pathspecs} is empty
   */
  public void resetDefault(GitObject target, List<String> pathspecs) {
    if (pathspecs.isEmpty()) {
      throw new IllegalArgumentException("resetDefault needs at least one pathspec");
    }
    try (Arena arena = Arena.ofConfined()) {
      Native.check(
          git2().git_reset_default(
              requireOpenPointer(),
              target == null ? MemorySegment.NULL : target.requireOpenPointer(),
              Native.allocateGitStrarrayOrNull(arena, pathspecs)));
    }
  }

  /**
   * {@code git merge-base <one> <two>}: the best common ancestor; empty if the histories share none.
   */
  public Optional<Oid> mergeBase(Oid one, Oid two) {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = git2().git_oid$allocate(arena);
      return optionalOid(
          out,
          git2().git_merge_base(
              out, requireOpenPointer(), Native.allocateNativeOid(arena, one), Native.allocateNativeOid(arena, two)));
    }
  }

  /** {@code git merge-base --all <one> <two>}: every best common ancestor; empty if there is none. */
  public List<Oid> mergeBases(Oid one, Oid two) {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = git2().git_oidarray$allocate(arena);
      return oids(
          out,
          git2().git_merge_bases(
              out, requireOpenPointer(), Native.allocateNativeOid(arena, one), Native.allocateNativeOid(arena, two)));
    }
  }

  /**
   * {@code git merge-base <commit>...}: a best common ancestor of the first commit and a hypothetical
   * merge of the others; empty if there is none.
   *
   * @throws IllegalArgumentException if fewer than two commits are given
   */
  public Optional<Oid> mergeBaseMany(List<Oid> commits) {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = git2().git_oid$allocate(arena);
      MemorySegment ids = allocateOidArray(arena, commits);
      return optionalOid(out, git2().git_merge_base_many(out, requireOpenPointer(), commits.size(), ids));
    }
  }

  /**
   * {@code git merge-base --all <commit>...}: every best common ancestor of the first commit and a
   * hypothetical merge of the others.
   *
   * @throws IllegalArgumentException if fewer than two commits are given
   */
  public List<Oid> mergeBasesMany(List<Oid> commits) {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = git2().git_oidarray$allocate(arena);
      MemorySegment ids = allocateOidArray(arena, commits);
      return oids(out, git2().git_merge_bases_many(out, requireOpenPointer(), commits.size(), ids));
    }
  }

  /**
   * {@code git merge-base --octopus <commit>...}: the common ancestor of all the commits, for an
   * octopus merge; empty if there is none.
   *
   * @throws IllegalArgumentException if fewer than two commits are given
   */
  public Optional<Oid> mergeBaseOctopus(List<Oid> commits) {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = git2().git_oid$allocate(arena);
      MemorySegment ids = allocateOidArray(arena, commits);
      return optionalOid(out, git2().git_merge_base_octopus(out, requireOpenPointer(), commits.size(), ids));
    }
  }

  /**
   * The commit with this id, for {@link #merge} and {@link #mergeAnalysis}.
   *
   * @throws GitException {@link ErrorCode#NOT_FOUND} if there is no such commit
   */
  public AnnotatedCommit findAnnotatedCommit(Oid id) {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = Native.allocateOutPointer(arena);
      Native.check(
          git2().git_annotated_commit_lookup(out, requireOpenPointer(), Native.allocateNativeOid(arena, id)));
      return new AnnotatedCommit(Native.readPointer(out), this);
    }
  }

  /**
   * The commit a reference leads to, remembering the reference, as {@code git merge feature} names
   * {@code feature} in its message.
   */
  public AnnotatedCommit annotatedCommitFromRef(Reference reference) {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = Native.allocateOutPointer(arena);
      Native.check(git2().git_annotated_commit_from_ref(out, requireOpenPointer(), reference.requireOpenPointer()));
      return new AnnotatedCommit(Native.readPointer(out), this);
    }
  }

  /**
   * The commit a revision such as {@code HEAD~2} or {@code origin/main} names.
   *
   * @throws GitException {@link ErrorCode#NOT_FOUND} if it names nothing
   */
  public AnnotatedCommit annotatedCommitFromRevspec(String revspec) {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = Native.allocateOutPointer(arena);
      Native.check(
          git2().git_annotated_commit_from_revspec(out, requireOpenPointer(), arena.allocateFrom(revspec)));
      return new AnnotatedCommit(Native.readPointer(out), this);
    }
  }

  /**
   * A commit as {@code FETCH_HEAD} records it, for {@code git pull}: the branch fetched and the remote
   * it came from.
   *
   * @param branchName such as {@code main}
   * @param remoteUrl the URL fetched from
   */
  public AnnotatedCommit annotatedCommitFromFetchHead(String branchName, String remoteUrl, Oid id) {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = Native.allocateOutPointer(arena);
      Native.check(
          git2().git_annotated_commit_from_fetchhead(
              out,
              requireOpenPointer(),
              arena.allocateFrom(branchName),
              arena.allocateFrom(remoteUrl),
              Native.allocateNativeOid(arena, id)));
      return new AnnotatedCommit(Native.readPointer(out), this);
    }
  }

  /**
   * What merging {@code theirs} into HEAD would do, and what {@code merge.ff} prefers, before
   * {@link #merge} changes anything.
   *
   * @throws IllegalArgumentException if {@code theirs} is empty
   */
  public MergeAnalysisResult mergeAnalysis(List<AnnotatedCommit> theirs) {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment analysis = arena.allocate(ValueLayout.JAVA_INT);
      MemorySegment preference = arena.allocate(ValueLayout.JAVA_INT);
      Native.check(
          git2().git_merge_analysis(
              analysis, preference, requireOpenPointer(), annotatedCommitArray(arena, theirs), theirs.size()));
      return analysisResult(analysis, preference);
    }
  }

  /**
   * {@link #mergeAnalysis} for merging into the branch {@code ours} rather than HEAD.
   *
   * @throws IllegalArgumentException if {@code theirs} is empty
   */
  public MergeAnalysisResult mergeAnalysisForRef(Reference ours, List<AnnotatedCommit> theirs) {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment analysis = arena.allocate(ValueLayout.JAVA_INT);
      MemorySegment preference = arena.allocate(ValueLayout.JAVA_INT);
      Native.check(
          git2().git_merge_analysis_for_ref(
              analysis,
              preference,
              requireOpenPointer(),
              ours.requireOpenPointer(),
              annotatedCommitArray(arena, theirs),
              theirs.size()));
      return analysisResult(analysis, preference);
    }
  }

  /**
   * {@code git merge --no-commit}: merges {@code theirs} into HEAD's index and work tree, leaving
   * conflicts in the index, and records {@code MERGE_HEAD} and {@code MERGE_MSG} as git does. It
   * never commits nor fast-forwards; check {@link #mergeAnalysis} first, commit the result with
   * HEAD and {@code theirs} as parents, then call {@link #stateCleanup}.
   *
   * @throws GitException {@link ErrorCode#CONFLICT} if local changes are in the way, {@link
   *     ErrorCode#MERGE_CONFLICT} with {@link MergeOptions#failOnConflict}
   * @throws IllegalArgumentException if {@code theirs} is empty
   */
  public void merge(List<AnnotatedCommit> theirs, MergeOptions mergeOptions, CheckoutOptions checkoutOptions) {
    try (Arena arena = Arena.ofConfined()) {
      Native.check(
          git2().git_merge(
              requireOpenPointer(),
              annotatedCommitArray(arena, theirs),
              theirs.size(),
              mergeOptions.toNative(arena),
              checkoutOptions.toNative(arena)));
    }
  }

  /**
   * Reads a patch, as {@code git diff} or {@code git format-patch} writes it, into a {@link Diff}
   * to {@link #apply} ({@code git_diff_from_buffer_ext}, git2-rs {@code Diff::from_buffer}). Its ids
   * are read as this repository's object format. A patch holds abbreviated ids, so the deltas' ids
   * are abbreviated too.
   *
   * @throws GitException of {@link ErrorClass#PATCH} if the text is not a patch libgit2 can read
   */
  public Diff diffFromBuffer(byte[] patch) {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment options = git2().git_diff_parse_options$allocate(arena);
      git2().git_diff_parse_options$version(options, git2().GIT_DIFF_PARSE_OPTIONS_VERSION());
      git2().git_diff_parse_options$oid_type(options, objectFormat().toOidType());
      MemorySegment content = arena.allocateFrom(ValueLayout.JAVA_BYTE, patch);
      MemorySegment out = Native.allocateOutPointer(arena);
      Native.check(git2().git_diff_from_buffer_ext(out, content, patch.length, options));
      return new Diff(Native.readPointer(out), this);
    }
  }

  /** {@link #apply(Diff, ApplyLocation, ApplyOptions)} with default options. */
  public void apply(Diff diff, ApplyLocation location) {
    apply(diff, location, new ApplyOptions());
  }

  /**
   * {@code git apply}, {@code --cached} or {@code --index}: applies the patch to the work tree, the
   * index or both ({@code git_apply}, git2-rs {@code Repository::apply}). Nothing changes unless
   * every hunk applies.
   *
   * @throws GitException {@link ErrorCode#APPLY_FAIL} if a hunk does not apply or a file it changes
   *     is missing, {@link ErrorCode#BARE_REPO} for the work tree of a bare repository
   */
  public void apply(Diff diff, ApplyLocation location, ApplyOptions options) {
    try (Arena arena = Arena.ofConfined()) {
      Native.check(
          git2().git_apply(
              requireOpenPointer(), diff.requireOpenPointer(), location.libgit2Value(), options.toNative(arena)));
    }
  }

  /** {@link #applyToTree(Oid, Diff, ApplyOptions)} with default options. */
  public Index applyToTree(Oid tree, Diff diff) {
    return applyToTree(tree, diff, new ApplyOptions());
  }

  /**
   * Applies the patch to {@code tree} in memory, touching neither the index nor the work tree, and
   * returns the result as a new {@link Index} ({@code git_apply_to_tree}, git2-rs {@code
   * Repository::apply_to_tree}); {@code index.writeTreeTo(this)} writes the result as a tree.
   *
   * @throws GitException {@link ErrorCode#APPLY_FAIL} if a hunk does not apply to {@code tree}
   */
  public Index applyToTree(Oid tree, Diff diff, ApplyOptions options) {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = Native.allocateOutPointer(arena);
      Native.check(
          git2().git_apply_to_tree(
              out,
              requireOpenPointer(),
              lookupFreedWith(arena, tree, ObjectType.TREE.libgit2Value()),
              diff.requireOpenPointer(),
              options.toNative(arena)));
      return new Index(Native.readPointer(out), this);
    }
  }

  /**
   * {@code git merge-tree --write-tree <ours> <theirs>}: merges two commits in memory, touching
   * neither HEAD, the index nor the work tree. Check {@link Index#hasConflicts}, then {@link
   * Index#writeTreeTo} this repository to commit the result.
   *
   * @throws GitException {@link ErrorCode#MERGE_CONFLICT} with {@link MergeOptions#failOnConflict}
   */
  public Index mergeCommits(Oid ours, Oid theirs, MergeOptions options) {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = Native.allocateOutPointer(arena);
      Native.check(
          git2().git_merge_commits(
              out,
              requireOpenPointer(),
              lookupFreedWith(arena, ours, ObjectType.COMMIT.libgit2Value()),
              lookupFreedWith(arena, theirs, ObjectType.COMMIT.libgit2Value()),
              options.toNative(arena)));
      return new Index(Native.readPointer(out), this);
    }
  }

  /**
   * A three-way merge of trees in memory, like {@link #mergeCommits} with the base given rather than
   * computed.
   *
   * @param ancestor the base tree, or {@code null} for none, as for unrelated histories
   */
  public Index mergeTrees(Oid ancestor, Oid ours, Oid theirs, MergeOptions options) {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = Native.allocateOutPointer(arena);
      Native.check(
          git2().git_merge_trees(
              out,
              requireOpenPointer(),
              ancestor == null ? MemorySegment.NULL : lookupFreedWith(arena, ancestor, ObjectType.TREE.libgit2Value()),
              lookupFreedWith(arena, ours, ObjectType.TREE.libgit2Value()),
              lookupFreedWith(arena, theirs, ObjectType.TREE.libgit2Value()),
              options.toNative(arena)));
      return new Index(Native.readPointer(out), this);
    }
  }

  /** {@link #cherrypick(Oid, CherrypickOptions)} with default options. */
  public void cherrypick(Oid commit) {
    cherrypick(commit, new CherrypickOptions());
  }

  /**
   * {@code git cherry-pick --no-commit <commit>}: applies the changes {@code commit} made to HEAD's
   * index and work tree, leaving conflicts in the index, and records {@code CHERRY_PICK_HEAD} and the
   * commit's message in {@code MERGE_MSG}. Commit the result, then call {@link #stateCleanup}.
   *
   * @throws GitException {@link ErrorCode#CONFLICT} if local changes are in the way, {@link
   *     ErrorCode#GENERIC} for a merge commit without {@link CherrypickOptions#mainline}
   */
  public void cherrypick(Oid commit, CherrypickOptions options) {
    try (Arena arena = Arena.ofConfined()) {
      Native.check(
          git2().git_cherrypick(
              requireOpenPointer(),
              lookupFreedWith(arena, commit, ObjectType.COMMIT.libgit2Value()),
              options.toNative(arena)));
    }
  }

  /**
   * Cherry-picks {@code commit} onto {@code ours} in memory, touching neither HEAD, the index nor the
   * work tree; {@link Index#writeTreeTo} writes the result.
   *
   * @param mainline for a merge commit, the 1-based parent the change is replayed relative to; else
   *     {@code 0}
   * @throws IllegalArgumentException if {@code mainline} is negative
   * @throws GitException {@link ErrorCode#GENERIC} for a merge commit with {@code mainline} 0
   */
  public Index cherrypickCommit(Oid commit, Oid ours, int mainline, MergeOptions options) {
    Mainline.check(mainline);
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = Native.allocateOutPointer(arena);
      Native.check(
          git2().git_cherrypick_commit(
              out,
              requireOpenPointer(),
              lookupFreedWith(arena, commit, ObjectType.COMMIT.libgit2Value()),
              lookupFreedWith(arena, ours, ObjectType.COMMIT.libgit2Value()),
              mainline,
              options.toNative(arena)));
      return new Index(Native.readPointer(out), this);
    }
  }

  /** {@link #revert(Oid, RevertOptions)} with default options. */
  public void revert(Oid commit) {
    revert(commit, new RevertOptions());
  }

  /**
   * {@code git revert --no-commit <commit>}: applies the reverse of {@code commit}'s changes to
   * HEAD's index and work tree, leaving conflicts in the index, and records {@code REVERT_HEAD} and a
   * {@code Revert "<summary>"} message in {@code MERGE_MSG}. Commit the result, then call {@link
   * #stateCleanup}.
   *
   * @throws GitException {@link ErrorCode#CONFLICT} if local changes are in the way, {@link
   *     ErrorCode#GENERIC} for a merge commit without {@link RevertOptions#mainline}
   */
  public void revert(Oid commit, RevertOptions options) {
    try (Arena arena = Arena.ofConfined()) {
      Native.check(
          git2().git_revert(
              requireOpenPointer(),
              lookupFreedWith(arena, commit, ObjectType.COMMIT.libgit2Value()),
              options.toNative(arena)));
    }
  }

  /**
   * Reverts {@code commit} on top of {@code ours} in memory, touching neither HEAD, the index nor the
   * work tree; {@link Index#writeTreeTo} writes the result.
   *
   * @param mainline for a merge commit, the 1-based parent the change is reverted relative to; else
   *     {@code 0}
   * @throws IllegalArgumentException if {@code mainline} is negative
   * @throws GitException {@link ErrorCode#GENERIC} for a merge commit with {@code mainline} 0
   */
  public Index revertCommit(Oid commit, Oid ours, int mainline, MergeOptions options) {
    Mainline.check(mainline);
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = Native.allocateOutPointer(arena);
      Native.check(
          git2().git_revert_commit(
              out,
              requireOpenPointer(),
              lookupFreedWith(arena, commit, ObjectType.COMMIT.libgit2Value()),
              lookupFreedWith(arena, ours, ObjectType.COMMIT.libgit2Value()),
              mainline,
              options.toNative(arena)));
      return new Index(Native.readPointer(out), this);
    }
  }

  /** {@link #rebase(AnnotatedCommit, AnnotatedCommit, AnnotatedCommit, RebaseOptions)} with default options. */
  public Rebase rebase(AnnotatedCommit branch, AnnotatedCommit upstream, AnnotatedCommit onto) {
    return rebase(branch, upstream, onto, new RebaseOptions());
  }

  /**
   * {@code git rebase --merge --onto <onto> <upstream> <branch>}: plans to replay the commits of
   * {@code branch} that {@code upstream} lacks onto {@code onto}, leaving merge commits out as git
   * does, and, unless {@linkplain RebaseOptions#inMemory in memory}, checks out {@code onto} and
   * writes {@code .git/rebase-merge}. Drive the returned {@link Rebase} to apply them.
   *
   * @param branch the branch to rebase, or {@code null} for HEAD
   * @param upstream the commits to leave out, or {@code null} to replay all of {@code branch}
   * @param onto where to replay them, or {@code null} for {@code upstream}
   * @throws IllegalArgumentException if both {@code upstream} and {@code onto} are {@code null}
   * @throws GitException of {@link ErrorClass#REBASE} if the index or work tree has changes or a
   *     rebase is already in progress; libgit2 reports both as {@link ErrorCode#GENERIC}
   */
  public Rebase rebase(AnnotatedCommit branch, AnnotatedCommit upstream, AnnotatedCommit onto, RebaseOptions options) {
    return rebase(branch, upstream, onto, options, new RebaseSquash(this));
  }

  Rebase rebase(
      AnnotatedCommit branch,
      AnnotatedCommit upstream,
      AnnotatedCommit onto,
      RebaseOptions options,
      RebaseSquash squash) {
    if (upstream == null && onto == null) {
      throw new IllegalArgumentException("A rebase needs an upstream or a commit to rebase onto");
    }
    Arena optionsArena = Arena.ofConfined();
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = Native.allocateOutPointer(arena);
      Native.check(
          git2().git_rebase_init(
              out,
              requireOpenPointer(),
              pointerOrNull(branch),
              pointerOrNull(upstream),
              pointerOrNull(onto),
              options.toNative(optionsArena, squash)));
      return new Rebase(Native.readPointer(out), this, optionsArena, squash, options.isInMemory());
    } catch (RuntimeException e) {
      optionsArena.close();
      throw e;
    }
  }

  /** {@link #openRebase(RebaseOptions)} with default options. */
  public Rebase openRebase() {
    return openRebase(new RebaseOptions());
  }

  /**
   * Resumes the rebase in progress in the work tree, such as one left by {@code git rebase} or by a
   * {@link Rebase} that stopped at a conflict.
   *
   * @throws GitException {@link ErrorCode#NOT_FOUND} if no rebase is in progress
   */
  public Rebase openRebase(RebaseOptions options) {
    Arena optionsArena = Arena.ofConfined();
    RebaseSquash squash = new RebaseSquash(this);
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = Native.allocateOutPointer(arena);
      Native.check(git2().git_rebase_open(out, requireOpenPointer(), options.toNative(optionsArena, squash)));
      return new Rebase(Native.readPointer(out), this, optionsArena, squash, false);
    } catch (RuntimeException e) {
      optionsArena.close();
      throw e;
    }
  }

  private static MemorySegment pointerOrNull(AnnotatedCommit commit) {
    return commit == null ? MemorySegment.NULL : commit.requireOpenPointer();
  }

  /**
   * The reflog of a reference, such as {@code HEAD} or {@code refs/heads/main}. A reference without
   * one gets an empty reflog file, as libgit2 creates it on reading.
   *
   * @param name the full reference name
   */
  public Reflog reflog(String name) {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = Native.allocateOutPointer(arena);
      Native.check(git2().git_reflog_read(out, requireOpenPointer(), arena.allocateFrom(name)));
      return new Reflog(Native.readPointer(out), this);
    }
  }

  /**
   * Moves a reference's reflog to a new name, as renaming a branch does.
   *
   * @param oldName the full name of the reference whose reflog moves
   * @param newName the full reference name it moves to
   * @throws GitException {@link ErrorCode#INVALID_SPEC} if {@code newName} is not a valid reference
   *     name
   */
  public void reflogRename(String oldName, String newName) {
    try (Arena arena = Arena.ofConfined()) {
      Native.check(
          git2().git_reflog_rename(
              requireOpenPointer(), arena.allocateFrom(oldName), arena.allocateFrom(newName)));
    }
  }

  /**
   * Deletes a reference's reflog; a reference without one is left alone.
   *
   * @param name the full reference name
   */
  public void reflogDelete(String name) {
    try (Arena arena = Arena.ofConfined()) {
      Native.check(git2().git_reflog_delete(requireOpenPointer(), arena.allocateFrom(name)));
    }
  }

  /** {@link #stashSave(Signature, StashSaveOptions)} with default options: {@code git stash}. */
  public Optional<Oid> stashSave(Signature stasher) {
    return stashSave(stasher, new StashSaveOptions());
  }

  /**
   * {@code git stash push}: saves local changes as a stash commit, {@code stash@{0}}, and resets them
   * away as the options say.
   *
   * @param stasher who stashed, recorded as the stash commit's author and committer
   * @param options what to save and what to reset
   * @return the stash commit; empty when there is nothing to stash, as {@code git stash} reports "No
   *     local changes to save"
   * @throws GitException {@link ErrorCode#UNBORN_BRANCH} before the first commit; if resetting
   *     {@link StashSaveOptions#paths} fails, the stash is already saved, the message names it, and
   *     the work tree may be partly reset
   */
  public Optional<Oid> stashSave(Signature stasher, StashSaveOptions options) {
    Objects.requireNonNull(stasher, "stasher");
    Oid stash;
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment id = git2().git_oid$allocate(arena);
      int result = git2().git_stash_save_with_opts(id, requireOpenPointer(), options.toNative(arena, stasher));
      if (result == ErrorCode.NOT_FOUND.libgit2Value()) {
        return Optional.empty();
      }
      Native.check(result);
      stash = Native.toOidOrNull(id);
    }
    try {
      options.resetStashedPaths(this);
    } catch (GitException e) {
      throw new GitException(
          e.code(), e.errorClass(), "saved stash " + stash + " but could not reset its paths: " + e.getMessage(), e);
    }
    return Optional.of(stash);
  }

  /** {@link #stashApply(int, StashApplyOptions)} with default options: {@code git stash apply}. */
  public void stashApply(int index) {
    stashApply(index, new StashApplyOptions());
  }

  /**
   * {@code git stash apply stash@{<index>}}: brings the stashed changes back, keeping the stash.
   *
   * @param index the stash, {@code 0} for the newest
   * @param options how to bring it back
   * @throws GitException {@link ErrorCode#NOT_FOUND} if there is no such stash, {@link
   *     ErrorCode#UNCOMMITTED} if the index has staged changes, {@link ErrorCode#CONFLICT} if local
   *     changes are in the way or, with {@link StashApplyOptions#reinstateIndex}, the index cannot be
   *     restored; the index and work tree are then left as they were
   */
  public void stashApply(int index, StashApplyOptions options) {
    applyStash(index, options, (repository, position, nativeOptions) ->
        git2().git_stash_apply(repository, position, nativeOptions));
  }

  /** {@link #stashPop(int, StashApplyOptions)} with default options: {@code git stash pop}. */
  public void stashPop(int index) {
    stashPop(index, new StashApplyOptions());
  }

  /**
   * {@code git stash pop stash@{<index>}}: {@link #stashApply}, then drops the stash if it applied
   * cleanly.
   *
   * @param index the stash, {@code 0} for the newest
   * @param options how to bring it back
   * @throws GitException as {@link #stashApply(int, StashApplyOptions)}; the stash is then kept
   */
  public void stashPop(int index, StashApplyOptions options) {
    applyStash(index, options, (repository, position, nativeOptions) ->
        git2().git_stash_pop(repository, position, nativeOptions));
  }

  private interface StashApplyCall {
    int apply(MemorySegment repository, long index, MemorySegment options);
  }

  private void applyStash(int index, StashApplyOptions options, StashApplyCall call) {
    AtomicReference<Throwable> failure = new AtomicReference<>();
    try (Arena arena = Arena.ofConfined()) {
      int result = call.apply(requireOpenPointer(), stashIndex(index), options.toNative(arena, failure));
      Throwable thrown = failure.get();
      if (thrown != null) {
        throw new GitException(ErrorCode.USER, ErrorClass.CALLBACK, "a callback failed: " + thrown, thrown);
      }
      Native.check(result);
    }
  }

  /**
   * {@code git stash drop stash@{<index>}}: deletes the stash; the ones after it move up by one.
   *
   * @throws GitException {@link ErrorCode#NOT_FOUND} if there is no such stash
   */
  public void stashDrop(int index) {
    Native.check(git2().git_stash_drop(requireOpenPointer(), stashIndex(index)));
  }

  /** {@code git stash list}: the stashes, newest first. */
  public List<StashEntry> stashes() {
    List<StashEntry> stashes = new ArrayList<>();
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment callback =
          git2().git_stash_cb$allocate(
              (index, message, id, payload) -> {
                stashes.add(
                    new StashEntry((int) index, Native.readCStringOrNull(message), Native.toOidOrNull(id)));
                return 0;
              },
              arena);
      Native.check(git2().git_stash_foreach(requireOpenPointer(), callback, MemorySegment.NULL));
    }
    return List.copyOf(stashes);
  }

  private static long stashIndex(int index) {
    if (index < 0) {
      throw new IllegalArgumentException("A stash index counts from 0, not " + index);
    }
    return index;
  }

  /** The operation in progress, such as {@link RepositoryState#MERGE} after a conflicted merge. */
  public RepositoryState state() {
    return RepositoryState.fromLibgit2(Native.check(git2().git_repository_state(requireOpenPointer())));
  }

  /**
   * Ends a merge, revert or cherry-pick by removing {@code MERGE_HEAD}, {@code MERGE_MSG} and the like,
   * as committing or {@code git merge --abort} does; the index and work tree are untouched.
   */
  public void stateCleanup() {
    Native.check(git2().git_repository_state_cleanup(requireOpenPointer()));
  }

  List<Oid> mergeHeads() {
    List<Oid> heads = new ArrayList<>();
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment callback =
          git2().git_repository_mergehead_foreach_cb$allocate(
              (id, payload) -> {
                heads.add(Native.toOidOrNull(id));
                return 0;
              },
              arena);
      int result = git2().git_repository_mergehead_foreach(requireOpenPointer(), callback, MemorySegment.NULL);
      if (result != ErrorCode.NOT_FOUND.libgit2Value()) {
        Native.check(result);
      }
    }
    return heads;
  }

  /**
   * The author and committer {@code git commit} would use: {@code GIT_AUTHOR_*} and {@code
   * GIT_COMMITTER_*}, else {@code user.*}.
   */
  List<Signature> signaturesFromEnvironment() {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment author = Native.allocateOutPointer(arena);
      MemorySegment committer = Native.allocateOutPointer(arena);
      Native.check(git2().git_signature_default_from_env(author, committer, requireOpenPointer()));
      try {
        return List.of(
            Signature.fromNative(Native.readPointer(author)), Signature.fromNative(Native.readPointer(committer)));
      } finally {
        git2().git_signature_free(Native.readPointer(author));
        git2().git_signature_free(Native.readPointer(committer));
      }
    }
  }

  /**
   * {@code user.name} and {@code user.email} from this repository's config, now.
   *
   * @throws GitException {@link ErrorCode#NOT_FOUND} if either is not set
   */
  Signature signatureFromConfig() {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = Native.allocateOutPointer(arena);
      Native.check(git2().git_signature_default(out, requireOpenPointer()));
      try {
        return Signature.fromNative(Native.readPointer(out));
      } finally {
        git2().git_signature_free(Native.readPointer(out));
      }
    }
  }

  /**
   * {@code git -c key=value}: adds read-only {@code key=value} settings above every config file, in
   * memory, for as long as this repository is open; nothing is written.
   */
  void overrideConfig(List<String> keyValues) {
    try (Arena arena = Arena.ofConfined();
        Config config = config()) {
      MemorySegment options = git2().git_config_backend_memory_options$allocate(arena);
      Native.check(git2().git_config_backend_memory_options_init(
          options, git2().GIT_CONFIG_BACKEND_MEMORY_OPTIONS_VERSION()));
      git2().git_config_backend_memory_options$backend_type(options, arena.allocateFrom("command line"));
      MemorySegment values = arena.allocate(ValueLayout.ADDRESS, keyValues.size());
      for (int i = 0; i < keyValues.size(); i++) {
        values.setAtIndex(ValueLayout.ADDRESS, i, arena.allocateFrom(keyValues.get(i)));
      }
      MemorySegment out = Native.allocateOutPointer(arena);
      Native.check(git2().git_config_backend_from_values(out, values, keyValues.size(), options));
      MemorySegment backend = Native.readPointer(out).reinterpret(git2().git_config_backend$sizeof());
      int added = git2().git_config_add_backend(
          config.requireOpenPointer(), backend, git2().GIT_CONFIG_LEVEL_APP(), requireOpenPointer(), 1);
      if (added < 0) {
        GitException failure = Native.lastError(added);
        git2().git_config_backend$free$invoke(git2().git_config_backend$free(backend), backend);
        throw failure;
      }
    }
  }

  /** {@code .git/MERGE_MSG}: the message git prepared for the commit that ends a merge; empty if none. */
  public Optional<String> message() {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment buf = git2().git_buf$allocate(arena);
      int result = git2().git_repository_message(buf, requireOpenPointer());
      if (result == ErrorCode.NOT_FOUND.libgit2Value()) {
        return Optional.empty();
      }
      Native.check(result);
      return Optional.of(Native.readAndDisposeGitBuf(buf));
    }
  }

  /** Deletes {@code .git/MERGE_MSG}. */
  public void messageRemove() {
    Native.check(git2().git_repository_message_remove(requireOpenPointer()));
  }

  private static MemorySegment annotatedCommitArray(Arena arena, List<AnnotatedCommit> commits) {
    if (commits.isEmpty()) {
      throw new IllegalArgumentException("A merge needs at least one commit to merge");
    }
    MemorySegment pointers = arena.allocate(ValueLayout.ADDRESS, commits.size());
    for (int i = 0; i < commits.size(); i++) {
      pointers.setAtIndex(ValueLayout.ADDRESS, i, commits.get(i).requireOpenPointer());
    }
    return pointers;
  }

  private static boolean needsConfigEscape(String value) {
    return value != null && value.chars().anyMatch(c -> "\n\t\b\"\\".indexOf(c) >= 0);
  }

  private static MergeAnalysisResult analysisResult(MemorySegment analysis, MemorySegment preference) {
    return new MergeAnalysisResult(
        MergeAnalysis.fromLibgit2(analysis.get(ValueLayout.JAVA_INT, 0)),
        MergePreference.fromLibgit2(preference.get(ValueLayout.JAVA_INT, 0)));
  }

  private static MemorySegment allocateOidArray(Arena arena, List<Oid> commits) {
    if (commits.size() < 2) {
      throw new IllegalArgumentException("A merge base needs at least two commits, not " + commits.size());
    }
    MemorySegment ids = git2().git_oid$allocateArray(commits.size(), arena);
    for (int i = 0; i < commits.size(); i++) {
      git2().git_oid$asSlice(ids, i).copyFrom(Native.allocateNativeOid(arena, commits.get(i)));
    }
    return ids;
  }

  private static Optional<Oid> optionalOid(MemorySegment out, int result) {
    if (result == ErrorCode.NOT_FOUND.libgit2Value()) {
      return Optional.empty();
    }
    Native.check(result);
    return Optional.of(Native.toOidOrNull(out));
  }

  private static List<Oid> oids(MemorySegment oidArray, int result) {
    if (result == ErrorCode.NOT_FOUND.libgit2Value()) {
      return List.of();
    }
    Native.check(result);
    try {
      long count = git2().git_oidarray$count(oidArray);
      MemorySegment ids = git2().git_oidarray$ids(oidArray).reinterpret(count * git2().git_oid$sizeof());
      List<Oid> oids = new ArrayList<>();
      for (long i = 0; i < count; i++) {
        oids.add(Native.toOidOrNull(git2().git_oid$asSlice(ids, i)));
      }
      return List.copyOf(oids);
    } finally {
      git2().git_oidarray_dispose(oidArray);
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

  /** The staging area, for {@code git add} and {@code git write-tree}. */
  public Index index() {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = Native.allocateOutPointer(arena);
      Native.check(git2().git_repository_index(out, requireOpenPointer()));
      return new Index(Native.readPointer(out), this);
    }
  }

  /** The repository's object database; close it when done. */
  public Odb odb() {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = Native.allocateOutPointer(arena);
      Native.check(git2().git_repository_odb(out, requireOpenPointer()));
      return new Odb(Native.readPointer(out), this);
    }
  }

  /** {@code git hash-object -w --stdin}: writes {@code content} as a blob. */
  public Oid blob(byte[] content) {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment id = git2().git_oid$allocate(arena);
      Native.check(
          git2().git_blob_create_from_buffer(
              id, requireOpenPointer(), arena.allocateFrom(ValueLayout.JAVA_BYTE, content), content.length));
      return Native.toOidOrNull(id);
    }
  }

  /** An empty {@link TreeBuilder}, for trees the index would refuse or that need no working tree. */
  public TreeBuilder treeBuilder() {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = Native.allocateOutPointer(arena);
      Native.check(git2().git_treebuilder_new(out, requireOpenPointer(), MemorySegment.NULL));
      return new TreeBuilder(Native.readPointer(out), this);
    }
  }

  /** {@code git status --porcelain --untracked-files=all}; see {@link #statuses(StatusOptions)}. */
  public List<StatusEntry> statuses() {
    return statuses(new StatusOptions());
  }

  /**
   * {@code git status --porcelain}: every path that differs between {@code HEAD}, the index and the
   * working tree, sorted by path, ignoring case when the repository does ({@code core.ignorecase},
   * as on Windows and macOS).
   *
   * @throws GitException {@link ErrorCode#BARE_REPO} in a bare repository
   */
  public List<StatusEntry> statuses(StatusOptions options) {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = Native.allocateOutPointer(arena);
      Native.check(git2().git_status_list_new(out, requireOpenPointer(), options.toNative(arena)));
      MemorySegment list = Native.readPointer(out);
      try {
        long count = git2().git_status_list_entrycount(list);
        List<StatusEntry> entries = new ArrayList<>();
        for (long i = 0; i < count; i++) {
          entries.add(StatusEntry.fromNative(git2().git_status_byindex(list, i)));
        }
        return List.copyOf(entries);
      } finally {
        git2().git_status_list_free(list);
      }
    }
  }

  /**
   * The status of one file, empty when it is unchanged ({@code git_status_file}, git2-rs {@code
   * status_file}).
   *
   * @param path relative to the working tree, with {@code /} as separator
   * @throws GitException {@link ErrorCode#NOT_FOUND} if the file is in none of {@code HEAD}, the
   *     index and the working tree; {@link ErrorCode#AMBIGUOUS} if {@code path} is a directory
   */
  public Set<Status> statusFile(String path) {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment flags = arena.allocate(ValueLayout.JAVA_INT);
      Native.check(git2().git_status_file(flags, requireOpenPointer(), arena.allocateFrom(path)));
      return Status.fromLibgit2(flags.get(ValueLayout.JAVA_INT, 0));
    }
  }

  /**
   * {@code git check-ignore -q --no-index <path>}: whether the ignore rules would leave {@code path}
   * untracked, whether or not it exists ({@code git_status_should_ignore}, git2-rs {@code
   * status_should_ignore}).
   *
   * @param path relative to the working tree, with {@code /} as separator
   */
  public boolean statusShouldIgnore(String path) {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment ignored = arena.allocate(ValueLayout.JAVA_INT);
      Native.check(git2().git_status_should_ignore(ignored, requireOpenPointer(), arena.allocateFrom(path)));
      return ignored.get(ValueLayout.JAVA_INT, 0) != 0;
    }
  }

  /**
   * {@code git describe <commit>}: the nearest tag reachable from {@code commit}, such as {@code
   * v1.0-2-g1a2b3c4} ({@code git_describe_commit}, git2-rs {@code Object::describe}).
   *
   * @throws GitException of {@link ErrorClass#DESCRIBE} if no tag is reachable and {@link
   *     DescribeOptions#showCommitIdAsFallback} is off
   */
  public String describe(Oid commit, DescribeOptions options) {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = Native.allocateOutPointer(arena);
      Native.check(
          git2().git_describe_commit(
              out, lookupFreedWith(arena, commit, ObjectType.COMMIT.libgit2Value()), options.toNative(arena)));
      return formatAndFree(arena, Native.readPointer(out), options);
    }
  }

  /**
   * {@code git describe [--dirty]}: describes {@code HEAD}, adding {@link
   * DescribeOptions#dirtySuffix} when the working tree differs ({@code git_describe_workdir}, git2-rs
   * {@code Repository::describe}).
   *
   * @throws GitException of {@link ErrorClass#DESCRIBE} if no tag is reachable and {@link
   *     DescribeOptions#showCommitIdAsFallback} is off
   */
  public String describeWorkTree(DescribeOptions options) {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = Native.allocateOutPointer(arena);
      Native.check(git2().git_describe_workdir(out, requireOpenPointer(), options.toNative(arena)));
      return formatAndFree(arena, Native.readPointer(out), options);
    }
  }

  /** {@link #nameRev(Oid, NameRevOptions)} with every reference. */
  public Optional<String> nameRev(Oid id) {
    return nameRev(id, new NameRevOptions());
  }

  /**
   * {@code git name-rev <id>}: a name for a commit relative to the references that reach it, such as
   * {@code main~2}, {@code tags/v1.0^0} or {@code feature~1^2}; empty where git prints {@code
   * undefined}. It follows git's rules: a tag wins over any other reference, and otherwise the nearer
   * name wins, a step to a merge's second or later parent counting as 65535 steps, with the older
   * reference breaking a tie. libgit2 has no name-rev, so this is a port of git's walk; for an object
   * other than a commit, it is the name of a reference that points straight at it.
   *
   * @throws GitException {@link ErrorCode#NOT_FOUND} if there is no object with this id
   */
  public Optional<String> nameRev(Oid id, NameRevOptions options) {
    return NameRev.name(this, id, options);
  }

  private static String formatAndFree(Arena arena, MemorySegment result, DescribeOptions options) {
    MemorySegment buffer = git2().git_buf$allocate(arena);
    try {
      Native.check(git2().git_describe_format(buffer, result, options.toNativeFormat(arena)));
      return Native.readCStringOrNull(git2().git_buf$ptr(buffer));
    } finally {
      git2().git_buf_dispose(buffer);
      git2().git_describe_result_free(result);
    }
  }

  /**
   * {@code git notes add [-f] -m <message> <target>}: attaches a note to {@code target}, committing
   * it to {@code notesRef} ({@code git_note_create}, git2-rs {@code note}).
   *
   * @param notesRef such as {@code refs/notes/review}; {@code null} for {@link #noteDefaultRef()}
   * @param force replaces an existing note instead of failing with {@link ErrorCode#EXISTS}
   * @return the note's blob id
   */
  public Oid note(String notesRef, Signature author, Signature committer, Oid target, String message, boolean force) {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = git2().git_oid$allocate(arena);
      Native.check(
          git2().git_note_create(
              out,
              requireOpenPointer(),
              Native.allocateOrNull(arena, notesRef),
              author.toNativeFreedWith(arena),
              committer.toNativeFreedWith(arena),
              Native.allocateNativeOid(arena, target),
              arena.allocateFrom(message),
              force ? 1 : 0));
      return Native.toOidOrNull(out);
    }
  }

  /**
   * {@code git notes show <target>}: the note attached to {@code target}, empty if there is none
   * ({@code git_note_read}, git2-rs {@code find_note}).
   *
   * @param notesRef {@code null} for {@link #noteDefaultRef()}
   */
  public Optional<Note> findNote(String notesRef, Oid target) {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = Native.allocateOutPointer(arena);
      int result =
          git2().git_note_read(
              out,
              requireOpenPointer(),
              Native.allocateOrNull(arena, notesRef),
              Native.allocateNativeOid(arena, target));
      if (result == ErrorCode.NOT_FOUND.libgit2Value()) {
        return Optional.empty();
      }
      Native.check(result);
      MemorySegment note = Native.readPointer(out);
      try {
        return Optional.of(Note.fromNative(note));
      } finally {
        git2().git_note_free(note);
      }
    }
  }

  /**
   * {@code git notes remove <target>}: commits the removal of {@code target}'s note ({@code
   * git_note_remove}, git2-rs {@code note_delete}).
   *
   * @param notesRef {@code null} for {@link #noteDefaultRef()}
   * @throws GitException {@link ErrorCode#NOT_FOUND} if {@code target} has no note
   */
  public void noteDelete(String notesRef, Signature author, Signature committer, Oid target) {
    try (Arena arena = Arena.ofConfined()) {
      Native.check(
          git2().git_note_remove(
              requireOpenPointer(),
              Native.allocateOrNull(arena, notesRef),
              author.toNativeFreedWith(arena),
              committer.toNativeFreedWith(arena),
              Native.allocateNativeOid(arena, target)));
    }
  }

  /**
   * {@code git notes list}: every note in {@code notesRef}, empty if that reference does not exist
   * ({@code git_note_iterator_new}, git2-rs {@code notes}).
   *
   * @param notesRef {@code null} for {@link #noteDefaultRef()}
   */
  public List<NoteEntry> notes(String notesRef) {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = Native.allocateOutPointer(arena);
      int result = git2().git_note_iterator_new(out, requireOpenPointer(), Native.allocateOrNull(arena, notesRef));
      if (result == ErrorCode.NOT_FOUND.libgit2Value()) {
        return List.of();
      }
      Native.check(result);
      MemorySegment iterator = Native.readPointer(out);
      try {
        MemorySegment noteId = git2().git_oid$allocate(arena);
        MemorySegment annotatedId = git2().git_oid$allocate(arena);
        List<NoteEntry> entries = new ArrayList<>();
        int next;
        while ((next = git2().git_note_next(noteId, annotatedId, iterator)) == 0) {
          entries.add(new NoteEntry(Native.toOidOrNull(noteId), Native.toOidOrNull(annotatedId)));
        }
        if (next != git2().GIT_ITEROVER()) {
          Native.check(next);
        }
        return List.copyOf(entries);
      } finally {
        git2().git_note_iterator_free(iterator);
      }
    }
  }

  /** {@code git notes get-ref}: {@code core.notesRef}, else {@code refs/notes/commits}. */
  public String noteDefaultRef() {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment buffer = git2().git_buf$allocate(arena);
      try {
        Native.check(git2().git_note_default_ref(buffer, requireOpenPointer()));
        return Native.readCStringOrNull(git2().git_buf$ptr(buffer));
      } finally {
        git2().git_buf_dispose(buffer);
      }
    }
  }

  /**
   * {@code git diff <old> <new>}: the changes from one tree to another ({@code
   * git_diff_tree_to_tree}, git2-rs {@code diff_tree_to_tree}).
   *
   * @param oldTree {@code null} for the empty tree, so every file is added
   * @param newTree {@code null} for the empty tree, so every file is deleted
   */
  public Diff diffTreeToTree(Oid oldTree, Oid newTree, DiffOptions options) {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = Native.allocateOutPointer(arena);
      Native.check(
          git2().git_diff_tree_to_tree(
              out, requireOpenPointer(), treeOrNull(arena, oldTree), treeOrNull(arena, newTree), options.toNative(arena)));
      return new Diff(Native.readPointer(out), this);
    }
  }

  /**
   * {@code git diff --cached <tree>}: the changes staged in the index since {@code tree} ({@code
   * git_diff_tree_to_index}, git2-rs {@code diff_tree_to_index}).
   *
   * @param tree {@code null} for the empty tree, as on an unborn branch
   */
  public Diff diffTreeToIndex(Oid tree, DiffOptions options) {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = Native.allocateOutPointer(arena);
      Native.check(
          git2().git_diff_tree_to_index(
              out, requireOpenPointer(), treeOrNull(arena, tree), MemorySegment.NULL, options.toNative(arena)));
      return new Diff(Native.readPointer(out), this);
    }
  }

  /**
   * {@code git diff}: the changes in the working tree not staged in the index ({@code
   * git_diff_index_to_workdir}, git2-rs {@code diff_index_to_workdir}).
   */
  public Diff diffIndexToWorkTree(DiffOptions options) {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = Native.allocateOutPointer(arena);
      Native.check(
          git2().git_diff_index_to_workdir(out, requireOpenPointer(), MemorySegment.NULL, options.toNative(arena)));
      return new Diff(Native.readPointer(out), this);
    }
  }

  /**
   * The working tree against {@code tree} file by file, ignoring the index, so a file deleted from
   * the index but still on disk shows as unchanged ({@code git_diff_tree_to_workdir}, git2-rs {@code
   * diff_tree_to_workdir}). {@link #diffTreeToWorkTreeWithIndex} is {@code git diff <tree>}.
   *
   * @param tree {@code null} for the empty tree
   */
  public Diff diffTreeToWorkTree(Oid tree, DiffOptions options) {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = Native.allocateOutPointer(arena);
      Native.check(
          git2().git_diff_tree_to_workdir(out, requireOpenPointer(), treeOrNull(arena, tree), options.toNative(arena)));
      return new Diff(Native.readPointer(out), this);
    }
  }

  /**
   * {@code git diff <tree>}: the changes in the working tree, staged or not, since {@code tree}
   * ({@code git_diff_tree_to_workdir_with_index}, git2-rs {@code diff_tree_to_workdir_with_index}).
   *
   * @param tree {@code null} for the empty tree
   */
  public Diff diffTreeToWorkTreeWithIndex(Oid tree, DiffOptions options) {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = Native.allocateOutPointer(arena);
      Native.check(
          git2().git_diff_tree_to_workdir_with_index(
              out, requireOpenPointer(), treeOrNull(arena, tree), options.toNative(arena)));
      return new Diff(Native.readPointer(out), this);
    }
  }

  private MemorySegment treeOrNull(Arena arena, Oid tree) {
    return tree == null ? MemorySegment.NULL : lookupFreedWith(arena, tree, ObjectType.TREE.libgit2Value());
  }

  /** {@code git blame HEAD -- <path>}; see {@link #blameFile(String, BlameOptions)}. */
  public Blame blameFile(String path) {
    return blameFile(path, new BlameOptions());
  }

  /**
   * {@code git blame -- <path>}: the commit that last changed each line of the committed file
   * ({@code git_blame_file}, git2-rs {@code blame_file}). Blame uncommitted edits with {@link
   * Blame#blameBuffer}.
   *
   * @param path relative to the working tree, with {@code /} as separator
   * @throws GitException {@link ErrorCode#NOT_FOUND} if the file is not in the blamed commit
   */
  public Blame blameFile(String path, BlameOptions options) {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = Native.allocateOutPointer(arena);
      Native.check(git2().git_blame_file(out, requireOpenPointer(), arena.allocateFrom(path), options.toNative(arena)));
      return new Blame(Native.readPointer(out), this);
    }
  }

  /** {@link #archive(GitObject, OutputStream, ArchiveOptions)} as a tar of the whole tree. */
  public void archive(GitObject treeish, OutputStream out) {
    archive(treeish, out, new ArchiveOptions());
  }

  /**
   * {@code git archive}: writes a commit's or a tree's files to {@code out}, which stays open. Like
   * git, it applies the {@code .gitattributes} filters, line endings included, and leaves out paths
   * marked {@code export-ignore}, reading {@code .gitattributes} from the archived tree alone, never
   * the index or the work tree; it does not expand {@code export-subst}. A commit, or a tag of one,
   * gives every entry its committer time and records its id, as the tar's pax comment or the zip's
   * comment; a tree, or a tag of one, gets the current time. A directory whose name this file system
   * cannot hold, such as {@code a:b} on Windows, is still archived, but only patterns that need no
   * directory, like {@code *.log}, match beneath it.
   *
   * @throws GitException {@link ErrorCode#NOT_FOUND} if one of {@link ArchiveOptions#paths} matches
   *     nothing, as git's "pathspec did not match any files"; {@link ErrorCode#INVALID} if a tree
   *     entry is named {@code .}, {@code ..} or holds a {@code /} or {@code \}; {@link
   *     ErrorCode#NOT_SUPPORTED} for a zip that would need ZIP64
   * @throws UncheckedIOException if writing to {@code out} fails
   */
  public void archive(GitObject treeish, OutputStream out, ArchiveOptions options) {
    Archiver.archive(this, treeish, Objects.requireNonNull(out, "out"), options);
  }

  /** An empty {@link Revwalk}; push at least one commit, such as with {@link Revwalk#pushHead()}. */
  public Revwalk revwalk() {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = Native.allocateOutPointer(arena);
      Native.check(git2().git_revwalk_new(out, requireOpenPointer()));
      return new Revwalk(Native.readPointer(out), this);
    }
  }

  /**
   * A writer of this repository's {@code objects/info/commit-graph}, for {@code git commit-graph
   * write}.
   *
   * @throws GitException {@link ErrorCode#NOT_SUPPORTED} for a SHA-256 repository: libgit2 marks every
   *     commit-graph it writes as holding SHA-1 ids, so git would refuse the file
   */
  public CommitGraphWriter commitGraphWriter() {
    if (objectFormat() == ObjectFormat.SHA256) {
      throw new GitException(
          ErrorCode.NOT_SUPPORTED,
          ErrorClass.ODB,
          "libgit2 cannot write a commit-graph for a SHA-256 repository: it would mark the ids as SHA-1",
          false);
    }
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment buffer = git2().git_buf$allocate(arena);
      Native.check(
          git2().git_repository_item_path(buffer, requireOpenPointer(), git2().GIT_REPOSITORY_ITEM_OBJECTS()));
      Path objects = Path.of(Native.readAndDisposeGitBuf(buffer));
      MemorySegment options = git2().git_commit_graph_writer_options$allocate(arena);
      Native.check(
          git2().git_commit_graph_writer_options_init(options, git2().GIT_COMMIT_GRAPH_WRITER_OPTIONS_VERSION()));
      git2().git_commit_graph_writer_options$oid_type(options, objectFormat().toOidType());
      MemorySegment out = Native.allocateOutPointer(arena);
      Native.check(
          git2().git_commit_graph_writer_new(out, arena.allocateFrom(objects.resolve("info").toString()), options));
      return new CommitGraphWriter(Native.readPointer(out), this);
    }
  }

  /**
   * An empty {@link PackBuilder} for this repository's object format; insert objects, then write the
   * pack.
   */
  public PackBuilder packBuilder() {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = Native.allocateOutPointer(arena);
      Native.check(git2().git_packbuilder_new(out, requireOpenPointer()));
      return new PackBuilder(Native.readPointer(out), this);
    }
  }

  /**
   * {@code git pack-refs --all}: moves every loose reference into {@code packed-refs} and deletes the
   * loose files.
   */
  public void packRefs() {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = Native.allocateOutPointer(arena);
      Native.check(git2().git_repository_refdb(out, requireOpenPointer()));
      MemorySegment refdb = Native.readPointer(out);
      try {
        Native.check(git2().git_refdb_compress(refdb));
      } finally {
        git2().git_refdb_free(refdb);
      }
    }
  }

  /**
   * {@code git show -s <id>}: the commit with that id.
   *
   * @throws GitException {@link ErrorCode#NOT_FOUND} if there is no such commit
   */
  public Commit findCommit(Oid id) {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = Native.allocateOutPointer(arena);
      Native.check(git2().git_commit_lookup(out, requireOpenPointer(), Native.allocateNativeOid(arena, id)));
      return new Commit(Native.readPointer(out), this);
    }
  }

  /**
   * {@code git ls-tree <id>}: the tree with that id, such as {@link Commit#treeId()}.
   *
   * @throws GitException {@link ErrorCode#NOT_FOUND} if there is no such tree
   */
  public Tree findTree(Oid id) {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = Native.allocateOutPointer(arena);
      Native.check(git2().git_tree_lookup(out, requireOpenPointer(), Native.allocateNativeOid(arena, id)));
      return new Tree(Native.readPointer(out), this);
    }
  }

  /**
   * {@code git cat-file blob <id>}: the blob with that id, such as {@link TreeEntry#id()} of a file.
   *
   * @throws GitException {@link ErrorCode#NOT_FOUND} if there is no such blob
   */
  public Blob findBlob(Oid id) {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = Native.allocateOutPointer(arena);
      Native.check(git2().git_blob_lookup(out, requireOpenPointer(), Native.allocateNativeOid(arena, id)));
      return new Blob(Native.readPointer(out), this);
    }
  }

  /**
   * {@code git commit-tree} plus {@code git update-ref}: writes a commit of {@code tree} and, unless
   * {@code updateRef} is {@code null}, points that reference at it. {@code "HEAD"} updates the
   * branch HEAD names, creating it on an unborn branch. Unlike {@code git commit} it runs no hooks,
   * signs nothing and reads no {@code user.*} config, so the same inputs give the same id.
   *
   * @param updateRef such as {@code HEAD} or {@code refs/heads/main}, or {@code null}
   * @param tree such as {@link Index#writeTree()} returns
   * @param parents none for a root commit; the first is the current tip of {@code updateRef}
   * @return the new commit's id
   * @throws GitException {@link ErrorCode#NOT_FOUND} if {@code tree} is not a tree or a parent not
   *     a commit of this repository, {@link ErrorCode#MODIFIED} if {@code updateRef} exists and its
   *     target is not the first parent, {@link ErrorCode#GENERIC} if a signature's name is empty or
   *     a name or email holds {@code <} or {@code >}
   */
  public Oid commit(
      String updateRef, Signature author, Signature committer, String message, Oid tree, List<Oid> parents) {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment parentPointers = commitsFreedWith(arena, parents);
      MemorySegment id = git2().git_oid$allocate(arena);
      Native.check(
          git2().git_commit_create(
              id,
              requireOpenPointer(),
              Native.allocateOrNull(arena, updateRef),
              author.toNativeFreedWith(arena),
              committer.toNativeFreedWith(arena),
              MemorySegment.NULL,
              arena.allocateFrom(message),
              lookupFreedWith(arena, tree, ObjectType.TREE.libgit2Value()),
              parents.size(),
              parentPointers));
      return Native.toOidOrNull(id);
    }
  }

  /**
   * The commit object {@link #commit} would write, without writing it (git2-rs {@code
   * commit_create_buffer}): the content to sign before {@link #commitSigned}.
   *
   * @throws GitException as {@link #commit} does
   */
  public String commitCreateBuffer(Signature author, Signature committer, String message, Oid tree, List<Oid> parents) {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment buffer = git2().git_buf$allocate(arena);
      Native.check(
          git2().git_commit_create_buffer(
              buffer,
              requireOpenPointer(),
              author.toNativeFreedWith(arena),
              committer.toNativeFreedWith(arena),
              MemorySegment.NULL,
              arena.allocateFrom(message),
              lookupFreedWith(arena, tree, ObjectType.TREE.libgit2Value()),
              parents.size(),
              commitsFreedWith(arena, parents)));
      return Native.readAndDisposeGitBuf(buffer);
    }
  }

  private MemorySegment commitsFreedWith(Arena arena, List<Oid> ids) {
    MemorySegment pointers = arena.allocate(ValueLayout.ADDRESS, ids.size());
    for (int i = 0; i < ids.size(); i++) {
      pointers.setAtIndex(ValueLayout.ADDRESS, i, lookupFreedWith(arena, ids.get(i), ObjectType.COMMIT.libgit2Value()));
    }
    return pointers;
  }

  /**
   * Writes {@code content} with {@code signature} in git's signature header for this repository's
   * object format: {@code gpgsig}, or {@code gpgsig-sha256} in a SHA-256 repository, as {@code git
   * commit -S} does (git2-rs {@code commit_signed}). No reference moves; point one at the result.
   *
   * @param content such as {@link #commitCreateBuffer} returns
   * @param signature such as {@code ssh-keygen -Y sign -n git} or {@code gpg --detach-sign --armor}
   *     writes for {@code content}
   * @throws GitException if {@code content} is not a commit object
   */
  public Oid commitSigned(String content, String signature) {
    return commitSigned(content, signature, defaultSignatureField());
  }

  /**
   * {@link #commitSigned(String, String)} with the signature in the header {@code field}.
   *
   * @throws GitException if {@code content} is not a commit object
   */
  public Oid commitSigned(String content, String signature, String field) {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment id = git2().git_oid$allocate(arena);
      Native.check(
          git2().git_commit_create_with_signature(
              id,
              requireOpenPointer(),
              arena.allocateFrom(content),
              arena.allocateFrom(signature),
              arena.allocateFrom(field)));
      return Native.toOidOrNull(id);
    }
  }

  /**
   * The signature of {@code commit} in git's signature header for this repository's object format,
   * as {@link #commitSigned(String, String)} writes it, with the data it signs (git2-rs {@code
   * extract_signature}); empty if the commit is not signed. Checking it is the caller's: libgit4j
   * holds no keys.
   *
   * @throws GitException {@link ErrorCode#NOT_FOUND} if there is no such commit
   */
  public Optional<CommitSignature> extractSignature(Oid commit) {
    return extractSignature(commit, defaultSignatureField());
  }

  /**
   * {@link #extractSignature(Oid)} from the header {@code field}.
   *
   * @throws GitException {@link ErrorCode#NOT_FOUND} if there is no such commit
   */
  public Optional<CommitSignature> extractSignature(Oid commit, String field) {
    try (Arena arena = Arena.ofConfined()) {
      lookupFreedWith(arena, commit, ObjectType.COMMIT.libgit2Value());
      MemorySegment signature = git2().git_buf$allocate(arena);
      MemorySegment signedData = git2().git_buf$allocate(arena);
      int errorCode =
          git2().git_commit_extract_signature(
              signature,
              signedData,
              requireOpenPointer(),
              Native.allocateNativeOid(arena, commit),
              arena.allocateFrom(field));
      if (errorCode == ErrorCode.NOT_FOUND.libgit2Value()) {
        return Optional.empty();
      }
      try {
        Native.check(errorCode);
        String armored = Native.readCStringOrNull(git2().git_buf$ptr(signature));
        byte[] data =
            git2().git_buf$ptr(signedData).reinterpret(git2().git_buf$size(signedData)).toArray(ValueLayout.JAVA_BYTE);
        return Optional.of(new CommitSignature(armored, data));
      } finally {
        git2().git_buf_dispose(signature);
        git2().git_buf_dispose(signedData);
      }
    }
  }

  private String defaultSignatureField() {
    return objectFormat() == ObjectFormat.SHA256 ? "gpgsig-sha256" : "gpgsig";
  }

  /**
   * {@code git branch [--force] <name> <commit>}.
   *
   * @param name such as {@code feature}, without {@code refs/heads/}
   * @throws GitException {@link ErrorCode#EXISTS} if the branch exists and {@code force} is false,
   *     {@link ErrorCode#INVALID_SPEC} if the name is not valid
   */
  public Reference branch(String name, Oid commit, boolean force) {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = Native.allocateOutPointer(arena);
      Native.check(
          git2().git_branch_create(
              out,
              requireOpenPointer(),
              arena.allocateFrom(name),
              lookupFreedWith(arena, commit, ObjectType.COMMIT.libgit2Value()),
              force ? 1 : 0));
      return new Reference(Native.readPointer(out), this);
    }
  }

  /**
   * {@code git update-ref <name> <target>}: creates or, with {@code force}, moves a direct reference.
   *
   * @param name a full name, such as {@code refs/heads/main}
   * @param logMessage the reflog message, or {@code null} for none
   * @throws GitException {@link ErrorCode#EXISTS} if the reference exists and {@code force} is false,
   *     {@link ErrorCode#INVALID_SPEC} if the name is not valid
   */
  public Reference reference(String name, Oid target, boolean force, String logMessage) {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = Native.allocateOutPointer(arena);
      Native.check(
          git2().git_reference_create(
              out,
              requireOpenPointer(),
              arena.allocateFrom(name),
              Native.allocateNativeOid(arena, target),
              force ? 1 : 0,
              Native.allocateOrNull(arena, logMessage)));
      return new Reference(Native.readPointer(out), this);
    }
  }

  /**
   * {@code git update-ref <name> <target> <current>}: moves {@code name} to {@code target} only if
   * it still points at {@code current}; with no {@code current}, creates it only if it does not
   * exist.
   *
   * @throws GitException {@link ErrorCode#MODIFIED} if the reference moved since {@code current}
   *     was read, {@link ErrorCode#EXISTS} if it was created meanwhile
   */
  void updateReference(String name, Oid target, Optional<Oid> current, String logMessage) {
    if (current.isEmpty()) {
      reference(name, target, false, logMessage).close();
      return;
    }
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = Native.allocateOutPointer(arena);
      Native.check(
          git2().git_reference_create_matching(
              out,
              requireOpenPointer(),
              arena.allocateFrom(name),
              Native.allocateNativeOid(arena, target),
              1,
              Native.allocateNativeOid(arena, current.orElseThrow()),
              Native.allocateOrNull(arena, logMessage)));
      new Reference(Native.readPointer(out), this).close();
    }
  }

  /**
   * {@code git tag [--force] -a <name> -m <message> <target>}: an annotated tag.
   *
   * @param name such as {@code v1.0}, without {@code refs/tags/}
   * @return the id of the tag object
   * @throws GitException {@link ErrorCode#EXISTS} if the tag exists and {@code force} is false
   */
  public Oid tag(String name, Oid target, Signature tagger, String message, boolean force) {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment id = git2().git_oid$allocate(arena);
      Native.check(
          git2().git_tag_create(
              id,
              requireOpenPointer(),
              arena.allocateFrom(name),
              lookupFreedWith(arena, target, git2().GIT_OBJECT_ANY()),
              tagger.toNativeFreedWith(arena),
              arena.allocateFrom(message),
              force ? 1 : 0));
      return Native.toOidOrNull(id);
    }
  }

  /**
   * {@code git tag [--force] <name> <target>}: a lightweight tag, a reference straight to {@code
   * target}.
   *
   * @return {@code target}
   * @throws GitException {@link ErrorCode#EXISTS} if the tag exists and {@code force} is false
   */
  public Oid tagLightweight(String name, Oid target, boolean force) {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment id = git2().git_oid$allocate(arena);
      Native.check(
          git2().git_tag_create_lightweight(
              id,
              requireOpenPointer(),
              arena.allocateFrom(name),
              lookupFreedWith(arena, target, git2().GIT_OBJECT_ANY()),
              force ? 1 : 0));
      return Native.toOidOrNull(id);
    }
  }

  /**
   * {@code git mktag}: writes an annotated tag object without creating {@code refs/tags/<name>}.
   *
   * @return the id of the tag object
   */
  public Oid tagAnnotationCreate(String name, Oid target, Signature tagger, String message) {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment id = git2().git_oid$allocate(arena);
      Native.check(
          git2().git_tag_annotation_create(
              id,
              requireOpenPointer(),
              arena.allocateFrom(name),
              lookupFreedWith(arena, target, git2().GIT_OBJECT_ANY()),
              tagger.toNativeFreedWith(arena),
              arena.allocateFrom(message)));
      return Native.toOidOrNull(id);
    }
  }

  /**
   * The annotated tag object with this id, such as {@link Reference#target()} of an annotated tag's
   * reference.
   *
   * @throws GitException {@link ErrorCode#NOT_FOUND} if there is no tag object with this id
   */
  public Tag findTag(Oid id) {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = Native.allocateOutPointer(arena);
      Native.check(git2().git_tag_lookup(out, requireOpenPointer(), Native.allocateNativeOid(arena, id)));
      return new Tag(Native.readPointer(out), this);
    }
  }

  /**
   * {@code git tag -l [<pattern>]}: the names of lightweight and annotated tags, such as {@code v1.0},
   * in no set order.
   *
   * @param pattern an {@code fnmatch} pattern such as {@code v1.*}, or {@code null} for all
   */
  public List<String> tagNames(String pattern) {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment names = git2().git_strarray$allocate(arena);
      Native.check(
          pattern == null
              ? git2().git_tag_list(names, requireOpenPointer())
              : git2().git_tag_list_match(names, arena.allocateFrom(pattern), requireOpenPointer()));
      return Native.readAndDisposeGitStrarray(names);
    }
  }

  /**
   * {@code git tag -d <name>}.
   *
   * @param name such as {@code v1.0}, without {@code refs/tags/}
   * @throws GitException {@link ErrorCode#NOT_FOUND} if there is no such tag
   */
  public void tagDelete(String name) {
    try (Arena arena = Arena.ofConfined()) {
      Native.check(git2().git_tag_delete(requireOpenPointer(), arena.allocateFrom(name)));
    }
  }

  /**
   * A remote for {@code url} that is not saved in the config, to fetch from or push to a URL once,
   * as {@code git push <url>} does. Its {@link Remote#name()} is {@code null}.
   */
  public Remote remoteAnonymous(String url) {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = Native.allocateOutPointer(arena);
      Native.check(git2().git_remote_create_anonymous(out, requireOpenPointer(), arena.allocateFrom(url)));
      return new Remote(Native.readPointer(out), this);
    }
  }

  /** {@link #addSubmodule(String, String, FetchOptions)} with default options. */
  public Submodule addSubmodule(String url, String path) {
    return addSubmodule(url, path, new FetchOptions());
  }

  /**
   * {@code git submodule add <url> <path>}: records the submodule in {@code .gitmodules} and the
   * config, clones it into {@code path} with its git directory in {@code .git/modules/<path>}, and
   * stages {@code .gitmodules} and the submodule's HEAD, writing the index; commit to record them.
   * Like git, a URL starting with {@code ./} or {@code ../} is relative to the parent's {@code
   * origin}, or to its working tree without one. Credentials go only to the origin of the parent's
   * {@code origin} remote, as in {@link Submodule#update}. Before a retry, and when the clone fails
   * for good, the partial clone is replaced by the empty repository the add started from; the entry
   * in {@code .gitmodules} and the config stays.
   *
   * @param path relative to the working tree, with {@code /} as separator
   * @throws GitException {@link ErrorCode#EXISTS} if {@code path} is in the index or {@code
   *     .gitmodules} already, or is a non-empty directory; {@link ErrorCode#NOT_SUPPORTED} if the URL
   *     is local and {@link FetchOptions#allowFileProtocol} is not set; {@link ErrorCode#AUTH} if
   *     credentials are rejected, or asked for and none are given; see {@link
   *     GitException#isTransientNetworkFailure()} and {@link GitException#isCancelled()}
   */
  public Submodule addSubmodule(String url, String path, FetchOptions options) {
    String credentialUrl;
    try (Config config = config()) {
      credentialUrl = config.get("remote.origin.url").orElse(null);
    }
    Submodule.requireFileProtocolAllowedIfLocal(url, credentialUrl, options, "submodule " + path);
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = Native.allocateOutPointer(arena);
      Native.check(
          git2().git_submodule_add_setup(
              out, requireOpenPointer(), arena.allocateFrom(url), arena.allocateFrom(path), 1));
      MemorySegment submodule = Native.readPointer(out);
      try {
        NetworkOperationRunner.runWithRetriesAndLogging(
            new Operation.SubmoduleAdd(url, path, options.depth()),
            credentialUrl,
            options,
            runner -> {
              NetworkCall.run(
                  options,
                  runner,
                  credentialUrl,
                  (callArena, callbacks) ->
                      git2().git_submodule_clone(
                          MemorySegment.NULL, submodule, Submodule.updateOptions(callArena, callbacks)));
              return null;
            },
            () -> replaceWithEmptySubmoduleRepository(submodule, path));
        Native.check(git2().git_submodule_add_finalize(submodule));
        return new Submodule(this, Native.readCStringOrNull(git2().git_submodule_name(submodule)));
      } finally {
        git2().git_submodule_free(submodule);
      }
    }
  }

  private void replaceWithEmptySubmoduleRepository(MemorySegment submodule, String path) {
    Path gitdir = Submodule.gitDirInModules(this, path);
    Directories.deleteContents(workTree().orElseThrow().resolve(path));
    Directories.removeWhatWasCreated(gitdir, false);
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = Native.allocateOutPointer(arena);
      Native.check(git2().git_submodule_repo_init(out, submodule, 1));
      git2().git_repository_free(Native.readPointer(out));
    }
  }

  MemorySegment lookupFreedWith(Arena arena, Oid id, int libgit2ObjectType) {
    MemorySegment out = Native.allocateOutPointer(arena);
    Native.check(
        git2().git_object_lookup(
            out, requireOpenPointer(), Native.allocateNativeOid(arena, id), libgit2ObjectType));
    return Native.readPointer(out).reinterpret(arena, object -> git2().git_object_free(object));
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
