package com.marvinformatics.libgit4j;

import java.time.Duration;

/**
 * Reports what network operations do, in the words of the git CLI, like Feign's {@code Logger}:
 * subclasses implement {@link #log} and may override any {@code log*} event. URLs are redacted, and
 * server or repository text passes through {@link #printable} first. Events arrive on the thread that
 * runs the operation. An exception thrown from a callback event (credential requests, {@code
 * remote:} messages, transfer and checkout progress) fails the operation with {@link
 * ErrorCode#USER}; one thrown from any other event fails it as thrown, except from {@link
 * #logFatalError}, where it is suppressed into the failure being reported.
 */
public abstract class Logger {

  /** How much a {@link Logger} reports. */
  public enum Level {
    NONE,
    /** The command, its outcome, retries and credential requests. */
    BASIC,
    /** {@link #BASIC} plus {@code remote:} messages and progress, at most once per second. */
    FULL
  }

  protected Logger() {}

  /**
   * Replaces every control character, line separator and paragraph separator with its {@code
   * \}{@code uXXXX} escape, so a remote cannot forge log lines or send terminal escapes.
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

  /** Writes one {@link String#format} line; every default {@code log*} event ends here. */
  protected abstract void log(Operation operation, String format, Object... args);

  /** Prints the equivalent git command. */
  protected void logStart(Operation operation) {
    log(operation, "%s", printable(operation.toString()));
  }

  /** A git-style warning, such as a depth ignored for a local clone. */
  protected void logWarning(Operation operation, String message) {
    log(operation, "warning: %s", printable(message));
  }

  /** A clone checked out {@code commit}; {@code subject} is its first line. */
  protected void logCheckedOut(Operation operation, Oid commit, String subject) {
    log(operation, "HEAD is now at %s %s", commit.abbrev(7), printable(subject));
  }

  protected void logSuccess(Operation operation, Duration elapsed) {
    if (operation instanceof Operation.SubmoduleUpdate update && update.commit() != null) {
      log(operation, "Submodule path '%s': checked out '%s'", printable(update.name()), update.commit());
    } else {
      log(operation, "done in %d ms", elapsed.toMillis());
    }
  }

  /**
   * The operation failed for good, after any retries and after removing what it created; {@code
   * error} is what it throws, a {@link GitException} or any other exception, such as one from a
   * {@link Retryer}. A failure to remove what it created is suppressed in {@code error} and logged
   * after it.
   */
  protected void logFatalError(Operation operation, Throwable error, Duration elapsed) {
    if (error instanceof GitException gitError) {
      log(
          operation,
          "fatal: %s (network=%s cancelled=%s, after %d ms)",
          printable(gitError.getMessage()),
          gitError.isTransientNetworkFailure(),
          gitError.isCancelled(),
          elapsed.toMillis());
    } else {
      log(operation, "fatal: %s (after %d ms)", printable(error.toString()), elapsed.toMillis());
    }
    for (Throwable suppressed : error.getSuppressed()) {
      log(operation, "suppressed: %s", printable(suppressed.toString()));
    }
  }

  /** The {@link Retryer} chose to try again; {@code nextAttempt} is {@code 2} for the first retry. */
  protected void logRetry(Operation operation, GitException error, int nextAttempt) {
    log(operation, "retrying, attempt %d, after: %s", nextAttempt, printable(error.getMessage()));
  }

  /**
   * The server asked for credentials and {@code username} was sent. A {@code credentialAttempt} of
   * {@code 2} means the server rejected them, and the operation fails without sending them again.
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

  /** One line the server sent, shown by the git CLI as {@code remote:}. */
  protected void logRemoteMessage(Operation operation, String message) {
    log(operation, "remote: %s", printable(message));
  }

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

  /** {@code checkedOutFilePath} is relative to the working tree and may be {@code null}. */
  protected void logCheckoutProgress(
      Operation operation, String checkedOutFilePath, long completedFiles, long totalFiles) {
    log(
        operation,
        "Updating files: %3d%% (%d/%d)",
        totalFiles == 0 ? 100 : completedFiles * 100 / totalFiles,
        completedFiles,
        totalFiles);
  }

  /** The default: writes at {@code INFO} to the {@link System.Logger} {@code com.marvinformatics.libgit4j}. */
  public static final class SystemLogger extends Logger {
    private final System.Logger systemLogger = System.getLogger("com.marvinformatics.libgit4j");

    @Override
    protected void log(Operation operation, String format, Object... args) {
      if (systemLogger.isLoggable(System.Logger.Level.INFO)) {
        systemLogger.log(System.Logger.Level.INFO, String.format(format, args));
      }
    }
  }
}
