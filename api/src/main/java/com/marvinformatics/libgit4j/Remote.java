package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;
import static java.lang.foreign.ValueLayout.ADDRESS;
import static java.lang.foreign.ValueLayout.JAVA_INT;
import static java.lang.foreign.ValueLayout.JAVA_LONG;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.IntSupplier;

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

  /**
   * {@code git remote get-url --push <name>} when {@code remote.<name>.pushurl} is set: the URL
   * pushes go to; {@code null} when pushes use {@link #url()}.
   */
  public String pushUrl() {
    return Native.readCStringOrNull(git2().git_remote_pushurl(requireOpenPointer()));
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
   *     not have or refuses a requested id, {@link ErrorCode#AUTH} if credentials are rejected, or
   *     asked for and none are given; see {@link GitException#isTransientNetworkFailure()} for
   *     transient failures and {@link GitException#isCancelled()} for thread interrupts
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
                Native.allocateGitStrarrayOrNull(arena, refspecs),
                callbacks.fetchOptions(git2().git_fetch_options$allocate(arena)),
                MemorySegment.NULL));
  }

  /** {@code git push <name> <refspec>...}; see {@link #push(List, FetchOptions)}. */
  public void push(List<String> refspecs) {
    push(refspecs, new FetchOptions());
  }

  /**
   * {@code git push <name> <refspec>...}, or the configured push refspecs when {@code refspecs} is
   * empty. Each destination is a full reference name: {@code +refs/heads/main:refs/heads/main}
   * force-pushes {@code main}, where git would also take {@code +main:main}. It pushes to {@link
   * #pushUrl()} when set, else to {@link #url()}. Of the options, the credentials, which go only to
   * the origin of that URL, the retryer and the logger apply; the depth and tags do not. Until a
   * libgit2 release sends git's {@code object-format} capability on push (proposed upstream in <a
   * href="https://github.com/libgit2/libgit2/pull/7568">libgit2#7568</a>), a SHA-256 repository
   * pushes only to a local path or {@code file://} URL, since a git server refuses the push.
   *
   * @throws GitException {@link ErrorCode#NOT_FAST_FORWARD} if a destination is not an ancestor of
   *     its source and the refspec has no {@code +}; {@link ErrorCode#GENERIC} if the remote rejected
   *     a reference, naming it and the remote's reason; {@link ErrorCode#NOT_SUPPORTED} for a SHA-256
   *     repository and a URL that is not local; {@link ErrorClass#INVALID} "push-options not
   *     supported by remote" if push options are given and the server does not advertise them;
   *     {@link ErrorCode#AUTH} if credentials are rejected, or asked for and none are given; see
   *     {@link GitException#isTransientNetworkFailure()} and {@link GitException#isCancelled()}
   */
  public void push(List<String> refspecs, FetchOptions options) {
    String url = url();
    String pushUrl = pushUrl();
    String destination = pushUrl != null ? pushUrl : url;
    if (owner().objectFormat() == ObjectFormat.SHA256 && !Urls.isLocal(destination)) {
      throw new GitException(
          ErrorCode.NOT_SUPPORTED,
          ErrorClass.NET,
          "libgit2 cannot push a SHA-256 repository to " + Urls.redact(destination)
              + " yet (libgit2#7568); push to a local path or file:// URL",
          false);
    }
    boolean localTransportWouldUseTheUrl = pushUrl != null && Urls.isLocal(pushUrl) && !pushUrl.equals(url);
    if (localTransportWouldUseTheUrl) {
      try (Remote pushingToThePushUrl = duplicateWithUrl(pushUrl)) {
        pushingToThePushUrl.pushTo(destination, refspecs, options);
      }
    } else {
      pushTo(destination, refspecs, options);
    }
  }

  private Remote duplicateWithUrl(String instanceUrl) {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = Native.allocateOutPointer(arena);
      Native.check(git2().git_remote_dup(out, requireOpenPointer()));
      Remote duplicate = new Remote(Native.readPointer(out), owner());
      try {
        Native.check(git2().git_remote_set_instance_url(duplicate.requireOpenPointer(), arena.allocateFrom(instanceUrl)));
      } catch (GitException e) {
        duplicate.close();
        throw e;
      }
      return duplicate;
    }
  }

  /** {@code git ls-remote --symref <name>}; see {@link #list(FetchOptions)}. */
  public List<RemoteHead> list() {
    return list(new FetchOptions());
  }

  /**
   * {@code git ls-remote --symref <name>}: the references the remote advertises at {@link #url()},
   * in its order, {@code HEAD} first, without fetching anything. Of the options, the credentials,
   * which go only to the origin of that URL, the retryer and the logger apply.
   *
   * @param options how to connect
   * @throws GitException {@link ErrorCode#AUTH} if credentials are rejected, or asked for and none
   *     are given; see {@link GitException#isTransientNetworkFailure()} and {@link
   *     GitException#isCancelled()}
   */
  public List<RemoteHead> list(FetchOptions options) {
    String url = url();
    return NetworkOperationRunner.runWithRetriesAndLogging(
        new Operation.LsRemote(url), options, runner -> listOnce(options, runner, url), () -> {});
  }

  private List<RemoteHead> listOnce(FetchOptions options, NetworkOperationRunner runner, String url) {
    List<RemoteHead> heads = new ArrayList<>();
    NetworkCall.run(
        options,
        runner,
        url,
        (arena, callbacks) -> {
          MemorySegment fetchOptions = callbacks.fetchOptions(git2().git_fetch_options$allocate(arena));
          return whileConnectedForFetch(
              arena,
              fetchOptions,
              () -> {
                MemorySegment out = Native.allocateOutPointer(arena);
                MemorySegment count = arena.allocate(JAVA_LONG);
                int listed = git2().git_remote_ls(out, count, requireOpenPointer());
                if (listed < 0) {
                  return listed;
                }
                long headCount = count.get(JAVA_LONG, 0);
                MemorySegment array = Native.readPointer(out).reinterpret(ADDRESS.byteSize() * headCount);
                for (long index = 0; index < headCount; index++) {
                  heads.add(RemoteHead.fromNative(array.getAtIndex(ADDRESS, index)));
                }
                return 0;
              });
        });
    return List.copyOf(heads);
  }

  /** The configured {@code remote.<name>.fetch} refspecs; empty when none are set. */
  public List<String> fetchRefspecs() {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment refspecs = git2().git_strarray$allocate(arena);
      Native.check(git2().git_remote_get_fetch_refspecs(refspecs, requireOpenPointer()));
      return Native.readAndDisposeGitStrarray(refspecs);
    }
  }

  /** {@code remote.<name>.tagOpt}: the tags a fetch downloads; {@link Tags#AUTO} when not set. */
  public Tags autotag() {
    return Tags.fromLibgit2Value(git2().git_remote_autotag(requireOpenPointer()));
  }

  /** Whether {@code name} can name a remote, as {@code git remote add} checks it. */
  public static boolean nameIsValid(String name) {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment valid = arena.allocate(JAVA_INT);
      Native.check(git2().git_remote_name_is_valid(valid, arena.allocateFrom(name)));
      return valid.get(JAVA_INT, 0) != 0;
    }
  }

  /** The configured {@code remote.<name>.push} refspecs; empty when none are set. */
  public List<String> pushRefspecs() {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment refspecs = git2().git_strarray$allocate(arena);
      Native.check(git2().git_remote_get_push_refspecs(refspecs, requireOpenPointer()));
      return Native.readAndDisposeGitStrarray(refspecs);
    }
  }

  private void pushTo(String destination, List<String> refspecs, FetchOptions options) {
    Optional<String> remoteName = Optional.ofNullable(name());
    PushNegotiation negotiation =
        updates -> {
          if (options.pushNegotiation() != null) {
            options.pushNegotiation().beforePush(updates);
          }
          Extensions.beforePush(new PushContext(owner(), remoteName, destination, updates));
        };
    NetworkOperationRunner.runWithRetriesAndLogging(
        new Operation.Push(destination, refspecs),
        options,
        runner -> {
          NetworkCall.run(
              options,
              runner,
              destination,
              (arena, callbacks) ->
                  git2().git_remote_push(
                      requireOpenPointer(),
                      Native.allocateGitStrarrayOrNull(arena, refspecs),
                      callbacks.pushOptions(git2().git_push_options$allocate(arena), negotiation)));
          return null;
        },
        () -> {});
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
          return whileConnectedForFetch(
              arena,
              fetchOptions,
              () -> {
                singleBranch[0] = singleBranchRefspecOrNull(arena);
                List<String> refspecs = singleBranch[0] == null ? List.of() : List.of(singleBranch[0]);
                return git2().git_remote_fetch(
                    requireOpenPointer(),
                    Native.allocateGitStrarrayOrNull(arena, refspecs),
                    fetchOptions,
                    MemorySegment.NULL);
              });
        });
    return Optional.ofNullable(singleBranch[0]);
  }

  private int whileConnectedForFetch(Arena arena, MemorySegment fetchOptions, IntSupplier body) {
    int connected =
        git2().git_remote_connect_ext(
            requireOpenPointer(), git2().GIT_DIRECTION_FETCH(), connectOptions(arena, fetchOptions));
    if (connected < 0) {
      return connected;
    }
    try {
      return body.getAsInt();
    } finally {
      git2().git_remote_disconnect(requireOpenPointer());
    }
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

  @Override
  String describeOpen() {
    String name = name();
    String url = Urls.redact(url() != null ? url() : pushUrl());
    return name == null ? url : name + " " + url;
  }
}
