package com.marvinformatics.libgit4j;

import java.time.Duration;

/**
 * Decides whether a failed network operation runs again. Modelled on Feign's {@code Retryer}: each
 * operation works on its own {@link #clone()}, so implementations may keep per-operation state such as
 * the attempt count.
 *
 * <p>Applies to {@link CloneBuilder#clone}, {@link Remote#fetch} and {@link Submodule#update}. The
 * library makes a retry safe: a retried clone first empties the target directory, and a retried
 * submodule update first removes what the failed attempt cloned. Set it with {@link
 * FetchOptions#retryer}.
 */
public interface Retryer extends Cloneable {

  /** Never retries. */
  Retryer NEVER =
      new Retryer() {
        @Override
        public void continueOrPropagate(GitException error) {
          throw error;
        }

        @Override
        public Retryer clone() {
          return this;
        }
      };

  /**
   * Returns normally to run the operation again, after sleeping if it wants to back off, or throws
   * {@code error} (or another exception) to give up.
   */
  void continueOrPropagate(GitException error);

  /** Returns a fresh instance for one operation. */
  Retryer clone();

  /**
   * Retries {@linkplain GitException#isNetwork() network failures} with exponential backoff, up to a
   * number of attempts. Gives up at once on any other failure, and when the thread is interrupted,
   * before or while waiting, in which case the interrupt status is kept.
   */
  final class Default implements Retryer {
    private final int maxAttempts;
    private final Duration period;
    private final Duration maxPeriod;
    private int attempt = 1;

    /** Three attempts, waiting 1 second and then 2 seconds, at most 10 seconds between attempts. */
    public Default() {
      this(3, Duration.ofSeconds(1), Duration.ofSeconds(10));
    }

    /**
     * @param maxAttempts attempts in total, including the first
     * @param period the wait before the second attempt; doubles for each later one
     * @param maxPeriod the longest wait between attempts
     */
    public Default(int maxAttempts, Duration period, Duration maxPeriod) {
      if (maxAttempts < 1) {
        throw new IllegalArgumentException("maxAttempts must be at least 1: " + maxAttempts);
      }
      this.maxAttempts = maxAttempts;
      this.period = period;
      this.maxPeriod = maxPeriod;
    }

    @Override
    public void continueOrPropagate(GitException error) {
      if (!error.isNetwork() || attempt >= maxAttempts || Thread.currentThread().isInterrupted()) {
        throw error;
      }
      Duration wait = period.multipliedBy(1L << Math.min(attempt - 1, 30));
      attempt++;
      try {
        Thread.sleep(wait.compareTo(maxPeriod) > 0 ? maxPeriod : wait);
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
        throw error;
      }
    }

    @Override
    public Retryer clone() {
      return new Default(maxAttempts, period, maxPeriod);
    }
  }
}
