package com.marvinformatics.libgit4j;

import java.time.Duration;
import java.util.Objects;

/**
 * Decides whether a failed {@link CloneBuilder#clone}, {@link Remote#fetch} or {@link
 * Submodule#update} runs again, like Feign's {@code Retryer}: each operation works on its own {@link
 * #clone()}, which may count retries. The library makes retries safe: a retried clone empties the
 * target first, and a retried submodule update removes what the failed attempt created in the
 * submodule's path and in {@code .git/modules/<path>}. An operation that fails for good cleans up
 * the same way.
 */
public interface Retryer extends Cloneable {

  /** Never retries, like git's default {@code http.maxRetries=0}; the default. */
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
   * Returns, after any back-off, to run the operation again, or throws {@code error} to give up.
   * Another exception thrown instead gets {@code error} added as suppressed.
   */
  void continueOrPropagate(GitException error);

  /** A fresh instance for one operation, or {@code this} if it keeps no state. */
  Retryer clone();

  /**
   * Retries {@linkplain GitException#isTransientNetworkFailure() transient network failures} with the
   * meaning of git's {@code http.maxRetries}, {@code http.retryAfter} and {@code http.maxRetryTime}:
   * the wait starts at {@code retryAfter} and doubles, capped at {@code maxRetryTime}. It gives up at
   * once on any other failure and when the thread is interrupted, keeping the interrupt status.
   */
  final class Default implements Retryer {
    private final int maxRetries;
    private final Duration retryAfter;
    private final Duration maxRetryTime;
    private int retries;

    /** Retries twice, waiting 1 second and then 2 seconds; at most 10 seconds between attempts. */
    public Default() {
      this(2, Duration.ofSeconds(1), Duration.ofSeconds(10));
    }

    /**
     * @throws IllegalArgumentException if any argument is negative
     * @throws NullPointerException if a duration is {@code null}
     */
    public Default(int maxRetries, Duration retryAfter, Duration maxRetryTime) {
      if (maxRetries < 0) {
        throw new IllegalArgumentException("maxRetries must not be negative: " + maxRetries);
      }
      this.maxRetries = maxRetries;
      this.retryAfter = requireNotNegative(retryAfter, "retryAfter");
      this.maxRetryTime = requireNotNegative(maxRetryTime, "maxRetryTime");
    }

    private static Duration requireNotNegative(Duration duration, String name) {
      Objects.requireNonNull(duration, name);
      if (duration.isNegative()) {
        throw new IllegalArgumentException(name + " must not be negative: " + duration);
      }
      return duration;
    }

    private Duration waitBeforeRetry() {
      Duration wait = retryAfter;
      for (int doubled = 0; doubled < retries; doubled++) {
        if (wait.compareTo(maxRetryTime.dividedBy(2)) > 0) {
          return maxRetryTime;
        }
        wait = wait.multipliedBy(2);
      }
      return wait.compareTo(maxRetryTime) > 0 ? maxRetryTime : wait;
    }

    @Override
    public void continueOrPropagate(GitException error) {
      if (!error.isTransientNetworkFailure()
          || retries >= maxRetries
          || Thread.currentThread().isInterrupted()) {
        throw error;
      }
      Duration wait = waitBeforeRetry();
      retries++;
      try {
        Thread.sleep(wait);
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
        throw error;
      }
    }

    @Override
    public Retryer clone() {
      return new Default(maxRetries, retryAfter, maxRetryTime);
    }
  }
}
