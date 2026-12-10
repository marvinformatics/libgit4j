package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.internal.ffi.git2_h.C_POINTER;
import static com.marvinformatics.libgit4j.internal.ffi.git2_h.git_remote_fetch;
import static com.marvinformatics.libgit4j.internal.ffi.git2_h.git_remote_free;
import static com.marvinformatics.libgit4j.internal.ffi.git2_h.git_remote_name;
import static com.marvinformatics.libgit4j.internal.ffi.git2_h.git_remote_url;

import com.marvinformatics.libgit4j.internal.ffi.git_fetch_options;
import com.marvinformatics.libgit4j.internal.ffi.git_strarray;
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
    super(pointer, owner, ptr -> git_remote_free(ptr));
  }

  /** Returns the remote's name, such as {@code origin}. */
  public String name() {
    return Native.string(git_remote_name(pointer()));
  }

  /** Returns the fetch URL, like {@code git remote get-url <name>}. */
  public String url() {
    return Native.string(git_remote_url(pointer()));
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
   * so nothing is cleaned in between.
   *
   * @param refspecs refspecs to fetch; empty uses the remote's configured refspecs
   * @throws GitException {@link ErrorCode#NOT_FOUND} or {@link ErrorCode#GENERIC} if the server does
   *     not have or refuses a requested id, {@link ErrorCode#AUTH} if credentials are rejected; see
   *     {@link GitException#isNetwork()} for transient failures and {@link
   *     GitException#isCancelled()} for thread interrupts
   */
  public void fetch(List<String> refspecs, FetchOptions options) {
    Operation operation =
        new Operation(
            Operation.Kind.FETCH,
            url(),
            refspecs.isEmpty() ? null : String.join(" ", refspecs),
            owner().objectFormat(),
            options.depth(),
            null);
    Reporting.run(operation, options, reporting -> fetchOnce(refspecs, options, reporting), () -> {});
  }

  int fetchOnce(List<String> refspecs, FetchOptions options, Reporting reporting) {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment nativeOptions = git_fetch_options.allocate(arena);
      RemoteCallbacks callbacks = options.applyTo(nativeOptions, arena, reporting);
      return callbacks.finish(
          git_remote_fetch(pointer(), strarray(arena, refspecs), nativeOptions, MemorySegment.NULL));
    }
  }

  private static MemorySegment strarray(Arena arena, List<String> values) {
    if (values.isEmpty()) {
      return MemorySegment.NULL;
    }
    MemorySegment array = git_strarray.allocate(arena);
    MemorySegment strings = arena.allocate(C_POINTER, values.size());
    for (int i = 0; i < values.size(); i++) {
      strings.setAtIndex(C_POINTER, i, arena.allocateFrom(values.get(i)));
    }
    git_strarray.strings(array, strings);
    git_strarray.count(array, values.size());
    return array;
  }

  @Override
  public String toString() {
    return name() + " " + url();
  }
}
