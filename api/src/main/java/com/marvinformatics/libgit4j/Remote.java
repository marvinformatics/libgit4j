package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;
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

  /** Returns the remote's name, such as {@code origin}. */
  public String name() {
    return Native.string(git2().git_remote_name(pointer()));
  }

  /** Returns the fetch URL, like {@code git remote get-url <name>}. */
  public String url() {
    return Native.string(git2().git_remote_url(pointer()));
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
   * @throws GitException see {@link #fetch(List, FetchOptions)}
   */
  public void fetch(List<String> refspecs) {
    fetch(refspecs, new FetchOptions());
  }

  /**
   * Fetches with the remote's configured refspecs, like {@code git fetch <name>}.
   *
   * @throws GitException see {@link #fetch(List, FetchOptions)}
   */
  public void fetch(FetchOptions options) {
    fetch(List.of(), options);
  }

  /**
   * Fetches the given refspecs, like {@code git fetch <name> <refspec>...}. A refspec source may be a
   * full commit id, which fetches that commit even when no ref advertises it, provided the server
   * allows it: over HTTP any commit reachable from a ref is allowed, other commits need {@code
   * uploadpack.allowAnySHA1InWant}. Abbreviated ids cannot be fetched.
   *
   * <p>For example {@code fetch(List.of(id + ":refs/remotes/origin/pinned"), new
   * FetchOptions().depth(1))} is {@code git fetch --depth 1 origin <id>:refs/remotes/origin/pinned}.
   *
   * <p>Failed attempts run again as the {@link FetchOptions#retryer} decides; fetching is idempotent,
   * so nothing is cleaned in between. Credentials go only to the origin of this remote's URL.
   *
   * @param refspecs refspecs to fetch; empty uses the remote's configured refspecs
   * @throws GitException {@link ErrorCode#NOT_FOUND} or {@link ErrorCode#GENERIC} if the server does
   *     not have or refuses a requested id, {@link ErrorCode#AUTH} if credentials are rejected; see
   *     {@link GitException#isNetwork()} for transient failures and {@link
   *     GitException#isCancelled()} for thread interrupts
   */
  public void fetch(List<String> refspecs, FetchOptions options) {
    Reporting.run(
        new Operation.Fetch(url(), refspecs, options.depth()),
        options,
        reporting -> {
          fetchOnce(refspecs, options, reporting);
          return null;
        },
        () -> {});
  }

  void fetchOnce(List<String> refspecs, FetchOptions options, Reporting reporting) {
    String url = url();
    NetworkCall.run(
        options,
        reporting,
        url,
        (arena, callbacks) ->
            git2().git_remote_fetch(
                pointer(),
                strarray(arena, refspecs),
                callbacks.fetchOptions(git2().git_fetch_options$allocate(arena)),
                MemorySegment.NULL));
  }

  private static MemorySegment strarray(Arena arena, List<String> values) {
    if (values.isEmpty()) {
      return MemorySegment.NULL;
    }
    MemorySegment array = git2().git_strarray$allocate(arena);
    MemorySegment strings = arena.allocate(ADDRESS, values.size());
    for (int i = 0; i < values.size(); i++) {
      strings.setAtIndex(ADDRESS, i, arena.allocateFrom(values.get(i)));
    }
    git2().git_strarray$strings(array, strings);
    git2().git_strarray$count(array, values.size());
    return array;
  }

  @Override
  public String toString() {
    return name() + " " + url();
  }
}
