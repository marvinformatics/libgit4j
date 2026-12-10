package com.marvinformatics.libgit4j;

/**
 * What went wrong, from the negative return value of a libgit2 call ({@code git_error_code}).
 *
 * <p>Use it to tell recoverable outcomes apart, such as {@link #NOT_FOUND} for a missing commit or
 * {@link #AUTH} for rejected credentials. {@link ErrorClass} says which subsystem failed.
 */
public enum ErrorCode {
  /** Any failure libgit2 does not classify further ({@code GIT_ERROR}). */
  GENERIC(-1),
  /** The object, reference, remote or config entry does not exist ({@code GIT_ENOTFOUND}). */
  NOT_FOUND(-3),
  /** Something already exists and prevents the operation ({@code GIT_EEXISTS}). */
  EXISTS(-4),
  /** An abbreviated id or name matches more than one object ({@code GIT_EAMBIGUOUS}). */
  AMBIGUOUS(-5),
  /** An output buffer was too small ({@code GIT_EBUFS}). */
  BUFFER(-6),
  /** A callback stopped the operation, including cancellation by thread interrupt ({@code GIT_EUSER}). */
  USER(-7),
  /** The operation needs a working directory but the repository is bare ({@code GIT_EBAREREPO}). */
  BARE_REPO(-8),
  /** HEAD points to a branch that has no commits yet ({@code GIT_EUNBORNBRANCH}). */
  UNBORN_BRANCH(-9),
  /** A merge is in progress ({@code GIT_EUNMERGED}). */
  UNMERGED(-10),
  /** A reference update is not a fast-forward ({@code GIT_ENONFASTFORWARD}). */
  NOT_FAST_FORWARD(-11),
  /** A name or refspec is malformed ({@code GIT_EINVALIDSPEC}). */
  INVALID_SPEC(-12),
  /** Checkout conflicts with local changes ({@code GIT_ECONFLICT}). */
  CONFLICT(-13),
  /** A lock file is held by another process ({@code GIT_ELOCKED}). */
  LOCKED(-14),
  /** A reference changed while it was being updated ({@code GIT_EMODIFIED}). */
  MODIFIED(-15),
  /** The server rejected the credentials, or none were available ({@code GIT_EAUTH}). */
  AUTH(-16),
  /** The server's TLS certificate is invalid ({@code GIT_ECERTIFICATE}). */
  CERTIFICATE(-17),
  /** The patch or merge was already applied ({@code GIT_EAPPLIED}). */
  APPLIED(-18),
  /** The object cannot be peeled to the requested type ({@code GIT_EPEEL}). */
  PEEL(-19),
  /** The connection or a file ended unexpectedly ({@code GIT_EEOF}). */
  EOF(-20),
  /** An argument or operation is invalid ({@code GIT_EINVALID}). */
  INVALID(-21),
  /** Uncommitted changes in the index prevent the operation ({@code GIT_EUNCOMMITTED}). */
  UNCOMMITTED(-22),
  /** The operation is not valid for a directory ({@code GIT_EDIRECTORY}). */
  DIRECTORY(-23),
  /** A merge conflict prevents the operation ({@code GIT_EMERGECONFLICT}). */
  MERGE_CONFLICT(-24),
  /** A callback declined to act ({@code GIT_PASSTHROUGH}). */
  PASSTHROUGH(-30),
  /** An iteration ended ({@code GIT_ITEROVER}). */
  ITERATION_OVER(-31),
  /** Internal retry signal ({@code GIT_RETRY}). */
  RETRY(-32),
  /** An object's content does not match its id ({@code GIT_EMISMATCH}). */
  MISMATCH(-33),
  /** Unsaved index changes would be overwritten ({@code GIT_EINDEXDIRTY}). */
  INDEX_DIRTY(-34),
  /** A patch did not apply ({@code GIT_EAPPLYFAIL}). */
  APPLY_FAIL(-35),
  /** The repository is owned by another user ({@code GIT_EOWNER}). */
  OWNER(-36),
  /** A network operation timed out ({@code GIT_TIMEOUT}). */
  TIMEOUT(-37),
  /** There were no changes ({@code GIT_EUNCHANGED}). */
  UNCHANGED(-38),
  /** An option is not supported ({@code GIT_ENOTSUPPORTED}). */
  NOT_SUPPORTED(-39),
  /** The target is read-only ({@code GIT_EREADONLY}). */
  READ_ONLY(-40);

  private final int value;

  ErrorCode(int value) {
    this.value = value;
  }

  /**
   * Returns libgit2's numeric value.
   *
   * @return the {@code git_error_code} value, always negative
   */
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
