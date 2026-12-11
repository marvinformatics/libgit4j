package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;
import static java.lang.foreign.ValueLayout.ADDRESS;
import static java.lang.foreign.ValueLayout.JAVA_INT;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.util.List;
import java.util.Optional;

/** A remote such as {@code origin}, owned by its repository ({@code git_remote}, git2-rs {@code Remote}). */
public final class Remote extends NativeHandle {

  private static final String BRANCH_PREFIX = "refs/heads/";

  Remote(MemorySegment pointer, Repository owner) {
    super(pointer, owner, ptr -> git2().git_remote_free(ptr));
  }

  /** The name, such as {@code origin}; {@code null} for a remote that is not configured. */
  public String name() {
    return Native.readCStringOrNull(git2().git_remote_name(requireOpenPointer()));
  }

  /** {@code git remote get-url <name>}, credentials included if the URL has any. */
  public String url() {
    return Native.readCStringOrNull(git2().git_remote_url(requireOpenPointer()));
  }

  /** {@code git fetch <name>}; see {@link #fetch(List, FetchOptions)}. */
  public void fetch() {
    fetch(List.of(), new FetchOptions());
  }

  /** {@code git fetch <name> <refspec>...}; see {@link #fetch(List, FetchOptions)}. */
  public void fetch(List<String> refspecs) {
    fetch(refspecs, new FetchOptions());
  }

  /** {@code git fetch <name>}; see {@link #fetch(List, FetchOptions)}. */
  public void fetch(FetchOptions options) {
    fetch(List.of(), options);
  }

  /**
   * {@code git fetch <name> <refspec>...}, or the configured refspecs when {@code refspecs} is empty.
   * A refspec's source may be a full commit id, such as {@code fetch(List.of(id +
   * ":refs/remotes/origin/pinned"), new FetchOptions().depth(1))}. Over HTTP any commit reachable
   * from a ref is allowed; others need {@code uploadpack.allowAnySHA1InWant} on the server.
   * Abbreviated ids cannot be fetched. Failed attempts run again as {@link FetchOptions#retryer}
   * decides, and credentials go only to the origin of this remote's URL.
   *
   * @throws GitException {@link ErrorCode#NOT_FOUND} or {@link ErrorCode#GENERIC} if the server does
   *     not have or refuses a requested id, {@link ErrorCode#AUTH} if credentials are rejected; see
   *     {@link GitException#isTransientNetworkFailure()} for transient failures and {@link
   *     GitException#isCancelled()} for thread interrupts
   */
  public void fetch(List<String> refspecs, FetchOptions options) {
    NetworkOperationRunner.runWithRetriesAndLogging(
        new Operation.Fetch(url(), refspecs, options.depth()),
        options,
        runner -> {
          fetchOnce(refspecs, options, runner);
          return null;
        },
        () -> {});
  }

  void fetchOnce(List<String> refspecs, FetchOptions options, NetworkOperationRunner runner) {
    fetchOnce(refspecs, options, runner, url());
  }

  void fetchOnce(
      List<String> refspecs, FetchOptions options, NetworkOperationRunner runner, String credentialUrl) {
    NetworkCall.run(
        options,
        runner,
        credentialUrl,
        (arena, callbacks) ->
            git2().git_remote_fetch(
                requireOpenPointer(),
                allocateGitStrarrayOrNull(arena, refspecs),
                callbacks.fetchOptions(git2().git_fetch_options$allocate(arena)),
                MemorySegment.NULL));
  }

  /**
   * Fetches, over one connection, only the remote's default branch, or the configured branches when
   * the remote's HEAD names no branch.
   *
   * @return the default branch's refspec if that is what it fetched, empty if it fetched the
   *     configured branches
   */
  Optional<String> fetchDefaultBranchElseConfiguredReturningRefspec(
      FetchOptions options, NetworkOperationRunner runner, String credentialUrl) {
    String[] singleBranch = new String[1];
    NetworkCall.run(
        options,
        runner,
        credentialUrl,
        (arena, callbacks) -> {
          MemorySegment fetchOptions = callbacks.fetchOptions(git2().git_fetch_options$allocate(arena));
          int connected =
              git2().git_remote_connect_ext(
                  requireOpenPointer(), git2().GIT_DIRECTION_FETCH(), connectOptions(arena, fetchOptions));
          if (connected < 0) {
            return connected;
          }
          try {
            singleBranch[0] = singleBranchRefspecOrNull(arena);
            List<String> refspecs = singleBranch[0] == null ? List.of() : List.of(singleBranch[0]);
            return git2().git_remote_fetch(
                requireOpenPointer(), allocateGitStrarrayOrNull(arena, refspecs), fetchOptions, MemorySegment.NULL);
          } finally {
            git2().git_remote_disconnect(requireOpenPointer());
          }
        });
    return Optional.ofNullable(singleBranch[0]);
  }

  private static MemorySegment connectOptions(Arena arena, MemorySegment fetchOptions) {
    MemorySegment connectOptions = git2().git_remote_connect_options$allocate(arena);
    Native.check(git2().git_remote_connect_options_init(connectOptions, git2().GIT_REMOTE_CONNECT_OPTIONS_VERSION()));
    git2().git_remote_connect_options$callbacks(connectOptions, git2().git_fetch_options$callbacks(fetchOptions));
    git2().git_remote_connect_options$proxy_opts(connectOptions, git2().git_fetch_options$proxy_opts(fetchOptions));
    git2().git_remote_connect_options$custom_headers(connectOptions, git2().git_fetch_options$custom_headers(fetchOptions));
    git2().git_remote_connect_options$follow_redirects(
        connectOptions, git2().git_fetch_options$follow_redirects(fetchOptions));
    return connectOptions;
  }

  private String singleBranchRefspecOrNull(Arena arena) {
    MemorySegment buffer = git2().git_buf$allocate(arena);
    try {
      if (git2().git_remote_default_branch(buffer, requireOpenPointer()) != 0) {
        return null;
      }
      String defaultBranch = Native.readCStringOrNull(git2().git_buf$ptr(buffer));
      if (!isBranchName(arena, defaultBranch)) {
        return null;
      }
      return "+" + defaultBranch + ":refs/remotes/" + name() + "/" + defaultBranch.substring(BRANCH_PREFIX.length());
    } finally {
      git2().git_buf_dispose(buffer);
    }
  }

  private static boolean isBranchName(Arena arena, String name) {
    if (name == null || !name.startsWith(BRANCH_PREFIX) || name.length() == BRANCH_PREFIX.length()) {
      return false;
    }
    MemorySegment valid = arena.allocate(JAVA_INT);
    return git2().git_reference_name_is_valid(valid, arena.allocateFrom(name)) == 0 && valid.get(JAVA_INT, 0) == 1;
  }

  private static MemorySegment allocateGitStrarrayOrNull(Arena arena, List<String> elements) {
    if (elements.isEmpty()) {
      return MemorySegment.NULL;
    }
    MemorySegment gitStrarray = git2().git_strarray$allocate(arena);
    MemorySegment stringPointers = arena.allocate(ADDRESS, elements.size());
    for (int i = 0; i < elements.size(); i++) {
      stringPointers.setAtIndex(ADDRESS, i, arena.allocateFrom(elements.get(i)));
    }
    git2().git_strarray$strings(gitStrarray, stringPointers);
    git2().git_strarray$count(gitStrarray, elements.size());
    return gitStrarray;
  }

  @Override
  String describeOpen() {
    return name() + " " + Urls.redact(url());
  }
}
