package com.marvinformatics.libgit4j;

/**
 * What went wrong, from the negative return value of a libgit2 call ({@code git_error_code}), such as
 * {@link #NOT_FOUND} for a missing commit or {@link #AUTH} for rejected credentials. {@link
 * ErrorClass} says which subsystem failed. {@code ErrorCodeTest} pins each constant to its {@code
 * GIT_E*} value.
 */
public enum ErrorCode {
  /** Any failure libgit2 does not classify further ({@code GIT_ERROR}). */
  GENERIC(-1),
  NOT_FOUND(-3),
  EXISTS(-4),
  /** An abbreviated id or name matches more than one object. */
  AMBIGUOUS(-5),
  BUFFER(-6),
  /** A callback stopped the operation, including cancellation by thread interrupt. */
  USER(-7),
  BARE_REPO(-8),
  /** HEAD points to a branch that has no commits yet. */
  UNBORN_BRANCH(-9),
  UNMERGED(-10),
  NOT_FAST_FORWARD(-11),
  INVALID_SPEC(-12),
  /** Checkout conflicts with local changes. */
  CONFLICT(-13),
  LOCKED(-14),
  MODIFIED(-15),
  /** The server rejected the credentials, or none were available. */
  AUTH(-16),
  CERTIFICATE(-17),
  APPLIED(-18),
  /** The object cannot be peeled to the requested type. */
  PEEL(-19),
  /** The connection or a file ended unexpectedly. */
  EOF(-20),
  INVALID(-21),
  UNCOMMITTED(-22),
  DIRECTORY(-23),
  MERGE_CONFLICT(-24),
  PASSTHROUGH(-30),
  ITERATION_OVER(-31),
  RETRY(-32),
  MISMATCH(-33),
  INDEX_DIRTY(-34),
  APPLY_FAIL(-35),
  OWNER(-36),
  TIMEOUT(-37),
  UNCHANGED(-38),
  NOT_SUPPORTED(-39),
  READ_ONLY(-40);

  private final int value;

  ErrorCode(int value) {
    this.value = value;
  }

  public int libgit2Value() {
    return value;
  }

  static ErrorCode fromReturnCodeOrGeneric(int returnCode) {
    for (ErrorCode code : values()) {
      if (code.value == returnCode) {
        return code;
      }
    }
    return GENERIC;
  }
}
