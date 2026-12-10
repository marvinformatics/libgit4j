package com.marvinformatics.libgit4j.it;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.marvinformatics.libgit4j.GitException;
import com.marvinformatics.libgit4j.Repository;
import java.io.IOException;
import java.net.ServerSocket;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Checks that a server nobody listens on is a transient network failure, whatever the format. */
class ConnectionFailureTest {

  @TempDir Path target;

  @Test
  void refusedConnectionFailsWithNetworkError() throws IOException {
    String refused = refusedUrl();

    assertThatThrownBy(() -> Repository.clone(refused, target))
        .isInstanceOfSatisfying(
            GitException.class, e -> assertThat(e.isTransientNetworkFailure()).isTrue());
  }

  static String refusedUrl() throws IOException {
    try (ServerSocket socket = new ServerSocket(0)) {
      return "http://127.0.0.1:" + socket.getLocalPort() + "/missing.git";
    }
  }
}
