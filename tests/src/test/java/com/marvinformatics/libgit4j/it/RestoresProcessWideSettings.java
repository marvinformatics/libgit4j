package com.marvinformatics.libgit4j.it;

import com.marvinformatics.libgit4j.Libgit4j;
import org.junit.jupiter.api.extension.AfterEachCallback;
import org.junit.jupiter.api.extension.ExtensionContext;

/**
 * Puts the server timeouts and the isolated config search paths back after a test that changes
 * them, so the tests running after it see the same process-wide settings as before.
 */
final class RestoresProcessWideSettings implements AfterEachCallback {

  static final String LOCK = "libgit4j.process-wide-settings";

  @Override
  public void afterEach(ExtensionContext context) {
    Libgit4j.setServerConnectTimeout(Libgit4j.DEFAULT_SERVER_CONNECT_TIMEOUT);
    Libgit4j.setServerTimeout(Libgit4j.DEFAULT_SERVER_TIMEOUT);
    IsolatedGitConfig.isolate();
  }
}
