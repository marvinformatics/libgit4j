package com.marvinformatics.libgit4j;

/** Runs clean-up after a failure without letting a second failure hide the first. */
final class Failures {

  private Failures() {}

  static void cleanUpAfter(Throwable failure, Runnable cleanup) {
    try {
      cleanup.run();
    } catch (RuntimeException cleanupFailure) {
      if (cleanupFailure != failure) {
        failure.addSuppressed(cleanupFailure);
      }
    }
  }
}
