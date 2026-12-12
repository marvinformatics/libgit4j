package com.marvinformatics.libgit4j;

import java.util.List;
import java.util.Objects;

/**
 * Describes a network operation for {@link Logger}: what runs, against which URL, and with which
 * parameters. Each kind is a record whose {@code toString()} is the equivalent git command, with
 * the URL redacted.
 */
public sealed interface Operation {

  /** The URL as given, which may hold credentials; print {@link #redactedUrl()} instead. */
  String url();

  /** {@code 0} for full history. */
  int depth();

  /**
   * {@link #url()} with the userinfo masked as {@code user:***@} or {@code ***@}. Everything up to the
   * last {@code @} counts as userinfo, so an {@code @} in the path masks too much, never too little.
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

  /**
   * {@code git push <url> [<refspec>...]}; {@code refspecs} is empty for the remote's configured
   * push refspecs.
   */
  record Push(String url, List<String> refspecs) implements Operation {
    public Push {
      refspecs = List.copyOf(Objects.requireNonNull(refspecs, "refspecs"));
    }

    /** {@code 0}: a push has no depth. */
    @Override
    public int depth() {
      return 0;
    }

    @Override
    public String toString() {
      StringBuilder command = new StringBuilder("git push ").append(redactedUrl());
      refspecs.forEach(refspec -> command.append(' ').append(refspec));
      return command.toString();
    }
  }

  /** {@code git ls-remote <url>}. */
  record LsRemote(String url) implements Operation {
    /** {@code 0}: listing references has no depth. */
    @Override
    public int depth() {
      return 0;
    }

    @Override
    public String toString() {
      return "git ls-remote " + redactedUrl();
    }
  }

  /** {@code git submodule add [--depth <depth>] <url> <path>}. */
  record SubmoduleAdd(String url, String path, int depth) implements Operation {
    @Override
    public String toString() {
      return "git submodule add" + depthOption(depth) + " " + redactedUrl() + " " + path;
    }
  }

  private static String depthOption(int depth) {
    return depth > 0 ? " --depth " + depth : "";
  }
}
