package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.internal.ffi.git2_h.GIT_CREDENTIAL_USERPASS_PLAINTEXT;
import static com.marvinformatics.libgit4j.internal.ffi.git2_h.GIT_EAUTH;
import static com.marvinformatics.libgit4j.internal.ffi.git2_h.GIT_EUSER;
import static com.marvinformatics.libgit4j.internal.ffi.git2_h.GIT_PASSTHROUGH;
import static com.marvinformatics.libgit4j.internal.ffi.git2_h.git_credential_userpass_plaintext_new;
import static java.lang.foreign.ValueLayout.JAVA_BYTE;

import com.marvinformatics.libgit4j.internal.ffi.git_checkout_options;
import com.marvinformatics.libgit4j.internal.ffi.git_checkout_progress_cb;
import com.marvinformatics.libgit4j.internal.ffi.git_credential_acquire_cb;
import com.marvinformatics.libgit4j.internal.ffi.git_indexer_progress;
import com.marvinformatics.libgit4j.internal.ffi.git_indexer_progress_cb;
import com.marvinformatics.libgit4j.internal.ffi.git_remote_callbacks;
import com.marvinformatics.libgit4j.internal.ffi.git_transport_message_cb;
import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.nio.charset.StandardCharsets;

/**
 * The upcalls libgit2 makes during one network operation. They live in the operation's arena, run on
 * the calling thread, and never let an exception escape into native code.
 */
final class RemoteCallbacks {

  private final Arena arena;
  private final Reporting reporting;
  private final String username;
  private final String password;
  private final StringBuilder remoteLine = new StringBuilder();
  private int credentialAttempts;
  private String rejectedUrl;
  private boolean cancelled;
  private Throwable failure;

  RemoteCallbacks(Arena arena, Reporting reporting, String username, String password) {
    this.arena = arena;
    this.reporting = reporting;
    this.username = username;
    this.password = password;
  }

  void install(MemorySegment callbacks) {
    git_remote_callbacks.transfer_progress(
        callbacks, git_indexer_progress_cb.allocate(this::transferProgress, arena));
    git_remote_callbacks.sideband_progress(
        callbacks, git_transport_message_cb.allocate(this::remoteMessage, arena));
    if (username != null) {
      git_remote_callbacks.credentials(
          callbacks, git_credential_acquire_cb.allocate(this::credentials, arena));
    }
  }

  void installCheckoutProgress(MemorySegment checkoutOptions) {
    if (reporting.full()) {
      git_checkout_options.progress_cb(
          checkoutOptions, git_checkout_progress_cb.allocate(this::checkoutProgress, arena));
    }
  }

  int finish(int result) {
    if (cancelled) {
      Thread.currentThread().interrupt();
      throw Native.cancelled();
    }
    if (failure != null) {
      throw new IllegalStateException("A libgit2 callback failed", failure);
    }
    if (rejectedUrl != null && result == GIT_EAUTH()) {
      throw new GitException(
          ErrorCode.AUTH,
          ErrorClass.HTTP,
          rejectedUrl + " rejected the credentials for user '" + username + "'",
          false);
    }
    return Native.check(result);
  }

  private int interrupted() {
    if (Thread.interrupted()) {
      cancelled = true;
      return GIT_EUSER();
    }
    return 0;
  }

  private int transferProgress(MemorySegment stats, MemorySegment payload) {
    try {
      MemorySegment progress = stats.reinterpret(git_indexer_progress.sizeof());
      reporting.transferProgress(
          new TransferProgress(
              Integer.toUnsignedLong(git_indexer_progress.total_objects(progress)),
              Integer.toUnsignedLong(git_indexer_progress.received_objects(progress)),
              Integer.toUnsignedLong(git_indexer_progress.indexed_objects(progress)),
              Integer.toUnsignedLong(git_indexer_progress.local_objects(progress)),
              git_indexer_progress.received_bytes(progress)));
      return interrupted();
    } catch (Throwable e) {
      failure = e;
      return GIT_EUSER();
    }
  }

  private int remoteMessage(MemorySegment text, int length, MemorySegment payload) {
    try {
      String chunk = new String(text.reinterpret(length).toArray(JAVA_BYTE), StandardCharsets.UTF_8);
      for (char c : chunk.toCharArray()) {
        if (c == '\n' || c == '\r') {
          String line = remoteLine.toString().strip();
          remoteLine.setLength(0);
          if (!line.isEmpty()) {
            reporting.remoteMessage(line, c == '\r');
          }
        } else {
          remoteLine.append(c);
        }
      }
      return interrupted();
    } catch (Throwable e) {
      failure = e;
      return GIT_EUSER();
    }
  }

  private void checkoutProgress(MemorySegment path, long completed, long total, MemorySegment payload) {
    try {
      reporting.checkoutProgress(Native.string(path), completed, total);
    } catch (Throwable e) {
      failure = e;
    }
  }

  private int credentials(
      MemorySegment out, MemorySegment url, MemorySegment usernameFromUrl, int allowed, MemorySegment payload) {
    try {
      if (interrupted() != 0) {
        return GIT_EUSER();
      }
      if ((allowed & GIT_CREDENTIAL_USERPASS_PLAINTEXT()) == 0) {
        return GIT_PASSTHROUGH();
      }
      credentialAttempts++;
      reporting.credentials(Native.string(url), username, credentialAttempts);
      if (credentialAttempts > 1) {
        rejectedUrl = Native.string(url);
        return GIT_EAUTH();
      }
      return git_credential_userpass_plaintext_new(
          out, arena.allocateFrom(username), arena.allocateFrom(password));
    } catch (Throwable e) {
      failure = e;
      return GIT_EUSER();
    }
  }
}
