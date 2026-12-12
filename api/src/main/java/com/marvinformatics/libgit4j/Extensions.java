package com.marvinformatics.libgit4j;

import java.io.IOException;
import java.util.List;
import java.util.ServiceConfigurationError;
import java.util.ServiceLoader;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Supplier;

/**
 * The {@link Extension}s started in this process, found by {@link ServiceLoader} or registered.
 * Discovery is fail-closed: if a discovered extension cannot start, every libgit4j call throws its
 * failure, recorded once, rather than run without it.
 */
final class Extensions {

  private static final List<Extension> STARTED = new CopyOnWriteArrayList<>();
  private static final Discovery DISCOVERY = new Discovery(Extensions::onTheApisClassLoader);

  private Extensions() {}

  static ServiceLoader<Extension> onTheApisClassLoader() {
    return ServiceLoader.load(Extension.class, Extension.class.getClassLoader());
  }

  /**
   * Starts the discovered extensions the first time; false while an extension's own {@code start()}
   * runs on this thread, so its calls into libgit4j do not start discovery again.
   *
   * @throws IllegalStateException naming the extension that failed to start, now or on an earlier call
   */
  static boolean startDiscovered() {
    return DISCOVERY.run();
  }

  static synchronized void start(Extension extension) {
    if (STARTED.stream().noneMatch(started -> started.getClass() == extension.getClass())) {
      try {
        extension.start();
      } catch (RuntimeException | Error e) {
        throw new IllegalStateException(
            "libgit4j extension " + extension.getClass().getName() + " failed to start: " + e.getClass().getName(),
            e);
      }
      STARTED.add(extension);
    }
  }

  static void beforePush(PushContext push) throws IOException {
    for (Extension extension : STARTED) {
      extension.beforePush(push);
    }
  }

  /** Runs discovery once, records its failure, and rethrows it on every later run. */
  static final class Discovery {
    private final Supplier<Iterable<Extension>> extensions;
    private final ThreadLocal<Boolean> running = new ThreadLocal<>();
    private volatile boolean done;
    private volatile IllegalStateException failure;

    Discovery(Supplier<Iterable<Extension>> extensions) {
      this.extensions = extensions;
    }

    boolean run() {
      if (done) {
        return true;
      }
      if (running.get() != null) {
        return false;
      }
      synchronized (this) {
        rethrowFailure();
        if (!done) {
          running.set(Boolean.TRUE);
          try {
            for (Extension extension : extensions.get()) {
              start(extension);
            }
            done = true;
          } catch (IllegalStateException e) {
            failure = e;
            throw e;
          } catch (ServiceConfigurationError e) {
            failure = new IllegalStateException("libgit4j cannot load an extension: " + e.getMessage(), e);
            throw failure;
          } finally {
            running.remove();
          }
        }
      }
      return true;
    }

    private void rethrowFailure() {
      IllegalStateException first = failure;
      if (first != null) {
        throw new IllegalStateException(first.getMessage(), first.getCause());
      }
    }
  }
}
