package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;
import static org.assertj.core.api.Assertions.assertThat;

import com.marvinformatics.libgit4j.internal.ffi.Git2;
import java.util.EnumMap;
import java.util.Map;
import java.util.function.ToIntFunction;
import org.junit.jupiter.api.Test;

/** Checks every {@link ErrorCode} against the {@code git_error_code} value libgit2 defines for it. */
class ErrorCodeTest {

  private static final Map<ErrorCode, ToIntFunction<Git2>> LIBGIT2_CONSTANTS = new EnumMap<>(ErrorCode.class);

  static {
    LIBGIT2_CONSTANTS.put(ErrorCode.GENERIC, Git2::GIT_ERROR);
    LIBGIT2_CONSTANTS.put(ErrorCode.NOT_FOUND, Git2::GIT_ENOTFOUND);
    LIBGIT2_CONSTANTS.put(ErrorCode.EXISTS, Git2::GIT_EEXISTS);
    LIBGIT2_CONSTANTS.put(ErrorCode.AMBIGUOUS, Git2::GIT_EAMBIGUOUS);
    LIBGIT2_CONSTANTS.put(ErrorCode.BUFFER, Git2::GIT_EBUFS);
    LIBGIT2_CONSTANTS.put(ErrorCode.USER, Git2::GIT_EUSER);
    LIBGIT2_CONSTANTS.put(ErrorCode.BARE_REPO, Git2::GIT_EBAREREPO);
    LIBGIT2_CONSTANTS.put(ErrorCode.UNBORN_BRANCH, Git2::GIT_EUNBORNBRANCH);
    LIBGIT2_CONSTANTS.put(ErrorCode.UNMERGED, Git2::GIT_EUNMERGED);
    LIBGIT2_CONSTANTS.put(ErrorCode.NOT_FAST_FORWARD, Git2::GIT_ENONFASTFORWARD);
    LIBGIT2_CONSTANTS.put(ErrorCode.INVALID_SPEC, Git2::GIT_EINVALIDSPEC);
    LIBGIT2_CONSTANTS.put(ErrorCode.CONFLICT, Git2::GIT_ECONFLICT);
    LIBGIT2_CONSTANTS.put(ErrorCode.LOCKED, Git2::GIT_ELOCKED);
    LIBGIT2_CONSTANTS.put(ErrorCode.MODIFIED, Git2::GIT_EMODIFIED);
    LIBGIT2_CONSTANTS.put(ErrorCode.AUTH, Git2::GIT_EAUTH);
    LIBGIT2_CONSTANTS.put(ErrorCode.CERTIFICATE, Git2::GIT_ECERTIFICATE);
    LIBGIT2_CONSTANTS.put(ErrorCode.APPLIED, Git2::GIT_EAPPLIED);
    LIBGIT2_CONSTANTS.put(ErrorCode.PEEL, Git2::GIT_EPEEL);
    LIBGIT2_CONSTANTS.put(ErrorCode.EOF, Git2::GIT_EEOF);
    LIBGIT2_CONSTANTS.put(ErrorCode.INVALID, Git2::GIT_EINVALID);
    LIBGIT2_CONSTANTS.put(ErrorCode.UNCOMMITTED, Git2::GIT_EUNCOMMITTED);
    LIBGIT2_CONSTANTS.put(ErrorCode.DIRECTORY, Git2::GIT_EDIRECTORY);
    LIBGIT2_CONSTANTS.put(ErrorCode.MERGE_CONFLICT, Git2::GIT_EMERGECONFLICT);
    LIBGIT2_CONSTANTS.put(ErrorCode.PASSTHROUGH, Git2::GIT_PASSTHROUGH);
    LIBGIT2_CONSTANTS.put(ErrorCode.ITERATION_OVER, Git2::GIT_ITEROVER);
    LIBGIT2_CONSTANTS.put(ErrorCode.RETRY, Git2::GIT_RETRY);
    LIBGIT2_CONSTANTS.put(ErrorCode.MISMATCH, Git2::GIT_EMISMATCH);
    LIBGIT2_CONSTANTS.put(ErrorCode.INDEX_DIRTY, Git2::GIT_EINDEXDIRTY);
    LIBGIT2_CONSTANTS.put(ErrorCode.APPLY_FAIL, Git2::GIT_EAPPLYFAIL);
    LIBGIT2_CONSTANTS.put(ErrorCode.OWNER, Git2::GIT_EOWNER);
    LIBGIT2_CONSTANTS.put(ErrorCode.TIMEOUT, Git2::GIT_TIMEOUT);
    LIBGIT2_CONSTANTS.put(ErrorCode.UNCHANGED, Git2::GIT_EUNCHANGED);
    LIBGIT2_CONSTANTS.put(ErrorCode.NOT_SUPPORTED, Git2::GIT_ENOTSUPPORTED);
    LIBGIT2_CONSTANTS.put(ErrorCode.READ_ONLY, Git2::GIT_EREADONLY);
  }

  @Test
  void everyCodeMatchesItsLibgit2Constant() {
    assertThat(LIBGIT2_CONSTANTS).containsOnlyKeys(ErrorCode.values());
    LIBGIT2_CONSTANTS.forEach(
        (code, constant) -> assertThat(code.libgit2Value()).as(code.name()).isEqualTo(constant.applyAsInt(git2())));
  }
}
