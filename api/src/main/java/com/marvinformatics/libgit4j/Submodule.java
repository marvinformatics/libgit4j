package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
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

  /**
   * {@code git config submodule.<name>.url <url>}: the URL the next {@link #update} clones from,
   * written to the repository's own config after {@link #init}, which leaves a URL already set alone,
   * so a later {@code init} or {@link Git#submoduleUpdate()} keeps it. {@code .gitmodules} is
   * untouched, unlike git2-rs {@code Repository::submodule_set_url} ({@code git_submodule_set_url}),
   * which writes there. A submodule already cloned keeps fetching from its own {@code origin}, as
   * with git.
   *
   * @throws GitException {@link ErrorCode#NOT_FOUND} if neither HEAD, the index nor {@code
   *     .gitmodules} has the submodule, even when the config still names it
   */
  public void setUrl(String url) {
    Objects.requireNonNull(url, "url");
    try (Index index = repository.index()) {
      index.read(false);
    }
    if (!withLookedUpSubmodule(Submodule::isDeclared)) {
      throw new GitException(ErrorCode.NOT_FOUND, ErrorClass.SUBMODULE, "No submodule named '" + name + "'", false);
    }
    init(false);
    try (Config config = repository.config()) {
      config.set("submodule." + name + ".url", url);
    }
  }

  /** {@code git submodule init}, replacing a configured URL only if {@code overwrite}. */
  public void init(boolean overwrite) {
    withLookedUpSubmodule(sm -> Native.check(git2().git_submodule_init(sm, overwrite ? 1 : 0)));
  }

  /**
   * {@code git submodule sync}: copies the URL in {@code .gitmodules}, a relative one resolved against
   * the parent's remote, to {@code submodule.<name>.url} if the submodule is initialized, and to the
   * {@code origin} remote, or the remote of its branch, of a cloned submodule. On Windows a local
   * path is written with forward slashes where git writes backslashes; git accepts both.
   *
   * @throws GitException {@link ErrorClass#SUBMODULE} if {@code .gitmodules} has no URL for it
   */
  public void sync() {
    withLookedUpSubmodule(sm -> Native.check(git2().git_submodule_sync(sm)));
  }

  /**
   * {@code git submodule deinit}: empties the submodule's working tree, ignored files included, and
   * removes every {@code submodule.<name>.*} key from {@code .git/config}, leaving the empty section
   * header that libgit2 never drops and git ignores. Its git directory stays in {@code .git/modules}
   * for the next {@link #update}. Running it again does nothing.
   *
   * @param force {@code git submodule deinit --force}: discard local changes, untracked files and
   *     commits not recorded in the parent
   * @throws GitException {@link ErrorCode#MODIFIED} without {@code force} if the submodule has staged
   *     or unstaged changes, untracked files, or another commit checked out than the parent records,
   *     or if its directory holds files but no {@code .git}; {@link ErrorCode#NOT_SUPPORTED} if its
   *     working tree holds a {@code .git} directory rather than a {@code .git} file, which git would
   *     first move into {@code .git/modules}, or if one of its keys has several entries and one
   *     without a value, which libgit2 cannot remove; {@link ErrorCode#INVALID} if its working tree
   *     resolves outside the parent's or to it
   */
  public void deinit(boolean force) {
    String path = path();
    Path workTree = repository.workTree().orElseThrow().resolve(path);
    Path dotGit = workTree.resolve(".git");
    if (Files.isDirectory(dotGit, LinkOption.NOFOLLOW_LINKS)) {
      throw new GitException(
          ErrorCode.NOT_SUPPORTED,
          ErrorClass.SUBMODULE,
          "Submodule work tree '" + path + "' contains a .git directory; libgit4j does not move it into"
              + " .git/modules as git submodule deinit does",
          false);
    }
    requireInsideParentWorkTree(workTree);
    boolean checkedOut = Files.isRegularFile(dotGit, LinkOption.NOFOLLOW_LINKS);
    if (!force && (checkedOut ? hasLocalChanges() : !Directories.isAbsentOrEmpty(workTree))) {
      throw new GitException(
          ErrorCode.MODIFIED,
          ErrorClass.SUBMODULE,
          "Submodule work tree '" + path + "' contains local modifications; deinit(true) discards them",
          false);
    }
    try (Config config = Config.open(repository.gitDir().resolve("config"))) {
      Map<String, Integer> keys = config.entryCountsOfSubsection("submodule", name);
      requireRemovable(config, keys);
      Path gitdir = null;
      if (checkedOut) {
        try (Repository checkout = withLookedUpSubmodule(Submodule::open)) {
          gitdir = checkout.gitDir();
        }
      }
      Directories.deleteContents(workTree);
      forgetWorkTree(gitdir);
      remove(config, keys);
    }
  }

  private void requireInsideParentWorkTree(Path workTree) {
    if (!Files.exists(workTree, LinkOption.NOFOLLOW_LINKS)) {
      return;
    }
    try {
      Path parent = repository.workTree().orElseThrow().toRealPath();
      Path real = workTree.toRealPath();
      if (!real.startsWith(parent) || real.equals(parent)) {
        throw new GitException(
            ErrorCode.INVALID,
            ErrorClass.SUBMODULE,
            "Submodule work tree '" + path() + "' resolves to " + real + ", outside the parent's work tree",
            false);
      }
    } catch (IOException e) {
      throw new UncheckedIOException("Cannot resolve " + workTree, e);
    }
  }

  private static void forgetWorkTree(Path gitdir) {
    if (gitdir != null && Files.isRegularFile(gitdir.resolve("config"))) {
      try (Config config = Config.open(gitdir.resolve("config"))) {
        if (config.get("core.worktree").isPresent()) {
          config.remove("core.worktree");
        }
      }
    }
  }

  private Map<String, Integer> configKeys() {
    try (Config config = Config.open(repository.gitDir().resolve("config"))) {
      return config.entryCountsOfSubsection("submodule", name);
    }
  }

  private static void requireRemovable(Config config, Map<String, Integer> keys) {
    for (Map.Entry<String, Integer> key : keys.entrySet()) {
      if (key.getValue() > 1 && config.hasEntryWithoutValue(key.getKey())) {
        throw new GitException(
            ErrorCode.NOT_SUPPORTED,
            ErrorClass.CONFIG,
            "'" + key.getKey() + "' has several entries, one without a value, which libgit2 cannot remove",
            false);
      }
    }
  }

  private static void remove(Config config, Map<String, Integer> keys) {
    for (Map.Entry<String, Integer> key : keys.entrySet()) {
      if (key.getValue() == 1) {
        config.remove(key.getKey());
      } else {
        config.removeMultivar(key.getKey(), ".*");
      }
    }
  }

  private boolean hasLocalChanges() {
    int localChanges =
        git2().GIT_SUBMODULE_STATUS_WD_MODIFIED()
            | git2().GIT_SUBMODULE_STATUS_WD_INDEX_MODIFIED()
            | git2().GIT_SUBMODULE_STATUS_WD_WD_MODIFIED()
            | git2().GIT_SUBMODULE_STATUS_WD_UNTRACKED();
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment status = arena.allocate(ValueLayout.JAVA_INT);
      Native.check(
          git2().git_submodule_status(
              status, repository.requireOpenPointer(), arena.allocateFrom(name), git2().GIT_SUBMODULE_IGNORE_NONE()));
      return (status.get(ValueLayout.JAVA_INT, 0) & localChanges) != 0;
    }
  }

  /** {@link #update(FetchOptions)} with default options. */
  public void update() {
    update(new FetchOptions());
  }

  /**
   * {@code git submodule update --init}, without recursing. Credentials go only to the origin of the
   * parent's {@code origin} remote, and nowhere without one. With a {@link FetchOptions#depth}, like
   * {@code git submodule update --depth}, a fresh clone fetches at that depth only the remote's
   * default branch, as {@code git clone --single-branch} does, and narrows {@code
   * remote.origin.fetch} to it. A remote whose HEAD names no branch fetches the configured branches.
   * An already-cloned submodule fetches its configured branches. Then it fetches the recorded commit
   * by id only if it is still missing. Before a retry, and when the update fails for good, whatever it created in the
   * submodule's path and in {@code .git/modules/<path>} is removed. A submodule {@link #deinit} emptied
   * checks out again from the git directory it left in {@code .git/modules/<path>}, as git does.
   *
   * @throws IllegalStateException if the submodule's path would put its git directory outside the
   *     parent's {@code modules} directory
   * @throws GitException {@link ErrorCode#NOT_FOUND} if the submodule has no URL; {@link
   *     ErrorCode#EXISTS}, like {@code git submodule update}, if the submodule is not cloned yet and
   *     its path is neither absent nor an empty directory; {@link ErrorCode#NOT_SUPPORTED} if the
   *     submodule URL is a local path or a {@code file://} URL and {@link
   *     FetchOptions#allowFileProtocol} is not set; {@link ErrorCode#AUTH} if credentials are
   *     rejected or refused, or asked for and none are given; see {@link
   *     GitException#isTransientNetworkFailure()} and {@link GitException#isCancelled()}
   */
  public void update(FetchOptions options) {
    String path = path();
    Path workTree = repository.workTree().orElseThrow().resolve(path);
    Path gitdir = gitDirInModules(repository, path);
    boolean checkedOut = workTreeId().isPresent();
    if (!checkedOut) {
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
      throw noUrlFound();
    }
    requireFileProtocolAllowedIfLocal(submoduleUrl, credentialUrl, options, toString());
    boolean deinitialized = !checkedOut && Files.isDirectory(gitdir, LinkOption.NOFOLLOW_LINKS);
    boolean alreadyCloned = checkedOut || deinitialized;
    Runnable removeWhatThisUpdateCreated =
        () -> {
          if (!alreadyCloned) {
            Directories.removeWhatWasCreated(workTree, workTreeExisted);
            if (!gitdirExisted) {
              Directories.removeWhatWasCreated(gitdir, false);
            }
          }
        };
    Runnable update =
        () ->
            NetworkOperationRunner.runWithRetriesAndLogging(
                new Operation.SubmoduleUpdate(name, submoduleUrl, headId().orElse(null), options.depth()),
                credentialUrl,
                options,
                runner ->
                    withLookedUpSubmodule(sm -> updateOnce(sm, workTree, gitdir, options, runner, credentialUrl)),
                removeWhatThisUpdateCreated);
    if (!deinitialized) {
      update.run();
      return;
    }
    Set<String> keysBefore = configKeys().keySet();
    try {
      init(false);
      reattachDeinitializedCheckout(workTree, gitdir);
      update.run();
    } catch (RuntimeException failure) {
      Failures.cleanUpAfter(
          failure,
          () -> {
            Directories.removeWhatWasCreated(workTree, workTreeExisted);
            forgetWorkTree(gitdir);
            try (Config config = Config.open(repository.gitDir().resolve("config"))) {
              Map<String, Integer> added = config.entryCountsOfSubsection("submodule", name);
              added.keySet().removeAll(keysBefore);
              remove(config, added);
            }
          });
      throw failure;
    }
  }

  private static void reattachDeinitializedCheckout(Path workTree, Path gitdir) {
    try {
      Files.createDirectories(workTree);
      Files.writeString(workTree.resolve(".git"), "gitdir: " + forwardSlashes(workTree.relativize(gitdir)) + "\n");
    } catch (IOException e) {
      throw new UncheckedIOException("Cannot write " + workTree.resolve(".git"), e);
    }
    try (Config config = Config.open(gitdir.resolve("config"))) {
      config.set("core.worktree", forwardSlashes(gitdir.relativize(workTree)));
    }
    try (Repository checkout = Repository.open(workTree)) {
      checkout.checkoutHead(new CheckoutOptions().force(true));
    }
  }

  private static String forwardSlashes(Path relative) {
    return relative.toString().replace('\\', '/');
  }

  static Path gitDirInModules(Repository repository, String path) {
    Path modules = repository.gitDir().resolve("modules").normalize();
    Path gitdir = modules.resolve(path).normalize();
    if (!gitdir.startsWith(modules) || gitdir.equals(modules)) {
      throw new IllegalStateException("Submodule path escapes " + modules + ": " + path);
    }
    return gitdir;
  }

  static void requireFileProtocolAllowedIfLocal(
      String submoduleUrl, String parentOriginUrl, FetchOptions options, String submodule) {
    boolean relative = submoduleUrl.startsWith("./") || submoduleUrl.startsWith("../");
    boolean local = relative ? parentOriginUrl == null || Urls.isLocal(parentOriginUrl) : Urls.isLocal(submoduleUrl);
    if (local && !options.allowFileProtocol()) {
      throw new GitException(
          ErrorCode.NOT_SUPPORTED,
          ErrorClass.SUBMODULE,
          "transport 'file' not allowed for " + submodule + " at " + Urls.redact(submoduleUrl)
              + "; allow it with FetchOptions.allowFileProtocol(true), like git -c protocol.file.allow=always",
          false);
    }
  }

  private Void updateOnce(
      MemorySegment submodule,
      Path workTree,
      Path gitdir,
      FetchOptions options,
      NetworkOperationRunner runner,
      String credentialUrl) {
    Oid recorded = Native.toOidOrNull(git2().git_submodule_head_id(submodule));
    boolean fetchRecordedCommitFirst = options.depth() > 0 && recorded != null;
    boolean cloning = git2().git_submodule_wd_id(submodule).equals(MemorySegment.NULL);
    if (cloning) {
      initialize(submodule, workTree, gitdir).close();
    }
    if (fetchRecordedCommitFirst) {
      try (Repository submoduleRepository = open(submodule)) {
        if (!contains(submoduleRepository, recorded)) {
          try (Remote origin = submoduleRepository.findRemote("origin")) {
            if (cloning) {
              origin
                  .fetchDefaultBranchElseConfiguredReturningRefspec(options, runner, credentialUrl)
                  .ifPresent(singleBranch -> setFetchRefspec(submoduleRepository, singleBranch));
            } else {
              origin.fetchOnce(List.of(), options, runner, credentialUrl);
            }
            if (!contains(submoduleRepository, recorded)) {
              origin.fetchOnce(List.of(recorded.toString()), options, runner, credentialUrl);
            }
          }
        }
      }
    } else if (cloning) {
      NetworkCall.run(
          options,
          runner,
          credentialUrl,
          (arena, callbacks) -> {
            MemorySegment cloneOptions = updateOptions(arena, callbacks);
            git2()
                .git_checkout_options$checkout_strategy(
                    git2().git_submodule_update_options$checkout_opts(cloneOptions), git2().GIT_CHECKOUT_NONE());
            return git2().git_submodule_clone(MemorySegment.NULL, submodule, cloneOptions);
          });
    }
    NetworkCall.run(
        options,
        runner,
        credentialUrl,
        (arena, callbacks) -> {
          MemorySegment updateOptions = updateOptions(arena, callbacks);
          git2().git_submodule_update_options$allow_fetch(updateOptions, fetchRecordedCommitFirst ? 0 : 1);
          return git2().git_submodule_update(submodule, 1, updateOptions);
        });
    return null;
  }

  private static Repository open(MemorySegment submodule) {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = Native.allocateOutPointer(arena);
      Native.check(git2().git_submodule_open(out, submodule));
      return new Repository(Native.readPointer(out));
    }
  }

  private Repository initialize(MemorySegment submodule, Path workTree, Path gitdir) {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = Native.allocateOutPointer(arena);
      Native.check(git2().git_submodule_init(submodule, 0));
      String originUrl;
      try (Config config = repository.config()) {
        originUrl = config.get("submodule." + name + ".url").orElseThrow(this::noUrlFound);
      }
      MemorySegment initOptions = new InitOptions().objectFormat(repository.objectFormat()).toNative(arena);
      git2()
          .git_repository_init_options$flags(
              initOptions,
              git2().GIT_REPOSITORY_INIT_MKPATH()
                  | git2().GIT_REPOSITORY_INIT_NO_REINIT()
                  | git2().GIT_REPOSITORY_INIT_RELATIVE_GITLINK());
      git2().git_repository_init_options$workdir_path(initOptions, arena.allocateFrom(workTree.toString()));
      git2().git_repository_init_options$origin_url(initOptions, arena.allocateFrom(originUrl));
      Native.check(git2().git_repository_init_ext(out, arena.allocateFrom(gitdir.toString()), initOptions));
      return new Repository(Native.readPointer(out));
    }
  }

  static MemorySegment updateOptions(Arena arena, RemoteCallbacks callbacks) {
    MemorySegment updateOptions = git2().git_submodule_update_options$allocate(arena);
    Native.check(
        git2()
            .git_submodule_update_options_init(updateOptions, git2().GIT_SUBMODULE_UPDATE_OPTIONS_VERSION()));
    callbacks.fetchOptions(git2().git_submodule_update_options$fetch_opts(updateOptions));
    callbacks.installCheckoutProgress(git2().git_submodule_update_options$checkout_opts(updateOptions));
    return updateOptions;
  }

  private static void setFetchRefspec(Repository submoduleRepository, String refspec) {
    try (Config config = submoduleRepository.config()) {
      config.set("remote.origin.fetch", refspec);
    }
  }

  private GitException noUrlFound() {
    return new GitException(
        ErrorCode.NOT_FOUND, ErrorClass.SUBMODULE, "no URL found for " + this + " at path '" + path() + "'", false);
  }

  private static boolean contains(Repository repository, Oid object) {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = Native.allocateOutPointer(arena);
      Native.check(git2().git_repository_odb(out, repository.requireOpenPointer()));
      MemorySegment odb = Native.readPointer(out);
      try {
        return git2().git_odb_exists(odb, Native.allocateNativeOid(arena, object)) == 1;
      } finally {
        git2().git_odb_free(odb);
      }
    }
  }

  @Override
  public String toString() {
    return "submodule " + name;
  }

  private static boolean isDeclared(MemorySegment submodule) {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment location = arena.allocate(ValueLayout.JAVA_INT);
      Native.check(git2().git_submodule_location(location, submodule));
      int declared = git2().GIT_SUBMODULE_STATUS_IN_HEAD() | git2().GIT_SUBMODULE_STATUS_IN_INDEX()
          | git2().GIT_SUBMODULE_STATUS_IN_CONFIG();
      return (location.get(ValueLayout.JAVA_INT, 0) & declared) != 0;
    }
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
