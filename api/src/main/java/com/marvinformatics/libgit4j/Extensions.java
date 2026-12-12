package com.marvinformatics.libgit4j;

import java.io.IOException;
import java.util.List;
import java.util.ServiceLoader;
import java.util.concurrent.CopyOnWriteArrayList;

/** The {@link Extension}s started in this process, found by {@link ServiceLoader} or registered. */
final class Extensions {

  private static final List<Extension> STARTED = new CopyOnWriteArrayList<>();

  private Extensions() {}

  static void startDiscovered() {
    for (Extension extension : ServiceLoader.load(Extension.class)) {
      start(extension);
    }
  }

  static synchronized void start(Extension extension) {
    if (STARTED.stream().noneMatch(started -> started.getClass() == extension.getClass())) {
      extension.start();
      STARTED.add(extension);
    }
  }

  static void beforePush(PushContext push) throws IOException {
    for (Extension extension : STARTED) {
      extension.beforePush(push);
    }
  }
}
