package com.marvinformatics.libgit4j;

/** A libgit2 call failed; carries libgit2's error code, error class and message. */
public class GitException extends RuntimeException {

  private final int code;
  private final int errorClass;

  public GitException(int code, int errorClass, String message) {
    super(message);
    this.code = code;
    this.errorClass = errorClass;
  }

  /** The negative return code of the failed call, a libgit2 {@code git_error_code}. */
  public int code() {
    return code;
  }

  /** The libgit2 {@code git_error_t} class of the error, or 0 when libgit2 recorded none. */
  public int errorClass() {
    return errorClass;
  }
}
