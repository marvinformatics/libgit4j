package com.marvinformatics.libgit4j;

public class GitException extends RuntimeException {

  private final ErrorCode code;
  private final ErrorClass errorClass;

  public GitException(ErrorCode code, ErrorClass errorClass, String message) {
    super(message);
    this.code = code;
    this.errorClass = errorClass;
  }

  public ErrorCode code() {
    return code;
  }

  public ErrorClass errorClass() {
    return errorClass;
  }

  public boolean isNetwork() {
    throw CoreStub.missing("GitException.isNetwork()");
  }
}
