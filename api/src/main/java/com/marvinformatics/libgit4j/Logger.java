package com.marvinformatics.libgit4j;

import java.time.Duration;

/**
 * Reports what network operations do, for diagnosing runs on machines you cannot access. Modelled on
 * Feign's {@code Logger}: subclasses implement {@link #log}, and may override any {@code log*}
 * method to receive the structured event instead of, or as well as, the text.
 *
 * <p>The default text follows what the git CLI prints to stderr for the same operation: the
 * equivalent command, {@code remote:} lines from the server, "Receiving objects" and "Updating
 * files" progress, and {@code Submodule path '<name>': checked out '<id>'}. URLs are redacted and
 * credentials are reported by username only, never by secret. Text that comes from the server or
 * the repository is passed through {@link #printable} before it reaches {@link #log}, so a remote
 * cannot forge log lines or send terminal escape sequences.
 *
 * <p>Set it with {@link FetchOptions#logger} and choose how much to report with {@link
 * FetchOptions#logLevel}. By default operations are reported to {@link SystemLogger} at {@link
 * Level#FULL}. All events of an operation arrive on the thread running it.
 */
public abstract class Logger {

  /** How much a {@link Logger} reports. */
  public enum Level {
    /** Nothing. */
    NONE,
    /** The command, its outcome, retries and credential attempts. */
    BASIC,
    /**
     * Everything in {@link #BASIC}, plus the server's {@code remote:} messages and transfer and
     * checkout progress, each at most once per second; about what the git CLI prints.
     */
    FULL
  }

  /** For subclasses. */
  protected Logger() {}

  /**
   * Returns {@code text} with every control character, line separator and paragraph separator
   * replaced by its {@code \}{@code uXXXX} escape, so it prints as one inert line; {@code null}
   * stays {@code null}.
   */
  public static String printable(String text) {
    if (text == null) {
      return null;
    }
    StringBuilder out = new StringBuilder(text.length());
    text.codePoints()
        .forEach(
            c -> {
              int type = Character.getType(c);
              boolean control =
                  Character.isISOControl(c)
                      || type == Character.LINE_SEPARATOR
                      || type == Character.PARAGRAPH_SEPARATOR;
              out.append(control ? String.format("\\u%04x", c) : Character.toString(c));
            });
    return out.toString();
  }

  /**
   * Writes one line about {@code operation}. Every default {@code log*} method ends here, with text
   * from the server or the repository already passed through {@link #printable}.
   *
   * @param format a {@link String#format} pattern
   */
  protected abstract void log(Operation operation, String format, Object... args);

  /** An operation starts; prints the equivalent git command. */
  protected void logStart(Operation operation) {
    log(operation, "%s", printable(operation.toString()));
  }

  /** An operation succeeded. */
  protected void logEnd(Operation operation, Duration elapsed) {
    if (operation instanceof Operation.SubmoduleUpdate update && update.commit() != null) {
      log(operation, "Submodule path '%s': checked out '%s'", printable(update.name()), update.commit());
    } else {
      log(operation, "done in %d ms", elapsed.toMillis());
    }
  }

  /** An operation failed for good, after any retries. */
  protected void logError(Operation operation, GitException error, Duration elapsed) {
    log(
        operation,
        "fatal: %s (network=%s cancelled=%s, after %d ms)",
        printable(error.getMessage()),
        error.isNetwork(),
        error.isCancelled(),
        elapsed.toMillis());
  }

  /** An attempt failed and the {@link Retryer} chose to try again. */
  protected void logRetry(Operation operation, GitException error, int nextAttempt) {
    log(operation, "retrying, attempt %d, after: %s", nextAttempt, printable(error.getMessage()));
  }

  /** The server asked for credentials and the configured username was sent; {@code url} is redacted. */
  protected void logCredentials(Operation operation, String url, String username, int attempt) {
    log(operation, "Username for '%s': %s (attempt %d)", printable(url), printable(username), attempt);
  }

  /** The server sent a progress message. */
  protected void logRemoteMessage(Operation operation, String message) {
    log(operation, "remote: %s", printable(message));
  }

  /** The transfer advanced. Throttled to once per second, plus the final report. */
  protected void logTransferProgress(Operation operation, TransferProgress progress) {
    long total = progress.totalObjects();
    log(
        operation,
        "Receiving objects: %3d%% (%d/%d), %d bytes",
        total == 0 ? 0 : progress.receivedObjects() * 100 / total,
        progress.receivedObjects(),
        total,
        progress.receivedBytes());
  }

  /** Checkout advanced. Throttled to once per second, plus the final report. */
  protected void logCheckoutProgress(Operation operation, String path, long completed, long total) {
    log(operation, "Updating files: %3d%% (%d/%d)", total == 0 ? 100 : completed * 100 / total, completed, total);
  }

  /**
   * A {@link Logger} that writes each line to the {@link System.Logger} named {@code
   * com.marvinformatics.libgit4j} at {@code INFO}. The default logger.
   */
  public static final class SystemLogger extends Logger {
    private final System.Logger logger = System.getLogger("com.marvinformatics.libgit4j");

    @Override
    protected void log(Operation operation, String format, Object... args) {
      if (logger.isLoggable(System.Logger.Level.INFO)) {
        logger.log(System.Logger.Level.INFO, String.format(format, args));
      }
    }
  }
}
