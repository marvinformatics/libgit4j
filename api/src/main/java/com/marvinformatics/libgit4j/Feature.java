package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;

/**
 * An optional capability libgit2 was built with, as {@link Libgit4j#features()} reports it ({@code
 * git_feature_t}, each constant {@code GIT_FEATURE_<NAME>}).
 */
public enum Feature {
  THREADS,
  HTTPS,
  /** SSH transport; the bundled builds use libssh2 on every platform. */
  SSH,
  /** Nanosecond file timestamps in the index. */
  NSEC,
  HTTP_PARSER,
  REGEX,
  /** Unicode path normalization. */
  I18N,
  AUTH_NTLM,
  AUTH_NEGOTIATE,
  COMPRESSION,
  SHA1,
  SHA256,
  HTTP;

  int mask() {
    return switch (this) {
      case THREADS -> git2().GIT_FEATURE_THREADS();
      case HTTPS -> git2().GIT_FEATURE_HTTPS();
      case SSH -> git2().GIT_FEATURE_SSH();
      case NSEC -> git2().GIT_FEATURE_NSEC();
      case HTTP_PARSER -> git2().GIT_FEATURE_HTTP_PARSER();
      case REGEX -> git2().GIT_FEATURE_REGEX();
      case I18N -> git2().GIT_FEATURE_I18N();
      case AUTH_NTLM -> git2().GIT_FEATURE_AUTH_NTLM();
      case AUTH_NEGOTIATE -> git2().GIT_FEATURE_AUTH_NEGOTIATE();
      case COMPRESSION -> git2().GIT_FEATURE_COMPRESSION();
      case SHA1 -> git2().GIT_FEATURE_SHA1();
      case SHA256 -> git2().GIT_FEATURE_SHA256();
      case HTTP -> git2().GIT_FEATURE_HTTP();
    };
  }
}
