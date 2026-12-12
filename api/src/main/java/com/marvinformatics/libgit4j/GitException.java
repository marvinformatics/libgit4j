package com.marvinformatics.libgit4j;

import java.util.EnumSet;
import java.util.Locale;
import java.util.Objects;
import java.util.OptionalInt;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A libgit2 call failed (git2-rs {@code Error}), with the message {@code git_error_last()} recorded
 * on the calling thread. Unchecked, like every failure in this library.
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

  GitException unreachable() {
    GitException copy = new GitException(code, errorClass, detail, cancelled, true, getCause());
    copy.setStackTrace(getStackTrace());
    return copy;
  }

  public ErrorCode code() {
    return code;
  }

  public ErrorClass errorClass() {
    return errorClass;
  }

  /** Whether a thread interrupt stopped the operation; the interrupt status is set again. */
  public boolean isCancelled() {
    return cancelled;
  }

  /**
   * Whether a retry can fix this failure: a server that was never reached, a reset or dropped
   * connection, {@link ErrorCode#TIMEOUT}, an unexpected EOF, or HTTP 429 or 5xx. Everything else is
   * permanent, such as HTTP 403 or 404, a refused id ("unexpected packet type"), {@link
   * ErrorCode#AUTH}, {@link ErrorCode#CERTIFICATE}, a failing callback and cancellation.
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
    OptionalInt httpStatus = httpStatus();
    if (httpStatus.isPresent()) {
      return httpStatus.getAsInt() == TOO_MANY_REQUESTS || httpStatus.getAsInt() >= FIRST_SERVER_ERROR;
    }
    String message = detail();
    return message.contains("EOF") || message.toLowerCase(Locale.ROOT).contains("connection");
  }

  String detail() {
    return Objects.toString(detail, "");
  }

  OptionalInt httpStatus() {
    Matcher status = HTTP_STATUS.matcher(detail());
    return status.find() ? OptionalInt.of(Integer.parseInt(status.group(1))) : OptionalInt.empty();
  }
}
