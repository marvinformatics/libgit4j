package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;

/**
 * An optional capability libgit2 was built with, as reported by {@link Libgit4j#features()} ({@code
 * git_feature_t}).
 */
public enum Feature {
  /** Thread-safe operation. */
  THREADS,
  /** {@code https://} remotes. */
  HTTPS,
  /** {@code ssh://} remotes; not included in the bundled builds. */
  SSH,
  /** Nanosecond file timestamps in the index. */
  NSEC,
  /** An HTTP parser. */
  HTTP_PARSER,
  /** Regular expressions. */
  REGEX,
  /** Unicode path normalization. */
  I18N,
  /** NTLM HTTP authentication. */
  AUTH_NTLM,
  /** Negotiate (SPNEGO) HTTP authentication. */
  AUTH_NEGOTIATE,
  /** zlib compression. */
  COMPRESSION,
  /** SHA-1 object ids. */
  SHA1,
  /** SHA-256 object ids. */
  SHA256,
  /** {@code http://} remotes. */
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
