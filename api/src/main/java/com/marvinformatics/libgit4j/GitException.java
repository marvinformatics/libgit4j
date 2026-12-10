package com.marvinformatics.libgit4j;

import java.util.EnumSet;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A libgit2 call failed. Unchecked, like every failure in this library.
 *
 * <p>Built from {@code git_error_last()} on the thread that made the call, so the message is the one
 * libgit2 recorded for that failure. Corresponds to git2-rs {@code Error}.
 */
public class GitException extends RuntimeException {

  private static final Set<ErrorClass> NETWORK_CLASSES =
      EnumSet.of(ErrorClass.NET, ErrorClass.HTTP, ErrorClass.SSL);
  private static final Set<ErrorCode> TRANSIENT_CODES = EnumSet.of(ErrorCode.TIMEOUT, ErrorCode.EOF);
  private static final Set<ErrorCode> PERMANENT_CODES =
      EnumSet.of(ErrorCode.AUTH, ErrorCode.CERTIFICATE, ErrorCode.USER, ErrorCode.NOT_SUPPORTED);
  private static final Pattern HTTP_STATUS = Pattern.compile("(?:status code|unexpected status): (\\d{3})\\b");
  private static final int TOO_MANY_REQUESTS = 429;
  private static final int FIRST_SERVER_ERROR = 500;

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
   * <p>It is {@code true} only for failures a retry can fix:
   *
   * <ul>
   *   <li>a connection that could not be made: an error raised after connecting started and before
   *       the server answered anything, which is how libgit2 reports a refused or unreachable
   *       connection on every platform;
   *   <li>a network error about the connection, such as a reset;
   *   <li>a {@link ErrorCode#TIMEOUT};
   *   <li>an unexpected end of the connection: {@link ErrorCode#EOF}, or a network error whose
   *       message names an EOF;
   *   <li>an HTTP status of 429 (too many requests) or 5xx (server error).
   * </ul>
   *
   * <p>Everything else is permanent, for example an HTTP 403 or 404, a server refusing a requested
   * id ("unexpected packet type"), rejected credentials ({@link ErrorCode#AUTH}), invalid
   * certificates ({@link ErrorCode#CERTIFICATE}), a failing callback ({@link ErrorCode#USER}) and
   * cancellation.
   *
   * @return {@code true} if retrying may succeed
   */
  public boolean isTransientNetworkFailure() {
    if (cancelled || PERMANENT_CODES.contains(code)) {
      return false;
    }
    if (unreachable || TRANSIENT_CODES.contains(code)) {
      return true;
    }
    if (!NETWORK_CLASSES.contains(errorClass)) {
      return false;
    }
    String message = Objects.toString(detail, "");
    Matcher status = HTTP_STATUS.matcher(message);
    if (status.find()) {
      int httpStatus = Integer.parseInt(status.group(1));
      return httpStatus == TOO_MANY_REQUESTS || httpStatus >= FIRST_SERVER_ERROR;
    }
    return message.contains("EOF") || message.toLowerCase(Locale.ROOT).contains("connection");
  }
}
