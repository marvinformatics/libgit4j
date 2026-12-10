package com.marvinformatics.libgit4j;

import java.util.EnumSet;
import java.util.Set;

/**
 * A libgit2 call failed. Unchecked, like every failure in this library.
 *
 * <p>Built from {@code git_error_last()} on the thread that made the call, so the message is the one
 * libgit2 recorded for that failure. Corresponds to git2-rs {@code Error}.
 */
public class GitException extends RuntimeException {

  private static final Set<ErrorClass> NETWORK_CLASSES =
      EnumSet.of(ErrorClass.NET, ErrorClass.HTTP, ErrorClass.SSL);
  private static final Set<ErrorCode> NETWORK_CODES = EnumSet.of(ErrorCode.TIMEOUT, ErrorCode.EOF);
  private static final Set<ErrorCode> NEVER_NETWORK =
      EnumSet.of(ErrorCode.AUTH, ErrorCode.CERTIFICATE, ErrorCode.USER);
  private static final String CONNECT_FAILED = "failed to connect to ";

  private final ErrorCode code;
  private final ErrorClass errorClass;
  private final boolean cancelled;

  GitException(ErrorCode code, ErrorClass errorClass, String message, boolean cancelled) {
    super(message + " [" + code + "/" + errorClass + "]");
    this.code = code;
    this.errorClass = errorClass;
    this.cancelled = cancelled;
  }

  /** Returns what went wrong, for example {@link ErrorCode#NOT_FOUND} or {@link ErrorCode#AUTH}. */
  public ErrorCode code() {
    return code;
  }

  /** Returns which subsystem failed, for example {@link ErrorClass#NET} or {@link ErrorClass#HTTP}. */
  public ErrorClass errorClass() {
    return errorClass;
  }

  /**
   * Returns whether the operation stopped because the calling thread was interrupted. The thread's
   * interrupt status is set again before this exception is thrown.
   */
  public boolean isCancelled() {
    return cancelled;
  }

  /**
   * Returns whether this looks like a transient network failure worth retrying: a {@link
   * ErrorClass#NET}, {@link ErrorClass#HTTP} or {@link ErrorClass#SSL} error, a {@link
   * ErrorCode#TIMEOUT}, an unexpected {@link ErrorCode#EOF}, or a refused connection, which libgit2
   * reports under {@link ErrorClass#OS}. A server refusing a requested id is also reported under
   * {@link ErrorClass#NET} as "unexpected packet type", so it counts as a network failure. Rejected credentials ({@link
   * ErrorCode#AUTH}), invalid certificates ({@link ErrorCode#CERTIFICATE}) and cancellation are never
   * network failures, even though libgit2 reports some of them under the network classes.
   */
  public boolean isNetwork() {
    if (cancelled || NEVER_NETWORK.contains(code)) {
      return false;
    }
    return NETWORK_CLASSES.contains(errorClass)
        || NETWORK_CODES.contains(code)
        || errorClass == ErrorClass.OS && getMessage().startsWith(CONNECT_FAILED);
  }
}
