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
   * {@code git clone [--revision <revision>] [--depth <depth>] <url>}; {@code revision} is {@code
   * null} for the remote's default branch.
   */
  record Clone(String url, String revision, int depth) implements Operation {
    @Override
    public String toString() {
      return "git clone" + (revision == null ? "" : " --revision " + revision) + depthOption(depth)
          + " " + redactedUrl();
    }
  }

  /**
   * {@code git fetch [--depth <depth>] <url> [<refspec>...]}; {@code refspecs} is empty for the
   * remote's configured refspecs.
   */
  record Fetch(String url, List<String> refspecs, int depth) implements Operation {
    public Fetch {
      refspecs = List.copyOf(Objects.requireNonNull(refspecs, "refspecs"));
    }

    @Override
    public String toString() {
      StringBuilder command = new StringBuilder("git fetch").append(depthOption(depth));
      command.append(' ').append(redactedUrl());
      refspecs.forEach(refspec -> command.append(' ').append(refspec));
      return command.toString();
    }
  }

  /**
   * {@code git submodule update --init [--depth <depth>] -- <name>}; {@code commit} is the commit the
   * parent records, or {@code null} if none.
   */
  record SubmoduleUpdate(String name, String url, Oid commit, int depth) implements Operation {
    @Override
    public String toString() {
      return "git submodule update --init" + depthOption(depth) + " -- " + name;
    }
  }

  private static String depthOption(int depth) {
    return depth > 0 ? " --depth " + depth : "";
  }
}
