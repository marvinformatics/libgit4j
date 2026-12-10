package com.marvinformatics.libgit4j.it;

import static org.assertj.core.api.Assertions.assertThat;

import com.marvinformatics.libgit4j.ObjectFormat;
import com.marvinformatics.libgit4j.Repository;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Clones a public repository over HTTPS, so each platform's TLS stack verifies a real server
 * certificate against the host's trusted certificate authorities.
 */
class HttpsCloneIT {

  @TempDir Path target;

  @Test
  void clonesOverHttpsTrustingTheHostsCertificateAuthorities() {
    try (Repository repository = Repository.clone("https://github.com/libgit2/TestGitRepository.git", target)) {
      assertThat(repository.objectFormat()).isEqualTo(ObjectFormat.SHA1);
      assertThat(repository.head().name()).isEqualTo("refs/heads/master");
    }
  }
}
