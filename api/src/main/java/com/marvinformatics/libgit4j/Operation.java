package com.marvinformatics.libgit4j;

import java.net.URI;
import java.net.URISyntaxException;

/**
 * Describes a network operation for {@link Logger} and {@link Retryer}: what runs, against which URL,
 * and with which parameters.
 *
 * @param kind clone, fetch or submodule update
 * @param url the remote URL as given; use {@link #redactedUrl()} when printing it
 * @param revision the requested revision, the refspecs of a fetch, or the commit a submodule update
 *     checks out; {@code null} if none
 * @param objectFormat the object format when known before the transfer, or {@code null}
 * @param depth the history depth, {@code 0} for full history
 * @param submodule the submodule name for {@link Kind#SUBMODULE_UPDATE}, otherwise {@code null}
 */
public record Operation(
    Kind kind, String url, String revision, ObjectFormat objectFormat, int depth, String submodule) {

  /** The kind of network operation, named after the git command it corresponds to. */
  public enum Kind {
    /** {@code git clone}. */
    CLONE,
    /** {@code git fetch}. */
    FETCH,
    /** {@code git submodule update --init}. */
    SUBMODULE_UPDATE
  }

  /** Returns {@link #url()} with any password in it replaced by {@code ***}. */
  public String redactedUrl() {
    try {
      URI uri = new URI(url);
      String userInfo = uri.getRawUserInfo();
      if (userInfo == null || !userInfo.contains(":")) {
        return url;
      }
      String user = userInfo.substring(0, userInfo.indexOf(':'));
      return url.replace(userInfo + "@", user + ":***@");
    } catch (URISyntaxException e) {
      return url;
    }
  }

  /**
   * Returns the equivalent git command, such as {@code git clone --revision <id> --depth 1 <url>}, with
   * the URL redacted.
   */
  @Override
  public String toString() {
    StringBuilder command = new StringBuilder("git ");
    switch (kind) {
      case CLONE -> {
        command.append("clone");
        if (revision != null) {
          command.append(" --revision ").append(revision);
        }
        appendDepth(command);
        command.append(' ').append(redactedUrl());
      }
      case FETCH -> {
        command.append("fetch");
        appendDepth(command);
        command.append(' ').append(redactedUrl());
        if (revision != null) {
          command.append(' ').append(revision);
        }
      }
      case SUBMODULE_UPDATE -> {
        command.append("submodule update --init");
        appendDepth(command);
        command.append(" -- ").append(submodule);
      }
    }
    return command.toString();
  }

  private void appendDepth(StringBuilder command) {
    if (depth > 0) {
      command.append(" --depth ").append(depth);
    }
  }
}
