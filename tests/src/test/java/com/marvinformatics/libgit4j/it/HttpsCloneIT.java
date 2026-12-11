package com.marvinformatics.libgit4j.it;

import static org.assertj.core.api.Assertions.assertThat;

import com.marvinformatics.libgit4j.GitObject;
import com.marvinformatics.libgit4j.ObjectFormat;
import com.marvinformatics.libgit4j.Repository;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

/**
 * Clones over HTTPS from a local server whose certificate a test CA signed, so libgit2's TLS stack
 * verifies a real chain against the certificate authorities the platform trusts. Each clone runs in a
 * fresh JVM, because libgit2 reads its trusted certificates once, when it starts.
 *
 * <p>How the trusted clone trusts the CA:
 *
 * <ul>
 *   <li>Linux: through {@code SSL_CERT_FILE};
 *   <li>macOS and Windows: only when {@code LIBGIT4J_IT_TRUSTED_CA_DIR} names a CA that {@code
 *       .github/scripts/trust-test-ca.sh} put in the machine's trust store, which CI does; otherwise
 *       that test is skipped.
 * </ul>
 */
class HttpsCloneIT {

  private static final Optional<Path> TRUSTED_CA_DIR = pathFromEnvironment("LIBGIT4J_IT_TRUSTED_CA_DIR");

  @TempDir static Path root;
  @TempDir Path target;

  private static Fixture fixture;

  @BeforeAll
  static void createFixture() throws IOException {
    fixture = new Fixture(root);
  }

  @AfterAll
  static void stopGitHttpBackend() {
    fixture.close();
  }

  @Test
  void clonesOverHttpsTrustingTheTestCertificateAuthority() throws Exception {
    Path tls = Files.createDirectories(root.resolve("trusted"));
    if (!OS.LINUX.isCurrentOs()) {
      Assumptions.assumeTrue(
          TRUSTED_CA_DIR.isPresent(), "set LIBGIT4J_IT_TRUSTED_CA_DIR to a CA this machine trusts");
      assertClonesAndPrintsTheTip(cloneInFreshJvm(TestCertificateAuthority.reuse(TRUSTED_CA_DIR.get(), tls)));
      return;
    }
    TestCertificateAuthority authority = TestCertificateAuthority.create(tls);
    ProcessBuilder clone = cloneInFreshJvm(authority);
    clone.environment().put("SSL_CERT_FILE", authority.certificatePem().toString());
    assertClonesAndPrintsTheTip(clone);
  }

  @Test
  void rejectsAServerSignedByAnUntrustedAuthority() throws Exception {
    TestCertificateAuthority untrusted =
        TestCertificateAuthority.create(Files.createDirectories(root.resolve("untrusted")));
    ProcessBuilder clone = cloneInFreshJvm(untrusted);
    clone.environment().remove("SSL_CERT_FILE");

    Process process = clone.start();
    String output = new String(process.getInputStream().readAllBytes());

    assertThat(process.waitFor()).as(output).isNotZero();
    assertThat(output).contains("[CERTIFICATE/");
  }

  private static void assertClonesAndPrintsTheTip(ProcessBuilder clone) throws Exception {
    Process process = clone.start();
    List<String> output = new String(process.getInputStream().readAllBytes()).lines().toList();

    assertThat(process.waitFor()).as(String.join("\n", output)).isZero();
    assertThat(output).contains("HEAD " + fixture.history(ObjectFormat.SHA1).tip());
  }

  private ProcessBuilder cloneInFreshJvm(TestCertificateAuthority authority) throws IOException {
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

  private static Optional<Path> pathFromEnvironment(String name) {
    return Optional.ofNullable(System.getenv(name)).filter(value -> !value.isBlank()).map(Path::of);
  }

  /** Clones the URL into the directory given as arguments and prints the id of its HEAD commit. */
  public static final class CloneAndPrintHead {
    public static void main(String[] arguments) {
      IsolatedGitConfig.isolate();
      try (Repository repository = Repository.clone(arguments[0], Path.of(arguments[1]));
          GitObject head = repository.revParse("HEAD^{commit}")) {
        System.out.println("HEAD " + head.id());
      }
    }
  }
}
