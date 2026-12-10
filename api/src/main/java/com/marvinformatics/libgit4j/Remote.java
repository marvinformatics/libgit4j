package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Libgit2Calls.git2;
import static java.lang.foreign.ValueLayout.ADDRESS;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.util.List;

/**
 * A configured remote such as {@code origin}, as returned by {@link Repository#findRemote} and {@link
 * Repository#addRemote}.
 *
 * <p>Owned by its repository: {@link Repository#close()} frees it if {@link #close()} was not called
 * first. Corresponds to libgit2's {@code git_remote} and git2-rs {@code Remote}.
 */
public final class Remote extends NativeHandle {

  Remote(MemorySegment pointer, Repository owner) {
    super(pointer, owner, ptr -> git2().git_remote_free(ptr));
  }

  /**
   * Returns the remote's name.
   *
   * @return the name, such as {@code origin}; {@code null} for a remote that is not configured
   */
  public String name() {
    return Libgit2Calls.readCStringOrNull(git2().git_remote_name(requireOpenPointer()));
  }

  /**
   * Returns the fetch URL, like {@code git remote get-url <name>}.
   *
   * @return the URL as configured, credentials included if the URL has any
   */
  public String url() {
    return Libgit2Calls.readCStringOrNull(git2().git_remote_url(requireOpenPointer()));
  }

  /**
   * Fetches with the remote's configured refspecs and default options, like {@code git fetch <name>}.
   *
   * @throws GitException see {@link #fetch(List, FetchOptions)}
   */
  public void fetch() {
    fetch(List.of(), new FetchOptions());
  }

  /**
   * Fetches the given refspecs with default options, like {@code git fetch <name> <refspec>...}.
   *
   * @param refspecs refspecs to fetch; empty uses the remote's configured refspecs
   * @throws GitException see {@link #fetch(List, FetchOptions)}
   */
  public void fetch(List<String> refspecs) {
    fetch(refspecs, new FetchOptions());
  }

  /**
   * Fetches with the remote's configured refspecs, like {@code git fetch <name>}.
   *
   * @param options the fetch options
   * @throws GitException see {@link #fetch(List, FetchOptions)}
   */
  public void fetch(FetchOptions options) {
    fetch(List.of(), options);
  }

  /**
   * Fetches the given refspecs, like {@code git fetch <name> <refspec>...}. The source of a refspec
   * may be a full commit id. Then that commit is fetched even if no ref points to it, as long as the
   * server allows it. Over HTTP, any commit reachable from a ref is allowed; other commits need
   * {@code uploadpack.allowAnySHA1InWant} on the server. Abbreviated ids cannot be fetched.
   *
   * <p>For example {@code fetch(List.of(id + ":refs/remotes/origin/pinned"), new
   * FetchOptions().depth(1))} is the same as {@code git fetch --depth 1 origin
   * <id>:refs/remotes/origin/pinned}.
   *
   * <p>If an attempt fails, it runs again as the {@link FetchOptions#retryer} decides. Fetching is
   * idempotent, so nothing is cleaned between attempts. Credentials go only to the origin of this
   * remote's URL.
   *
   * @param refspecs refspecs to fetch; empty uses the remote's configured refspecs
   * @param options the fetch options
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
    String url = url();
    NetworkCall.run(
        options,
        runner,
        url,
        (arena, callbacks) ->
            git2().git_remote_fetch(
                requireOpenPointer(),
                allocateGitStrarrayOrNull(arena, refspecs),
                callbacks.fetchOptions(git2().git_fetch_options$allocate(arena)),
                MemorySegment.NULL));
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

  /**
   * Returns the name and URL, for logs.
   *
   * @return {@code <name> <url>}
   */
  @Override
  public String toString() {
    return name() + " " + url();
  }
}
