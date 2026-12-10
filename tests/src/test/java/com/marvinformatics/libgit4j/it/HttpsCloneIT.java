package com.marvinformatics.libgit4j.it;

import static org.assertj.core.api.Assertions.assertThat;

import com.marvinformatics.libgit4j.GitObject;
import com.marvinformatics.libgit4j.ObjectFormat;
import com.marvinformatics.libgit4j.Repository;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

/**
 * Clones over HTTPS from a local server whose certificate a throwaway test CA signed, so the bundled
 * OpenSSL verifies a real chain against the certificate authorities it trusts.
 *
 * <p>libgit2 reads its trusted certificates once, when it starts, so the clone runs in a fresh JVM.
 * By default that JVM trusts the test CA through {@code SSL_CERT_FILE}. When {@code
 * LIBGIT4J_IT_SYSTEM_CA_BUNDLE} names the host's certificate bundle, as on the AlmaLinux 8 CI row,
 * the test CA is appended to that bundle instead, so the trust comes from the bundle libgit4j finds
 * on its own.
 */
@EnabledOnOs(OS.LINUX)
class HttpsCloneIT {

  private static final String SYSTEM_CA_BUNDLE =
      Optional.ofNullable(System.getenv("LIBGIT4J_IT_SYSTEM_CA_BUNDLE")).filter(s -> !s.isBlank()).orElse(null);

  @TempDir static Path root;
  @TempDir Path target;

  private static Fixture fixture;
  private static TestCertificateAuthority authority;

  @BeforeAll
  static void createFixtureAndCertificateAuthority() throws IOException {
    fixture = new Fixture(root);
    authority = new TestCertificateAuthority(Files.createDirectories(root.resolve("tls")));
  }

  @AfterAll
  static void stopGitHttpBackend() {
    fixture.close();
  }

  @Test
  void clonesOverHttpsTrustingTheTestCertificateAuthority() throws Exception {
    ProcessBuilder clone = cloneInFreshJvm();
    if (SYSTEM_CA_BUNDLE == null) {
      clone.environment().put("SSL_CERT_FILE", authority.certificatePem().toString());
      assertClonesAndPrintsTheTip(clone);
      return;
    }
    clone.environment().remove("SSL_CERT_FILE");
    Path bundle = Path.of(SYSTEM_CA_BUNDLE);
    byte[] originalBundle = Files.readAllBytes(bundle);
    try {
      Files.write(bundle, Files.readAllBytes(authority.certificatePem()), StandardOpenOption.APPEND);
      assertClonesAndPrintsTheTip(clone);
    } finally {
      Files.write(bundle, originalBundle);
    }
  }

  private static void assertClonesAndPrintsTheTip(ProcessBuilder clone) throws Exception {
    Process process = clone.start();
    List<String> output = new String(process.getInputStream().readAllBytes()).lines().toList();

    assertThat(process.waitFor()).as(String.join("\n", output)).isZero();
    assertThat(output).contains("HEAD " + fixture.history(ObjectFormat.SHA1).tip());
  }

  @Test
  void rejectsAServerSignedByAnUntrustedAuthority() throws Exception {
    Assumptions.assumeTrue(SYSTEM_CA_BUNDLE == null, "the test CA is in the system bundle");
    ProcessBuilder clone = cloneInFreshJvm();
    clone.environment().put("SSL_CERT_FILE", Files.createFile(root.resolve("empty.pem")).toString());

    Process process = clone.start();
    String output = new String(process.getInputStream().readAllBytes());

    assertThat(process.waitFor()).isNotZero();
    assertThat(output).contains("[CERTIFICATE/SSL]");
  }

  private ProcessBuilder cloneInFreshJvm() throws IOException {
    String url =
        fixture.server().httpsUrl(authority.serverContext(), Fixture.permissiveRepositoryName(ObjectFormat.SHA1));
    return new ProcessBuilder(
            Path.of(System.getProperty("java.home"), "bin", "java").toString(),
            "--enable-native-access=ALL-UNNAMED",
            "-cp",
            System.getProperty("java.class.path"),
            CloneAndPrintHead.class.getName(),
            url,
            target.toString())
        .redirectErrorStream(true);
  }

  /** Clones the URL into the directory given as arguments and prints the id of its HEAD commit. */
  public static final class CloneAndPrintHead {
    public static void main(String[] arguments) {
      try (Repository repository = Repository.clone(arguments[0], Path.of(arguments[1]));
          GitObject head = repository.revParse("HEAD^{commit}")) {
        System.out.println("HEAD " + head.id());
      }
    }
  }
}
