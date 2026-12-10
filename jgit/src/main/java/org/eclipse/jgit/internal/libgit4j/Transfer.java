package org.eclipse.jgit.internal.libgit4j;

import com.marvinformatics.libgit4j.AutotagOption;
import com.marvinformatics.libgit4j.Cred;
import com.marvinformatics.libgit4j.CredentialType;
import com.marvinformatics.libgit4j.FetchOptions;
import com.marvinformatics.libgit4j.Libgit2;
import com.marvinformatics.libgit4j.PushOptions;
import com.marvinformatics.libgit4j.RemoteCallbacks;
import java.net.URISyntaxException;
import java.time.Duration;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import org.eclipse.jgit.transport.CredentialItem;
import org.eclipse.jgit.transport.CredentialsProvider;
import org.eclipse.jgit.transport.TagOpt;
import org.eclipse.jgit.transport.URIish;

public record Transfer(CredentialsProvider credentials, int timeoutSeconds) {

  public static Transfer of(CredentialsProvider credentials, int timeoutSeconds) {
    return new Transfer(
        credentials != null ? credentials : CredentialsProvider.getDefault(), timeoutSeconds);
  }

  FetchOptions fetchOptions(int depth, TagOpt tagOpt) {
    applyTimeout();
    FetchOptions options = new FetchOptions().remoteCallbacks(callbacks());
    if (depth > 0) {
      options.depth(depth);
    }
    return options.downloadTags(autotag(tagOpt));
  }

  PushOptions pushOptions() {
    applyTimeout();
    return new PushOptions().remoteCallbacks(callbacks());
  }

  private RemoteCallbacks callbacks() {
    RemoteCallbacks callbacks = new RemoteCallbacks();
    if (credentials != null) {
      AtomicInteger attempts = new AtomicInteger();
      callbacks.credentials((url, usernameFromUrl, allowed) -> cred(url, allowed, attempts));
    }
    return callbacks;
  }

  private Cred cred(String url, Set<CredentialType> allowed, AtomicInteger attempts) {
    if (!allowed.contains(CredentialType.USER_PASS_PLAINTEXT) || attempts.incrementAndGet() > 1) {
      return null;
    }
    CredentialItem.Username username = new CredentialItem.Username();
    CredentialItem.Password password = new CredentialItem.Password();
    if (!credentials.supports(username, password)
        || !credentials.get(uri(url), username, password)
        || password.getValue() == null) {
      return null;
    }
    return Cred.userpassPlaintext(username.getValue(), new String(password.getValue()));
  }

  private void applyTimeout() {
    if (timeoutSeconds > 0) {
      Duration timeout = Duration.ofSeconds(timeoutSeconds);
      Libgit2.setServerConnectTimeout(timeout);
      Libgit2.setServerTimeout(timeout);
    }
  }

  private static URIish uri(String url) {
    try {
      return new URIish(url);
    } catch (URISyntaxException e) {
      return new URIish().setPath(url);
    }
  }

  private static AutotagOption autotag(TagOpt tagOpt) {
    if (tagOpt == null) {
      return AutotagOption.UNSPECIFIED;
    }
    return switch (tagOpt) {
      case AUTO_FOLLOW -> AutotagOption.AUTO;
      case NO_TAGS -> AutotagOption.NONE;
      case FETCH_TAGS -> AutotagOption.ALL;
    };
  }
}
