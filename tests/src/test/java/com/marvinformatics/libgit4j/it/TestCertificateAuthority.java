package com.marvinformatics.libgit4j.it;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.util.ArrayList;
import java.util.List;
import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;

/**
 * An ECDSA P-256 certificate authority made with {@code keytool}, and a server certificate it signs
 * for {@code 127.0.0.1}, so HTTPS tests need no public server. The CA is either new, or the one
 * {@code .github/scripts/trust-test-ca.sh} made and trusted on a CI runner.
 */
final class TestCertificateAuthority {

  private static final String STORE_PASSWORD = "test-only";

  private final Path caKeyStore;
  private final Path caPem;
  private final Path serverKeyStore;

  private TestCertificateAuthority(Path caDirectory, Path serverDirectory) {
    caKeyStore = caDirectory.resolve("ca.p12");
    caPem = caDirectory.resolve("ca.pem");
    serverKeyStore = serverDirectory.resolve("server.p12");
  }

  static TestCertificateAuthority create(Path directory) {
    TestCertificateAuthority authority = new TestCertificateAuthority(directory, directory);
    keytool("-genkeypair", "-alias", "ca", "-keyalg", "EC", "-groupname", "secp256r1",
        "-dname", "CN=libgit4j test CA", "-ext", "bc:c", "-validity", "2", "-keystore", authority.caKeyStore.toString());
    keytool("-exportcert", "-alias", "ca", "-rfc", "-keystore", authority.caKeyStore.toString(),
        "-file", authority.caPem.toString());
    authority.signServerCertificate(directory);
    return authority;
  }

  static TestCertificateAuthority reuse(Path caDirectory, Path serverDirectory) {
    TestCertificateAuthority authority = new TestCertificateAuthority(caDirectory, serverDirectory);
    authority.signServerCertificate(serverDirectory);
    return authority;
  }

  private void signServerCertificate(Path serverDirectory) {
    Path request = serverDirectory.resolve("server.csr");
    Path certificate = serverDirectory.resolve("server.pem");
    keytool("-genkeypair", "-alias", "server", "-keyalg", "EC", "-groupname", "secp256r1",
        "-dname", "CN=127.0.0.1", "-validity", "2", "-keystore", serverKeyStore.toString());
    keytool("-certreq", "-alias", "server", "-keystore", serverKeyStore.toString(), "-file", request.toString());
    keytool("-gencert", "-alias", "ca", "-keystore", caKeyStore.toString(), "-infile", request.toString(),
        "-outfile", certificate.toString(), "-rfc", "-validity", "2", "-ext", "SAN=ip:127.0.0.1",
        "-ext", "EKU=serverAuth");
    keytool("-importcert", "-alias", "ca", "-noprompt", "-keystore", serverKeyStore.toString(),
        "-file", caPem.toString());
    keytool("-importcert", "-alias", "server", "-keystore", serverKeyStore.toString(),
        "-file", certificate.toString());
  }

  Path certificatePem() {
    return caPem;
  }

  SSLContext serverContext() {
    try (InputStream in = Files.newInputStream(serverKeyStore)) {
      KeyStore keyStore = KeyStore.getInstance("PKCS12");
      keyStore.load(in, STORE_PASSWORD.toCharArray());
      KeyManagerFactory keys = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
      keys.init(keyStore, STORE_PASSWORD.toCharArray());
      SSLContext context = SSLContext.getInstance("TLS");
      context.init(keys.getKeyManagers(), null, null);
      return context;
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    } catch (GeneralSecurityException e) {
      throw new IllegalStateException(e);
    }
  }

  private static void keytool(String... arguments) {
    List<String> command = new ArrayList<>();
    command.add(Path.of(System.getProperty("java.home"), "bin", "keytool").toString());
    command.addAll(List.of(arguments));
    command.addAll(List.of("-storetype", "PKCS12", "-storepass", STORE_PASSWORD));
    try {
      Process process = new ProcessBuilder(command).redirectErrorStream(true).start();
      String output = new String(process.getInputStream().readAllBytes());
      if (process.waitFor() != 0) {
        throw new IllegalStateException("keytool " + arguments[0] + " failed: " + output);
      }
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException(e);
    }
  }
}
