package com.marvinformatics.libgit4j;

import java.time.Duration;

/**
 * Reports what network operations do, so you can find problems on machines you cannot reach. It
 * works like Feign's {@code Logger}: subclasses implement {@link #log}. They may also override any
 * {@code log*} method to get the structured event instead of, or as well as, the text.
 *
 * <p>The default text looks like what the git CLI prints to stderr for the same operation: the
 * equivalent command, {@code remote:} lines from the server, "Receiving objects" and "Updating
 * files" progress, and {@code Submodule path '<name>': checked out '<id>'}. URLs are redacted, and
 * credentials are shown by username only, never by secret. Text from the server or the repository
 * goes through {@link #printable} before it reaches {@link #log}, so a remote cannot forge log lines
 * or send terminal escape sequences.
 *
 * <p>Set it with {@link FetchOptions#logger}, and choose how much to report with {@link
 * FetchOptions#logLevel}. By default operations are reported to {@link SystemLogger} at {@link
 * Level#FULL}. All events of an operation arrive on the thread that runs it. An exception thrown by
 * a {@code log*} method while libgit2 runs the transfer fails the operation with a {@link
 * GitException} of {@link ErrorCode#USER} and {@link ErrorClass#CALLBACK}, caused by that exception.
 */
public abstract class Logger {

  /** How much a {@link Logger} reports. */
  public enum Level {
    /** Nothing. */
    NONE,
    /** The command, its outcome, retries and credential requests. */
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
   * Makes text safe to print on one line: every control character, line separator and paragraph
   * separator is replaced by its {@code \}{@code uXXXX} escape.
   *
   * @param text the text, possibly from a server or a repository
   * @return the escaped text; {@code null} if {@code text} is {@code null}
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
   * @param operation the operation the line is about
   * @param format a {@link String#format} pattern
   * @param args the pattern's arguments
   */
  protected abstract void log(Operation operation, String format, Object... args);

  /**
   * An operation starts; prints the equivalent git command.
   *
   * @param operation the operation
   */
  protected void logStart(Operation operation) {
    log(operation, "%s", printable(operation.toString()));
  }

  /**
   * An operation succeeded.
   *
   * @param operation the operation
   * @param elapsed the time since it started, retries included
   */
  protected void logSuccess(Operation operation, Duration elapsed) {
    if (operation instanceof Operation.SubmoduleUpdate update && update.commit() != null) {
      log(operation, "Submodule path '%s': checked out '%s'", printable(update.name()), update.commit());
    } else {
      log(operation, "done in %d ms", elapsed.toMillis());
    }
  }

  /**
   * An operation failed for good, after any retries.
   *
   * @param operation the operation
   * @param error the last failure
   * @param elapsed the time since it started, retries included
   */
  protected void logFatalError(Operation operation, GitException error, Duration elapsed) {
    log(
        operation,
        "fatal: %s (network=%s cancelled=%s, after %d ms)",
        printable(error.getMessage()),
        error.isTransientNetworkFailure(),
        error.isCancelled(),
        elapsed.toMillis());
  }

  /**
   * An attempt failed and the {@link Retryer} chose to try again.
   *
   * @param operation the operation
   * @param error the failure of the attempt
   * @param nextAttempt the number of the attempt about to run, {@code 2} for the first retry
   */
  protected void logRetry(Operation operation, GitException error, int nextAttempt) {
    log(operation, "retrying, attempt %d, after: %s", nextAttempt, printable(error.getMessage()));
  }

  /**
   * The server asked for credentials and the configured username was sent.
   *
   * @param operation the operation
   * @param url the URL that asked, redacted
   * @param username the username sent
   * @param credentialAttempt {@code 1} for the first request; a second request means the server
   *     rejected the credentials, and the operation fails without sending them again
   */
  protected void logCredentialRequest(
      Operation operation, String url, String username, int credentialAttempt) {
    log(
        operation,
        "Username for '%s': %s (attempt %d)",
        printable(url),
        printable(username),
        credentialAttempt);
  }

  /**
   * The server sent a progress message, shown by the git CLI as a {@code remote:} line.
   *
   * @param operation the operation
   * @param message one line of the message, without the line ending
   */
  protected void logRemoteMessage(Operation operation, String message) {
    log(operation, "remote: %s", printable(message));
  }

  /**
   * The transfer advanced. Throttled to once per second, plus the final report.
   *
   * @param operation the operation
   * @param progress the counts so far
   */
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

  /**
   * Checkout advanced. Throttled to once per second, plus the final report.
   *
   * @param operation the operation
   * @param checkedOutFilePath the file just written, relative to the working tree; may be {@code
   *     null}
   * @param completedFiles files written so far
   * @param totalFiles files to write
   */
  protected void logCheckoutProgress(
      Operation operation, String checkedOutFilePath, long completedFiles, long totalFiles) {
    log(
        operation,
        "Updating files: %3d%% (%d/%d)",
        totalFiles == 0 ? 100 : completedFiles * 100 / totalFiles,
        completedFiles,
        totalFiles);
  }

  /**
   * A {@link Logger} that writes each line to the {@link System.Logger} named {@code
   * com.marvinformatics.libgit4j} at {@code INFO}. The default logger.
   */
  public static final class SystemLogger extends Logger {
    private final System.Logger systemLogger = System.getLogger("com.marvinformatics.libgit4j");

    /** Creates a logger writing to {@link System.Logger} {@code com.marvinformatics.libgit4j}. */
    public SystemLogger() {}

    /**
     * Formats the line and writes it at {@code INFO}, if that level is enabled.
     *
     * @param operation the operation the line is about
     * @param format a {@link String#format} pattern
     * @param args the pattern's arguments
     */
    @Override
    protected void log(Operation operation, String format, Object... args) {
      if (systemLogger.isLoggable(System.Logger.Level.INFO)) {
        systemLogger.log(System.Logger.Level.INFO, String.format(format, args));
      }
    }
  }
}
