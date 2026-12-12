package com.marvinformatics.libgit4j;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Checks that {@link SshKeygenSigner} reports why {@code ssh-keygen} failed, even when it exits before reading. */
class SshKeygenSignerTest {

  @TempDir Path directory;

  @Test
  void reportsTheErrorOfAnSshKeygenThatExitsBeforeReadingTheContent() {
    Path missing = directory.resolve("missing-key");
    SshKeygenSigner signer = new SshKeygenSigner(missing);

    assertThatThrownBy(() -> signer.sign("x".repeat(4 << 20)))
        .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.errorClass()).isEqualTo(ErrorClass.SSH))
        .hasMessageMatching("(?s)ssh-keygen -Y sign .* failed: .*missing-key.*");
  }
}
