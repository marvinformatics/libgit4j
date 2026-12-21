package com.marvinformatics.libgit4j;

import java.time.Duration;
import java.util.function.Function;

/**
 * Runs one network operation with its {@link Retryer} and reports it to its {@link Logger}: start,
 * retries, success or fatal error, and the throttled progress events the callbacks pass on.
 */
final class NetworkOperationRunner {

  private static final long THROTTLE_NANOS = Duration.ofSeconds(1).toNanos();

  private final Operation operation;
  private final Logger logger;
  private final Logger.Level logLevel;
  private long lastTransferReportNanos;
  private long lastRemoteProgressReportNanos;
  private long lastCheckoutReportNanos;

  private NetworkOperationRunner(Operation operation, FetchOptions options) {
    this.operation = operation;
    this.logger = options.logger();
    this.logLevel = options.logLevel();
    long throttled = System.nanoTime() - THROTTLE_NANOS;
    this.lastTransferReportNanos = throttled;
    this.lastRemoteProgressReportNanos = throttled;
    this.lastCheckoutReportNanos = throttled;
  }

  static <T> T runWithRetriesAndLogging(
      Operation operation,
      FetchOptions options,
      Function<NetworkOperationRunner, T> attemptFunction,
      Runnable undoFailedAttempt) {
    return runWithRetriesAndLogging(operation, operation.url(), options, attemptFunction, undoFailedAttempt);
  }

  static <T> T runWithRetriesAndLogging(
      Operation operation,
      String credentialUrl,
      FetchOptions options,
      Function<NetworkOperationRunner, T> attemptFunction,
      Runnable undoFailedAttempt) {
    OperationCredentials previous = OperationCredentials.enter(options, credentialUrl);
    try {
      return runLogged(operation, options, attemptFunction, undoFailedAttempt);
    } finally {
      OperationCredentials.restore(previous);
    }
  }

  private static <T> T runLogged(
      Operation operation,
      FetchOptions options,
      Function<NetworkOperationRunner, T> attemptFunction,
      Runnable undoFailedAttempt) {
    NetworkOperationRunner runner = new NetworkOperationRunner(operation, options);
    long start = System.nanoTime();
    runner.logUnlessLevelNone(() -> runner.logger.logStart(operation));
    T result;
    try {
      result =
          runner.attemptUntilSuccessOrGivingUp(options.retryer().clone(), attemptFunction, undoFailedAttempt);
    } catch (RuntimeException | Error fatal) {
      Failures.cleanUpAfter(fatal, undoFailedAttempt);
      Duration elapsed = Duration.ofNanos(System.nanoTime() - start);
      try {
        runner.logUnlessLevelNone(() -> runner.logger.logFatalError(operation, fatal, elapsed));
      } catch (RuntimeException | Error loggingFailure) {
        fatal.addSuppressed(loggingFailure);
      }
      throw fatal;
    }
    Duration elapsed = Duration.ofNanos(System.nanoTime() - start);
    try {
      runner.logUnlessLevelNone(() -> runner.logger.logSuccess(operation, elapsed));
    } catch (RuntimeException | Error loggingFailure) {
      closeQuietly(result, loggingFailure);
      Failures.cleanUpAfter(loggingFailure, undoFailedAttempt);
      throw loggingFailure;
    }
    return result;
  }

  private <T> T attemptUntilSuccessOrGivingUp(
      Retryer retryer, Function<NetworkOperationRunner, T> attemptFunction, Runnable undoFailedAttempt) {
    for (int attempt = 1; ; attempt++) {
      try {
        return attemptFunction.apply(this);
      } catch (GitException error) {
        try {
          retryer.continueOrPropagate(error);
        } catch (RuntimeException fatal) {
          if (fatal != error) {
            fatal.addSuppressed(error);
          }
          throw fatal;
        }
        int retryAttemptNumber = attempt + 1;
        logUnlessLevelNone(() -> logger.logRetry(operation, error, retryAttemptNumber));
        try {
          undoFailedAttempt.run();
        } catch (RuntimeException cleanupFailure) {
          cleanupFailure.addSuppressed(error);
          throw cleanupFailure;
        }
      }
    }
  }

  private static void closeQuietly(Object result, Throwable loggingFailure) {
    if (result instanceof AutoCloseable closeable) {
      try {
        closeable.close();
      } catch (Exception closeFailure) {
        loggingFailure.addSuppressed(closeFailure);
      }
    }
  }

  static void logWarning(Operation operation, FetchOptions options, String message) {
    if (options.logLevel() != Logger.Level.NONE) {
      options.logger().logWarning(operation, message);
    }
  }

  void logCheckedOut(Oid commit, String subject) {
    logUnlessLevelNone(() -> logger.logCheckedOut(operation, commit, subject));
  }

  void logCredentialsSent(String url, String username, int credentialAttempt) {
    logUnlessLevelNone(() -> logger.logCredentialRequest(operation, url, username, credentialAttempt));
  }

  void logRemoteMessageThrottlingProgress(String message, boolean isProgressLine) {
    long now = System.nanoTime();
    if (isProgressLine && now - lastRemoteProgressReportNanos < THROTTLE_NANOS) {
      return;
    }
    if (isProgressLine) {
      lastRemoteProgressReportNanos = now;
    }
    logAtFullLevel(() -> logger.logRemoteMessage(operation, message));
  }

  void logTransferProgressThrottled(TransferProgress progress) {
    long now = System.nanoTime();
    boolean allObjectsIndexed =
        progress.totalObjects() > 0 && progress.indexedObjects() == progress.totalObjects();
    if (allObjectsIndexed || now - lastTransferReportNanos >= THROTTLE_NANOS) {
      lastTransferReportNanos = now;
      logAtFullLevel(() -> logger.logTransferProgress(operation, progress));
    }
  }

  void logThrottledCheckoutProgress(String path, long completed, long total) {
    long now = System.nanoTime();
    if (completed == total || now - lastCheckoutReportNanos >= THROTTLE_NANOS) {
      lastCheckoutReportNanos = now;
      logAtFullLevel(() -> logger.logCheckoutProgress(operation, path, completed, total));
    }
  }

  private boolean isFullLogging() {
    return logLevel == Logger.Level.FULL;
  }

  private void logUnlessLevelNone(Runnable logCall) {
    if (logLevel != Logger.Level.NONE) {
      logCall.run();
    }
  }

  private void logAtFullLevel(Runnable logCall) {
    if (isFullLogging()) {
      logCall.run();
    }
  }
}
