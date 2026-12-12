package com.marvinformatics.libgit4j;

import java.net.PasswordAuthentication;
import java.util.Optional;

/**
 * The credentials of the network operation running on this thread, for the filters and extensions
 * it runs, given only to URLs of the origin the operation sends them to.
 */
final class OperationCredentials {

  private static final ThreadLocal<OperationCredentials> CURRENT = new ThreadLocal<>();

  private final String credentialUrl;
  private final String username;
  private final String password;

  private OperationCredentials(String credentialUrl, String username, String password) {
    this.credentialUrl = credentialUrl;
    this.username = username;
    this.password = password;
  }

  static OperationCredentials enter(FetchOptions options, String credentialUrl) {
    OperationCredentials previous = CURRENT.get();
    CURRENT.set(new OperationCredentials(credentialUrl, options.username(), options.password()));
    return previous;
  }

  static void restore(OperationCredentials previous) {
    if (previous == null) {
      CURRENT.remove();
    } else {
      CURRENT.set(previous);
    }
  }

  static Optional<PasswordAuthentication> forUrl(String url) {
    OperationCredentials current = CURRENT.get();
    if (current == null
        || current.username == null
        || current.credentialUrl == null
        || !Urls.sameOrigin(current.credentialUrl, url)) {
      return Optional.empty();
    }
    return Optional.of(new PasswordAuthentication(current.username, current.password.toCharArray()));
  }
}
