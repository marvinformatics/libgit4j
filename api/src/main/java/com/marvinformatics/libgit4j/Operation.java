package com.marvinformatics.libgit4j;

import java.util.List;
import java.util.Objects;

/**
 * Describes a network operation for {@link Logger}: what runs, against which URL, and with which
 * parameters. Each kind is a record whose {@code toString()} is the equivalent git command, with
 * the URL redacted.
 */
public sealed interface Operation {

  /**
   * Returns the remote URL as given; use {@link #redactedUrl()} when printing it.
   *
   * @return the URL, which may hold credentials
   */
  String url();

  /**
   * Returns the history depth.
   *
   * @return the depth, {@code 0} for full history
   */
  int depth();

  /**
   * Returns {@link #url()} with any userinfo masked, as {@code user:***@} or {@code ***@}. Everything
   * up to the last {@code @} counts as userinfo, so a URL with {@code @} in its path is masked too
   * much rather than a secret too little.
   *
   * @return the URL, safe to print
   */
  default String redactedUrl() {
    return Urls.redact(url());
  }

  /**
   * {@code git clone [--revision <revision>] [--depth <depth>] <url>}.
   *
   * @param url the remote URL as given
   * @param revision the requested revision, or {@code null} for the remote's default branch
   * @param depth the history depth, {@code 0} for full history
   */
  record Clone(String url, String revision, int depth) implements Operation {
    /**
     * Returns the equivalent git command.
     *
     * @return {@code git clone ...} with the URL redacted
     */
    @Override
    public String toString() {
      return "git clone" + (revision == null ? "" : " --revision " + revision) + depthOption(depth)
          + " " + redactedUrl();
    }
  }

  /**
   * {@code git fetch [--depth <depth>] <url> [<refspec>...]}.
   *
   * @param url the remote URL
   * @param refspecs the refspecs fetched; empty for the remote's configured refspecs
   * @param depth the history depth, {@code 0} for full history
   */
  record Fetch(String url, List<String> refspecs, int depth) implements Operation {
    /**
     * Copies {@code refspecs}.
     *
     * @param url the remote URL
     * @param refspecs the refspecs fetched; empty for the remote's configured refspecs
     * @param depth the history depth, {@code 0} for full history
     */
    public Fetch {
      refspecs = List.copyOf(Objects.requireNonNull(refspecs, "refspecs"));
    }

    /**
     * Returns the equivalent git command.
     *
     * @return {@code git fetch ...} with the URL redacted
     */
    @Override
    public String toString() {
      StringBuilder command = new StringBuilder("git fetch").append(depthOption(depth));
      command.append(' ').append(redactedUrl());
      refspecs.forEach(refspec -> command.append(' ').append(refspec));
      return command.toString();
    }
  }

  /**
   * {@code git submodule update --init [--depth <depth>] -- <name>}.
   *
   * @param name the submodule name
   * @param url the URL the submodule is fetched from
   * @param commit the commit the parent records and the update checks out, or {@code null} if none
   * @param depth the history depth, {@code 0} for full history
   */
  record SubmoduleUpdate(String name, String url, Oid commit, int depth) implements Operation {
    /**
     * Returns the equivalent git command.
     *
     * @return {@code git submodule update --init ... -- <name>}
     */
    @Override
    public String toString() {
      return "git submodule update --init" + depthOption(depth) + " -- " + name;
    }
  }

  private static String depthOption(int depth) {
    return depth > 0 ? " --depth " + depth : "";
  }
}
