package com.marvinformatics.libgit4j;

import java.net.PasswordAuthentication;
import java.util.List;
import java.util.Optional;

/**
 * A push that is about to send its references, as {@link Extension#beforePush} sees it.
 *
 * @param repository the repository pushing; it stays owned by the caller, so do not close it
 * @param remoteName the remote's name, such as {@code origin}; empty for a remote made from a URL
 * @param url where the push goes: the remote's push URL if set, else its URL
 * @param updates the references the push updates
 */
public record PushContext(
    Repository repository, Optional<String> remoteName, String url, List<PushUpdate> updates) {

  /**
   * The push's {@link FetchOptions#credentials}, if it has any and {@code url} has the same origin
   * (scheme, host and port) as {@link #url()}, the same rule libgit4j applies to its own requests.
   */
  public Optional<PasswordAuthentication> credentialsFor(String url) {
    return Urls.sameOrigin(this.url, url) ? OperationCredentials.forUrl(url) : Optional.empty();
  }
}
