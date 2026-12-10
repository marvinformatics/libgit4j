package com.marvinformatics.libgit4j;

import java.lang.foreign.Arena;

/**
 * Runs one native libgit2 network call with {@link RemoteCallbacks} and always checks its result,
 * so cancellation, callback failures, refused or rejected credentials and unreachable servers
 * become the right {@link GitException}. The callbacks' upcall stubs live in an arena that stays
 * open for the whole native call.
 *
 * <p>One attempt of an operation may make several network calls (a clone probes the remote's object
 * format, then clones), so retries stay in {@link NetworkOperationRunner#runWithRetriesAndLogging}.
 */
final class NetworkCall {

  /** The native call: fills its options through the callbacks and returns libgit2's result. */
  @FunctionalInterface
  interface Body {
    int call(Arena arena, RemoteCallbacks callbacks);
  }

  private NetworkCall() {}

  /**
   * @param credentialUrl the URL whose origin may receive the credentials, or {@code null} to send
   *     them nowhere
   */
  static void run(
      FetchOptions options, NetworkOperationRunner runner, String credentialUrl, Body body) {
    try (Arena arena = Arena.ofConfined()) {
      RemoteCallbacks callbacks = new RemoteCallbacks(arena, runner, options, credentialUrl);
      callbacks.check(body.call(arena, callbacks));
    }
  }
}
