package com.marvinformatics.libgit4j;

import java.time.Duration;
import java.util.Objects;

/**
 * Decides whether a failed network operation runs again. Modelled on Feign's {@code Retryer}: each
 * operation works on its own {@link #clone()}, so implementations may keep per-operation state such as
 * the retry count.
 *
 * <p>Applies to {@link CloneBuilder#clone}, {@link Remote#fetch} and {@link Submodule#update}. The
 * library makes a retry safe: a retried clone first empties the target directory, and a retried
 * submodule update first removes what the failed attempt cloned. Set it with {@link
 * FetchOptions#retryer}.
 */
public interface Retryer extends Cloneable {

  /** Never retries, like git's default {@code http.maxRetries=0}. The default retryer. */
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
   *
   * @param error the failure of the attempt that just ran
   * @throws RuntimeException {@code error} itself or another exception, to stop retrying; another
   *     exception gets {@code error} added as suppressed
   */
  void continueOrPropagate(GitException error);

  /**
   * Returns a fresh instance for one operation.
   *
   * @return a retryer with no retries counted yet, or {@code this} if it keeps no state
   */
  Retryer clone();

  /**
   * Retries {@linkplain GitException#isTransientNetworkFailure() transient network failures}, with
   * git's {@code http.maxRetries}, {@code http.retryAfter} and {@code http.maxRetryTime} settings. The
   * wait starts at {@code retryAfter} and doubles after each retry, but never goes above {@code
   * maxRetryTime}. It stops after {@code maxRetries} retries. It stops at once on any other failure.
   * It also stops if the thread is interrupted, before or while waiting; the interrupt status is
   * kept.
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
     * Creates a retryer with git's retry settings.
     *
     * @param maxRetries how many times to retry after the first attempt, like {@code
     *     http.maxRetries}; {@code 0} never retries
     * @param retryAfter the wait before the first retry, like {@code http.retryAfter}; doubles for
     *     each later retry; {@link Duration#ZERO} retries at once
     * @param maxRetryTime the longest wait before a single retry, like {@code http.maxRetryTime}
     * @throws IllegalArgumentException if {@code maxRetries}, {@code retryAfter} or {@code
     *     maxRetryTime} is negative
     * @throws NullPointerException if {@code retryAfter} or {@code maxRetryTime} is {@code null}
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

    /**
     * Sleeps and returns if {@code error} is a transient network failure, retries are left and the
     * thread is not interrupted; otherwise throws {@code error}.
     *
     * @param error the failure of the attempt that just ran
     * @throws GitException {@code error}, to stop retrying
     */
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

    /**
     * Returns a retryer with the same settings and no retries counted.
     *
     * @return a new {@code Default}
     */
    @Override
    public Retryer clone() {
      return new Default(maxRetries, retryAfter, maxRetryTime);
    }
  }
}
