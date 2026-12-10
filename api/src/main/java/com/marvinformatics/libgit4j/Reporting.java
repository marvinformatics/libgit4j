package com.marvinformatics.libgit4j;

import java.time.Duration;
import java.util.function.Function;

/** Runs one network operation with its {@link Retryer} and reports it to its {@link Logger}. */
final class Reporting {

  private static final long THROTTLE_NANOS = Duration.ofSeconds(1).toNanos();

  private final Operation operation;
  private final Logger logger;
  private final Logger.Level level;
  private long lastTransfer;
  private long lastRemoteProgress;
  private long lastCheckout;

  private Reporting(Operation operation, FetchOptions options) {
    this.operation = operation;
    this.logger = options.logger();
    this.level = options.logLevel();
    long throttled = System.nanoTime() - THROTTLE_NANOS;
    this.lastTransfer = throttled;
    this.lastRemoteProgress = throttled;
    this.lastCheckout = throttled;
  }

  static <T> T run(
      Operation operation,
      FetchOptions options,
      Function<Reporting, T> attemptFunction,
      Runnable beforeRetry) {
    Reporting reporting = new Reporting(operation, options);
    Retryer retryer = options.retryer().clone();
    long start = System.nanoTime();
    reporting.basic(() -> reporting.logger.logStart(operation));
    for (int attempt = 1; ; attempt++) {
      try {
        T result = attemptFunction.apply(reporting);
        Duration elapsed = Duration.ofNanos(System.nanoTime() - start);
        reporting.basic(() -> reporting.logger.logEnd(operation, elapsed));
        return result;
      } catch (GitException error) {
        try {
          retryer.continueOrPropagate(error);
          int next = attempt + 1;
          reporting.basic(() -> reporting.logger.logRetry(operation, error, next));
          beforeRetry.run();
        } catch (RuntimeException fatal) {
          Duration elapsed = Duration.ofNanos(System.nanoTime() - start);
          reporting.basic(() -> reporting.logger.logError(operation, error, elapsed));
          if (fatal != error) {
            fatal.addSuppressed(error);
          }
          throw fatal;
        }
      }
    }
  }

  void credentials(String url, String username, int attempt) {
    basic(() -> logger.logCredentials(operation, url, username, attempt));
  }

  void remoteMessage(String message, boolean progress) {
    long now = System.nanoTime();
    if (progress && now - lastRemoteProgress < THROTTLE_NANOS) {
      return;
    }
    if (progress) {
      lastRemoteProgress = now;
    }
    full(() -> logger.logRemoteMessage(operation, message));
  }

  void transferProgress(TransferProgress progress) {
    long now = System.nanoTime();
    boolean done = progress.totalObjects() > 0 && progress.indexedObjects() == progress.totalObjects();
    if (done || now - lastTransfer >= THROTTLE_NANOS) {
      lastTransfer = now;
      full(() -> logger.logTransferProgress(operation, progress));
    }
  }

  void checkoutProgress(String path, long completed, long total) {
    long now = System.nanoTime();
    if (completed == total || now - lastCheckout >= THROTTLE_NANOS) {
      lastCheckout = now;
      full(() -> logger.logCheckoutProgress(operation, path, completed, total));
    }
  }

  boolean full() {
    return level == Logger.Level.FULL;
  }

  private void basic(Runnable event) {
    if (level != Logger.Level.NONE) {
      event.run();
    }
  }

  private void full(Runnable event) {
    if (full()) {
      event.run();
    }
  }
}
