package com.marvinformatics.libgit4j;

import java.util.Objects;

/**
 * Options for the network operations {@link Remote#fetch}, {@link CloneBuilder#clone} and {@link
 * Submodule#update}. By default an operation fetches the full history and follows tags like git
 * does. It sends no credentials and does not retry failed attempts. It reports about what the git
 * CLI prints, to {@link System.Logger}.
 *
 * <p>You can stop any operation that uses these options by interrupting the calling thread. The
 * transfer stops at the next progress report from libgit2, and a {@link GitException} is thrown for
 * which {@link GitException#isCancelled()} is true. A connection that sends no data at all is ended
 * by the server timeout instead; see {@link Libgit4j#setServerTimeout}.
 *
 * <p>This matches libgit2's {@code git_fetch_options} and git2-rs {@code FetchOptions}. It also
 * holds the credentials and progress callbacks of git2-rs {@code RemoteCallbacks}.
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
  private boolean allowFileProtocol;

  /** Creates options with the defaults. */
  public FetchOptions() {}

  /**
   * Limits history to {@code depth} commits from each fetched tip, like {@code git fetch --depth
   * <depth>}. {@code 0}, the default, fetches full history.
   *
   * @param depth the number of commits to fetch from each tip, or {@code 0} for full history
   * @return these options
   * @throws IllegalArgumentException if {@code depth} is negative
   */
  public FetchOptions depth(int depth) {
    if (depth < 0) {
      throw new IllegalArgumentException("depth must not be negative: " + depth);
    }
    this.depth = depth;
    return this;
  }

  /**
   * Chooses which tags to download, like {@code git fetch --tags} or {@code --no-tags}.
   *
   * @param tags which tags to download; {@link Tags#AUTO} by default
   * @return these options
   */
  public FetchOptions tags(Tags tags) {
    this.tags = Objects.requireNonNull(tags, "tags");
    return this;
  }

  /**
   * Sends this username and password to the server with HTTP basic authentication. They are sent
   * only once: if the server rejects them, the operation fails at once with {@link ErrorCode#AUTH}
   * and does not ask again. For a GitHub token, use {@code "x-access-token"} as the username.
   *
   * <p>The credentials go only to the origin (scheme, host and port, not path) of the URL the
   * operation was given: the clone URL, the remote's URL for a fetch, and the parent's {@code
   * origin} remote for a submodule update. A challenge from any other origin, for example from a
   * submodule hosted elsewhere, gets no credentials and the operation fails with {@link
   * ErrorCode#AUTH}. While credentials are set, redirects to another host are not followed; those on
   * the same host still are, except on Windows, where libgit2's WinHTTP transport follows only
   * redirects from {@code http://} to {@code https://}.
   *
   * @param username the username, such as {@code "x-access-token"}
   * @param password the password or token
   * @return these options
   */
  public FetchOptions credentials(String username, String password) {
    this.username = Objects.requireNonNull(username, "username");
    this.password = Objects.requireNonNull(password, "password");
    return this;
  }

  /**
   * Allows {@link Submodule#update} to clone submodules from local paths and {@code file://} URLs,
   * like {@code git -c protocol.file.allow=always submodule update}. Git refuses them by default since
   * 2.38.1, because a repository could otherwise make the update read any repository on this machine;
   * so does this library. Clone and fetch are not affected: their URL is the caller's own.
   *
   * @param allow whether local submodule URLs are allowed; {@code false} by default
   * @return these options
   */
  public FetchOptions allowFileProtocol(boolean allow) {
    this.allowFileProtocol = allow;
    return this;
  }

  /**
   * Chooses whether failed attempts run again.
   *
   * @param retryer the retry policy; {@link Retryer#NEVER} by default
   * @return these options
   */
  public FetchOptions retryer(Retryer retryer) {
    this.retryer = Objects.requireNonNull(retryer, "retryer");
    return this;
  }

  /**
   * Chooses where operations are reported.
   *
   * @param logger the logger; {@link Logger.SystemLogger} by default
   * @return these options
   */
  public FetchOptions logger(Logger logger) {
    this.logger = Objects.requireNonNull(logger, "logger");
    return this;
  }

  /**
   * Chooses how much is reported to the {@link #logger}.
   *
   * @param logLevel how much to report; {@link Logger.Level#FULL} by default
   * @return these options
   */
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

  boolean allowFileProtocol() {
    return allowFileProtocol;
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
