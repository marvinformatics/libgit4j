package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Libgit2Calls.git2;
import static java.lang.foreign.ValueLayout.JAVA_BYTE;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.nio.charset.StandardCharsets;

/**
 * The upcalls libgit2 makes during one network call, and the check of that call's result. They live
 * in the call's arena, run on the calling thread, and never let an exception escape into native
 * code.
 *
 * <p>Credentials go only to the origin (scheme, host and port) of the URL they are bound to; a
 * challenge from any other origin is refused and the call fails with {@link ErrorCode#AUTH}. With
 * credentials set, redirects to another host are refused too: WinHTTP hands the credentials
 * callback the original URL rather than the redirected one, so only libgit2's redirect check can
 * tell. Every URL libgit2 passes in is redacted before it is reported or put in an exception.
 *
 * <p>The callbacks also record whether connecting started and whether the server answered, so that
 * an {@link ErrorClass#OS} error in between is classified as an unreachable server.
 */
final class RemoteCallbacks {

  private final Arena arena;
  private final NetworkOperationRunner runner;
  private final FetchOptions options;
  private final String credentialUrl;
  private final StringBuilder remoteLine = new StringBuilder();
  private int credentialAttempts;
  private String rejectedUrl;
  private String refusedUrl;
  private boolean connecting;
  private boolean reachedServer;
  private boolean cancelled;
  private Throwable failure;

  RemoteCallbacks(
      Arena arena, NetworkOperationRunner runner, FetchOptions options, String credentialUrl) {
    this.arena = arena;
    this.runner = runner;
    this.options = options;
    this.credentialUrl = credentialUrl;
  }

  /** Initializes a {@code git_fetch_options} struct from the options and installs the callbacks. */
  MemorySegment fetchOptions(MemorySegment fetchOptions) {
    Libgit2Calls.throwIfError(
        git2().git_fetch_options_init(fetchOptions, git2().GIT_FETCH_OPTIONS_VERSION()));
    git2().git_fetch_options$depth(fetchOptions, options.depth());
    git2().git_fetch_options$download_tags(fetchOptions, options.tags().libgit2Value());
    MemorySegment callbacks = git2().git_fetch_options$callbacks(fetchOptions);
    git2().git_remote_callbacks$remote_ready(
        callbacks, git2().git_remote_ready_cb$allocate(this::remoteReady, arena));
    git2().git_remote_callbacks$transfer_progress(
        callbacks,
        git2().git_indexer_progress_cb$allocate(this::reportTransferProgressOrCancel, arena));
    git2().git_remote_callbacks$sideband_progress(
        callbacks, git2().git_transport_message_cb$allocate(this::reportSidebandLines, arena));
    if (options.username() != null) {
      git2().git_fetch_options$follow_redirects(fetchOptions, git2().GIT_REMOTE_REDIRECT_NONE());
      git2().git_remote_callbacks$credentials(
          callbacks, git2().git_credential_acquire_cb$allocate(this::acquireCredentialOnce, arena));
    }
    return fetchOptions;
  }

  void installCheckoutProgress(MemorySegment checkoutOptions) {
    if (runner.isFullLogging()) {
      git2().git_checkout_options$progress_cb(
          checkoutOptions,
          git2().git_checkout_progress_cb$allocate(this::reportCheckoutProgress, arena));
    }
  }

  void check(int result) {
    if (cancelled) {
      Thread.currentThread().interrupt();
      throw Libgit2Calls.newInterruptCancellationException();
    }
    if (failure != null) {
      throw new GitException(ErrorCode.USER, ErrorClass.CALLBACK, "a callback failed: " + failure, failure);
    }
    if (result >= 0) {
      return;
    }
    if (refusedUrl != null) {
      String origin = Urls.origin(credentialUrl);
      throw new GitException(
          ErrorCode.AUTH,
          ErrorClass.HTTP,
          refusedUrl + " asked for credentials, which are only sent to "
              + (origin == null ? "the origin of the operation, and it has none" : origin),
          false);
    }
    if (rejectedUrl != null && result == git2().GIT_EAUTH()) {
      throw new GitException(
          ErrorCode.AUTH,
          ErrorClass.HTTP,
          rejectedUrl + " rejected the credentials for user '" + options.username() + "'",
          false);
    }
    GitException error = Libgit2Calls.newGitExceptionFromLastError(result);
    throw connecting && !reachedServer && error.errorClass() == ErrorClass.OS ? error.unreachable() : error;
  }

  private int cancelIfInterrupted() {
    if (Thread.interrupted()) {
      cancelled = true;
      return git2().GIT_EUSER();
    }
    return 0;
  }

  private int remoteReady(MemorySegment remote, int direction, MemorySegment payload) {
    connecting = true;
    return cancelIfInterrupted();
  }

  private int reportTransferProgressOrCancel(MemorySegment stats, MemorySegment payload) {
    reachedServer = true;
    try {
      MemorySegment indexerProgress = stats.reinterpret(git2().git_indexer_progress$sizeof());
      runner.logTransferProgressThrottled(
          new TransferProgress(
              Integer.toUnsignedLong(git2().git_indexer_progress$total_objects(indexerProgress)),
              Integer.toUnsignedLong(git2().git_indexer_progress$received_objects(indexerProgress)),
              Integer.toUnsignedLong(git2().git_indexer_progress$indexed_objects(indexerProgress)),
              Integer.toUnsignedLong(git2().git_indexer_progress$local_objects(indexerProgress)),
              git2().git_indexer_progress$received_bytes(indexerProgress)));
      return cancelIfInterrupted();
    } catch (Throwable e) {
      failure = e;
      return git2().GIT_EUSER();
    }
  }

  private int reportSidebandLines(MemorySegment text, int length, MemorySegment payload) {
    reachedServer = true;
    try {
      String chunk = new String(text.reinterpret(length).toArray(JAVA_BYTE), StandardCharsets.UTF_8);
      for (char c : chunk.toCharArray()) {
        if (c == '\n' || c == '\r') {
          String line = remoteLine.toString().strip();
          remoteLine.setLength(0);
          if (!line.isEmpty()) {
            runner.logRemoteMessageThrottlingProgress(line, c == '\r');
          }
        } else {
          remoteLine.append(c);
        }
      }
      return cancelIfInterrupted();
    } catch (Throwable e) {
      failure = e;
      return git2().GIT_EUSER();
    }
  }

  private void reportCheckoutProgress(
      MemorySegment path, long completed, long total, MemorySegment payload) {
    try {
      runner.logThrottledCheckoutProgress(Libgit2Calls.readCStringOrNull(path), completed, total);
    } catch (Throwable e) {
      failure = e;
    }
  }

  private int acquireCredentialOnce(
      MemorySegment credentialOut,
      MemorySegment url,
      MemorySegment usernameFromUrl,
      int allowedCredentialTypes,
      MemorySegment payload) {
    reachedServer = true;
    try {
      if (cancelIfInterrupted() != 0) {
        return git2().GIT_EUSER();
      }
      String challengeUrl = Libgit2Calls.readCStringOrNull(url);
      if (!Urls.sameOrigin(credentialUrl, challengeUrl)) {
        refusedUrl = Urls.redact(challengeUrl);
        return git2().GIT_PASSTHROUGH();
      }
      if ((allowedCredentialTypes & git2().GIT_CREDENTIAL_USERPASS_PLAINTEXT()) == 0) {
        return git2().GIT_PASSTHROUGH();
      }
      credentialAttempts++;
      runner.logCredentialsSent(Urls.redact(challengeUrl), options.username(), credentialAttempts);
      if (credentialAttempts > 1) {
        rejectedUrl = Urls.redact(challengeUrl);
        return git2().GIT_EAUTH();
      }
      return git2().git_credential_userpass_plaintext_new(
          credentialOut, arena.allocateFrom(options.username()), arena.allocateFrom(options.password()));
    } catch (Throwable e) {
      failure = e;
      return git2().GIT_EUSER();
    }
  }
}
