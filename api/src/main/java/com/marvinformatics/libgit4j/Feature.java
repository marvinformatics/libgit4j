package com.marvinformatics.libgit4j;

import com.marvinformatics.libgit4j.internal.ffi.Git2;
import com.marvinformatics.libgit4j.internal.ffi.Git2Loader;
import java.util.function.ToIntFunction;

public enum Feature {
  THREADS(Git2::GIT_FEATURE_THREADS),
  HTTPS(Git2::GIT_FEATURE_HTTPS),
  SSH(Git2::GIT_FEATURE_SSH),
  NSEC(Git2::GIT_FEATURE_NSEC),
  HTTP_PARSER(Git2::GIT_FEATURE_HTTP_PARSER),
  REGEX(Git2::GIT_FEATURE_REGEX),
  I18N(Git2::GIT_FEATURE_I18N),
  AUTH_NTLM(Git2::GIT_FEATURE_AUTH_NTLM),
  AUTH_NEGOTIATE(Git2::GIT_FEATURE_AUTH_NEGOTIATE),
  COMPRESSION(Git2::GIT_FEATURE_COMPRESSION),
  SHA1(Git2::GIT_FEATURE_SHA1),
  SHA256(Git2::GIT_FEATURE_SHA256),
  HTTP(Git2::GIT_FEATURE_HTTP);

  private final ToIntFunction<Git2> mask;

  Feature(ToIntFunction<Git2> mask) {
    this.mask = mask;
  }

  int mask() {
    return mask.applyAsInt(Git2Loader.git2());
  }
}
