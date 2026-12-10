package com.marvinformatics.libgit4j;

import java.lang.foreign.Arena;

/** Runs one native libgit2 network call with {@link RemoteCallbacks} kept alive until it returns. */
final class NetworkCall {

  @FunctionalInterface
  interface Body {
    int call(Arena arena, RemoteCallbacks callbacks);
  }

  private NetworkCall() {}

  static void run(
      FetchOptions options, NetworkOperationRunner runner, String credentialUrl, Body body) {
    try (Arena arena = Arena.ofConfined()) {
      RemoteCallbacks callbacks = new RemoteCallbacks(arena, runner, options, credentialUrl);
      callbacks.check(body.call(arena, callbacks));
    }
  }
}
