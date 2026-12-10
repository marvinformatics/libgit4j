package com.marvinformatics.libgit4j;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;

/**
 * Finds the host's trusted certificate authorities for the bundled Linux libgit2.
 *
 * <p>Its OpenSSL is linked statically and looks only in {@code /etc/ssl}, which on some
 * distributions, such as RHEL 8 and its rebuilds, holds neither {@code cert.pem} nor hashed
 * certificates. There the distribution's own bundle is added, so HTTPS works without configuration.
 */
final class CertificateAuthorities {

  static final Path OPENSSL_DEFAULT_BUNDLE = Path.of("/etc/ssl/cert.pem");

  static final List<Path> KNOWN_BUNDLES =
      List.of(
          Path.of("/etc/ssl/certs/ca-certificates.crt"),
          Path.of("/etc/pki/ca-trust/extracted/pem/tls-ca-bundle.pem"),
          Path.of("/etc/pki/tls/certs/ca-bundle.crt"),
          Path.of("/etc/ssl/ca-bundle.pem"),
          Path.of("/etc/pki/tls/cacert.pem"));

  private CertificateAuthorities() {}

  static Optional<Path> bundleToAdd() {
    return bundleToAdd(System.getProperty("os.name"), System.getenv(), path -> path.toFile().isFile());
  }

  static Optional<Path> bundleToAdd(String osName, Map<String, String> env, Predicate<Path> isFile) {
    if (!osName.startsWith("Linux") || env.containsKey("SSL_CERT_FILE") || isFile.test(OPENSSL_DEFAULT_BUNDLE)) {
      return Optional.empty();
    }
    return KNOWN_BUNDLES.stream().filter(isFile).findFirst();
  }
}
