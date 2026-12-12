package com.marvinformatics.libgit4j;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.net.URL;
import java.util.Enumeration;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

/** Starts extensions once, names the one that fails, and keeps discovery fail-closed. */
class ExtensionsTest {

  @Test
  void anExtensionThatFailsToStartIsNamedWithItsCause() {
    IllegalArgumentException broken = new IllegalArgumentException("broken");

    assertThatThrownBy(() -> Extensions.start(new Failing(broken)))
        .isInstanceOf(IllegalStateException.class)
        .hasMessage(
            "libgit4j extension " + Failing.class.getName() + " failed to start: java.lang.IllegalArgumentException")
        .hasCause(broken);
  }

  @Test
  void aFailedDiscoveryIsRecordedAndRethrownWithoutLoadingAgain() {
    IllegalArgumentException broken = new IllegalArgumentException("broken");
    AtomicInteger loads = new AtomicInteger();
    Extensions.Discovery discovery =
        new Extensions.Discovery(
            () -> {
              loads.incrementAndGet();
              return List.of(new Failing(broken));
            });

    for (int call = 0; call < 2; call++) {
      assertThatThrownBy(discovery::run)
          .isInstanceOf(IllegalStateException.class)
          .hasMessageContaining(Failing.class.getName())
          .hasCause(broken);
    }
    assertThat(loads).hasValue(1);
  }

  @Test
  void anExtensionsOwnCallsDuringStartDoNotDiscoverAgain() {
    AtomicBoolean nestedRun = new AtomicBoolean(true);
    Extensions.Discovery[] discovery = new Extensions.Discovery[1];
    discovery[0] =
        new Extensions.Discovery(
            () ->
                List.of(
                    new Extension() {
                      @Override
                      public void start() {
                        nestedRun.set(discovery[0].run());
                      }
                    }));

    assertThat(discovery[0].run()).isTrue();
    assertThat(nestedRun).isFalse();
    assertThat(discovery[0].run()).isTrue();
  }

  @Test
  void discoveryNeverAsksTheThreadsContextClassLoader() {
    AtomicInteger contextLookups = new AtomicInteger();
    ClassLoader recording =
        new ClassLoader(null) {
          @Override
          public Enumeration<URL> getResources(String name) throws IOException {
            contextLookups.incrementAndGet();
            return super.getResources(name);
          }

          @Override
          protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
            contextLookups.incrementAndGet();
            return super.loadClass(name, resolve);
          }
        };
    Thread thread = Thread.currentThread();
    ClassLoader original = thread.getContextClassLoader();
    thread.setContextClassLoader(recording);
    try {
      Extensions.onTheApisClassLoader().stream().forEach(provider -> provider.type());
    } finally {
      thread.setContextClassLoader(original);
    }

    assertThat(contextLookups).hasValue(0);
  }

  private static final class Failing implements Extension {
    private final RuntimeException failure;

    Failing(RuntimeException failure) {
      this.failure = failure;
    }

    @Override
    public void start() {
      throw failure;
    }
  }
}
