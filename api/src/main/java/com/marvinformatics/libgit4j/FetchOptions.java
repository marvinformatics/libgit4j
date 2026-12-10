package com.marvinformatics.libgit4j;

import java.util.Objects;

/**
 * Options for a network operation: {@link Remote#fetch}, {@link CloneBuilder#clone} and {@link
 * Submodule#update}. The defaults fetch full history with git's tag following, no credentials and no
 * retries, and report about what the git CLI prints to {@link System.Logger}.
 *
 * <p>Every operation using these options can be cancelled by interrupting the calling thread: the
 * transfer stops at the next progress report from libgit2 and a {@link GitException} with {@link
 * GitException#isCancelled()} is thrown. A connection that sends nothing at all is ended by the
 * server timeout instead; see {@link Libgit2#setServerTimeout}.
 *
 * <p>Corresponds to libgit2's {@code git_fetch_options} and git2-rs {@code FetchOptions}; the
 * credentials and progress callbacks of git2-rs {@code RemoteCallbacks} are folded in here.
 */
public final class FetchOptions {

  static final Retryer DEFAULT_RETRYER = Retryer.NEVER;
  static final Logger DEFAULT_LOGGER = new Logger.SystemLogger();
  static final Logger.Level DEFAULT_LOG_LEVEL = Logger.Level.FULL;

  private int depth;
  private Tags tags = Tags.AUTO;
  private String username;
  private String password;
  private Retryer retryer = DEFAULT_RETRYER;
  private Logger logger = DEFAULT_LOGGER;
  private Logger.Level logLevel = DEFAULT_LOG_LEVEL;

  /** Creates options with the defaults. */
  public FetchOptions() {}

  /**
   * Limits history to {@code depth} commits from each fetched tip, like {@code git fetch --depth
   * <depth>}. {@code 0}, the default, fetches full history.
   *
   * @throws IllegalArgumentException if {@code depth} is negative
   */
  public FetchOptions depth(int depth) {
    if (depth < 0) {
      throw new IllegalArgumentException("depth must not be negative: " + depth);
    }
    this.depth = depth;
    return this;
  }

  /** Chooses which tags to download; {@link Tags#AUTO} by default. */
  public FetchOptions tags(Tags tags) {
    this.tags = Objects.requireNonNull(tags, "tags");
    return this;
  }

  /**
   * Answers the server's first request for credentials with this username and password over HTTP
   * basic authentication. If the server rejects them, the operation fails at once with {@link
   * ErrorCode#AUTH} instead of asking again. For a GitHub token, use {@code "x-access-token"} as the
   * username.
   *
   * <p>The credentials go only to the origin (scheme, host and port, not path) of the URL the
   * operation was given: the clone URL, the remote's URL for a fetch, and the parent's {@code
   * origin} remote for a submodule update. A challenge from any other origin, for example from a
   * submodule hosted elsewhere, gets no credentials and the operation fails with {@link
   * ErrorCode#AUTH}. While credentials are set, redirects to another host are not followed; those on
   * the same host still are.
   */
  public FetchOptions credentials(String username, String password) {
    this.username = Objects.requireNonNull(username, "username");
    this.password = Objects.requireNonNull(password, "password");
    return this;
  }

  /** Chooses whether failed attempts run again; {@link Retryer#NEVER} by default. */
  public FetchOptions retryer(Retryer retryer) {
    this.retryer = Objects.requireNonNull(retryer, "retryer");
    return this;
  }

  /** Chooses where operations are reported; {@link Logger.SystemLogger} by default. */
  public FetchOptions logger(Logger logger) {
    this.logger = Objects.requireNonNull(logger, "logger");
    return this;
  }

  /** Chooses how much is reported to the {@link #logger}; {@link Logger.Level#FULL} by default. */
  public FetchOptions logLevel(Logger.Level logLevel) {
    this.logLevel = Objects.requireNonNull(logLevel, "logLevel");
    return this;
  }

  int depth() {
    return depth;
  }

  Tags tags() {
    return tags;
  }

  String username() {
    return username;
  }

  String password() {
    return password;
  }

  Retryer retryer() {
    return retryer;
  }

  Logger logger() {
    return logger;
  }

  Logger.Level logLevel() {
    return logLevel;
  }
}
