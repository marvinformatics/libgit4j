package com.marvinformatics.libgit4j;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Checks which certificate bundle, if any, is added for the bundled Linux libgit2. */
class CertificateAuthoritiesTest {

  private static final Path RHEL_BUNDLE = Path.of("/etc/pki/ca-trust/extracted/pem/tls-ca-bundle.pem");

  @Test
  void addsTheDistributionBundleWhenOpenSslsDefaultIsMissing() {
    Set<Path> files = Set.of(RHEL_BUNDLE, Path.of("/etc/pki/tls/certs/ca-bundle.crt"));

    assertThat(CertificateAuthorities.bundleToAdd("Linux", Map.of(), files::contains)).contains(RHEL_BUNDLE);
  }

  @Test
  void addsNothingWhenOpenSslsDefaultExists() {
    Set<Path> files = Set.of(CertificateAuthorities.OPENSSL_DEFAULT_BUNDLE, RHEL_BUNDLE);

    assertThat(CertificateAuthorities.bundleToAdd("Linux", Map.of(), files::contains)).isEmpty();
  }

  @Test
  void addsNothingWhenSslCertFileIsSet() {
    assertThat(CertificateAuthorities.bundleToAdd("Linux", Map.of("SSL_CERT_FILE", "/ca.pem"), Set.of(RHEL_BUNDLE)::contains))
        .isEmpty();
  }

  @Test
  void addsNothingOutsideLinux() {
    assertThat(CertificateAuthorities.bundleToAdd("Mac OS X", Map.of(), Set.of(RHEL_BUNDLE)::contains)).isEmpty();
  }
}
