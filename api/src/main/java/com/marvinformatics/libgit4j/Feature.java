package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Libgit2Calls.git2;

/**
 * An optional capability libgit2 was built with, as reported by {@link Libgit4j#features()} ({@code
 * git_feature_t}).
 */
public enum Feature {
  /** Thread-safe operation. */
  THREADS(git2().GIT_FEATURE_THREADS()),
  /** {@code https://} remotes. */
  HTTPS(git2().GIT_FEATURE_HTTPS()),
  /** {@code ssh://} remotes; not included in the bundled builds. */
  SSH(git2().GIT_FEATURE_SSH()),
  /** Nanosecond file timestamps in the index. */
  NSEC(git2().GIT_FEATURE_NSEC()),
  /** An HTTP parser. */
  HTTP_PARSER(git2().GIT_FEATURE_HTTP_PARSER()),
  /** Regular expressions. */
  REGEX(git2().GIT_FEATURE_REGEX()),
  /** Unicode path normalization. */
  I18N(git2().GIT_FEATURE_I18N()),
  /** NTLM HTTP authentication. */
  AUTH_NTLM(git2().GIT_FEATURE_AUTH_NTLM()),
  /** Negotiate (SPNEGO) HTTP authentication. */
  AUTH_NEGOTIATE(git2().GIT_FEATURE_AUTH_NEGOTIATE()),
  /** zlib compression. */
  COMPRESSION(git2().GIT_FEATURE_COMPRESSION()),
  /** SHA-1 object ids. */
  SHA1(git2().GIT_FEATURE_SHA1()),
  /** SHA-256 object ids. */
  SHA256(git2().GIT_FEATURE_SHA256()),
  /** {@code http://} remotes. */
  HTTP(git2().GIT_FEATURE_HTTP());

  private final int mask;

  Feature(int mask) {
    this.mask = mask;
  }

  int mask() {
    return mask;
  }
}
