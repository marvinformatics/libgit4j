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
  private static final Set<ErrorCode> NON_NETWORK_CODES =
      EnumSet.of(ErrorCode.AUTH, ErrorCode.CERTIFICATE, ErrorCode.USER, ErrorCode.NOT_SUPPORTED);

  private final ErrorCode code;
  private final ErrorClass errorClass;
  private final String detail;
  private final boolean cancelled;
  private final boolean unreachable;

  GitException(ErrorCode code, ErrorClass errorClass, String message, boolean cancelled) {
    this(code, errorClass, message, cancelled, false, null);
  }

  GitException(ErrorCode code, ErrorClass errorClass, String message, Throwable cause) {
    this(code, errorClass, message, false, false, cause);
  }

  private GitException(
      ErrorCode code,
      ErrorClass errorClass,
      String message,
      boolean cancelled,
      boolean unreachable,
      Throwable cause) {
    super(message + " [" + code + "/" + errorClass + "]", cause);
    this.code = code;
    this.errorClass = errorClass;
    this.detail = message;
    this.cancelled = cancelled;
    this.unreachable = unreachable;
  }

  /** Returns this failure marked as happening before the server answered at all. */
  GitException unreachable() {
    GitException copy = new GitException(code, errorClass, detail, cancelled, true, getCause());
    copy.setStackTrace(getStackTrace());
    return copy;
  }

  /**
   * Returns what went wrong.
   *
   * @return the error code, for example {@link ErrorCode#NOT_FOUND} or {@link ErrorCode#AUTH}
   */
  public ErrorCode code() {
    return code;
  }

  /**
   * Returns which subsystem failed.
   *
   * @return the error class, for example {@link ErrorClass#NET} or {@link ErrorClass#HTTP}
   */
  public ErrorClass errorClass() {
    return errorClass;
  }

  /**
   * Returns whether the operation stopped because the calling thread was interrupted. The thread's
   * interrupt status is set again before this exception is thrown.
   *
   * @return {@code true} if the operation was cancelled by a thread interrupt
   */
  public boolean isCancelled() {
    return cancelled;
  }

  /**
   * Returns whether this is a network failure that is worth trying again.
   *
   * <p>It is {@code true} for:
   *
   * <ul>
   *   <li>a {@link ErrorClass#NET}, {@link ErrorClass#HTTP} or {@link ErrorClass#SSL} error;
   *   <li>a {@link ErrorCode#TIMEOUT};
   *   <li>an unexpected {@link ErrorCode#EOF};
   *   <li>an {@link ErrorClass#OS} error raised after connecting started and before the server
   *       answered anything. This is how libgit2 reports a refused or unreachable connection on every
   *       platform;
   *   <li>a server refusing a requested id, which libgit2 reports under {@link ErrorClass#NET} as
   *       "unexpected packet type".
   * </ul>
   *
   * <p>It is {@code false} for these, even though libgit2 reports some of them under the network
   * classes:
   *
   * <ul>
   *   <li>rejected credentials ({@link ErrorCode#AUTH});
   *   <li>invalid certificates ({@link ErrorCode#CERTIFICATE});
   *   <li>a failing callback ({@link ErrorCode#USER});
   *   <li>unsupported operations ({@link ErrorCode#NOT_SUPPORTED});
   *   <li>cancellation.
   * </ul>
   *
   * @return {@code true} if retrying may succeed
   */
  public boolean isTransientNetworkFailure() {
    if (cancelled || NON_NETWORK_CODES.contains(code)) {
      return false;
    }
    return unreachable || NETWORK_CLASSES.contains(errorClass) || NETWORK_CODES.contains(code);
  }
}
