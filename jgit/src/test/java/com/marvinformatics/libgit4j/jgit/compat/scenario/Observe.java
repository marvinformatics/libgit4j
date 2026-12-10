package com.marvinformatics.libgit4j.jgit.compat.scenario;

import java.util.concurrent.Callable;

/// Scenario classes run inside the reference JGit class loader, so they may only use the JDK and
/// `org.eclipse.jgit` types, and must return JDK values that compare equal across loaders.
final class Observe {

  private Observe() {}

  static Object attempt(Callable<?> action) {
    try {
      return action.call();
    } catch (Exception e) {
      return "throws " + e.getClass().getName();
    }
  }
}
