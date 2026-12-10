package com.marvinformatics.libgit4j;

import com.marvinformatics.libgit4j.internal.ffi.git2_h;

public enum Feature {
  THREADS(git2_h.GIT_FEATURE_THREADS()),
  HTTPS(git2_h.GIT_FEATURE_HTTPS()),
  SSH(git2_h.GIT_FEATURE_SSH()),
  NSEC(git2_h.GIT_FEATURE_NSEC()),
  HTTP_PARSER(git2_h.GIT_FEATURE_HTTP_PARSER()),
  REGEX(git2_h.GIT_FEATURE_REGEX()),
  I18N(git2_h.GIT_FEATURE_I18N()),
  AUTH_NTLM(git2_h.GIT_FEATURE_AUTH_NTLM()),
  AUTH_NEGOTIATE(git2_h.GIT_FEATURE_AUTH_NEGOTIATE()),
  COMPRESSION(git2_h.GIT_FEATURE_COMPRESSION()),
  SHA1(git2_h.GIT_FEATURE_SHA1()),
  SHA256(git2_h.GIT_FEATURE_SHA256()),
  HTTP(git2_h.GIT_FEATURE_HTTP());

  private final int mask;

  Feature(int mask) {
    this.mask = mask;
  }

  int mask() {
    return mask;
  }
}
