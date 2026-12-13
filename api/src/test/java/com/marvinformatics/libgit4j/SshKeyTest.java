package com.marvinformatics.libgit4j;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPairGenerator;
import java.security.spec.ECGenParameterSpec;
import java.util.Arrays;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Checks the SSH keys tried when none is given, leaving out key files that need a passphrase or
 * that libssh2 cannot read, and that keys and host keys never show secrets or mutable state.
 */
class SshKeyTest {

  private static final Path HOME = Path.of("home");
  private static final Path ED25519 = HOME.resolve(".ssh").resolve("id_ed25519");
  private static final Path ECDSA = HOME.resolve(".ssh").resolve("id_ecdsa");
  private static final Path RSA = HOME.resolve(".ssh").resolve("id_rsa");
  private static final String P256 = "2a8648ce3d030107";
  private static final String SECP256K1 = "2b8104000a";

  @Test
  void triesTheAgentThenEd25519ThenEcdsaButNeverRsa() {
    List<SshKey> keys = defaultKeys(
        "Linux", Map.of("SSH_AUTH_SOCK", "/run/agent"), Optional.of(HOME), Set.of(ED25519, ECDSA, RSA));

    assertThat(keys).extracting(SshKey::toString).containsExactly(
        "the ssh-agent's keys", "the key file " + ED25519, "the key file " + ECDSA);
  }

  @Test
  void triesTheAgentOnWindowsWithoutASocketAndSkipsMissingFiles() {
    assertThat(defaultKeys("Windows 11", Map.of(), Optional.of(HOME), Set.of(ECDSA)))
        .extracting(SshKey::toString)
        .containsExactly("the ssh-agent's keys", "the key file " + ECDSA);
    assertThat(defaultKeys("Mac OS X", Map.of(), Optional.of(HOME), Set.of(RSA))).isEmpty();
  }

  @Test
  void triesOnlyTheAgentWithoutAHomeDirectory() {
    assertThat(defaultKeys("Windows 11", Map.of(), Optional.empty(), Set.of(ECDSA)))
        .extracting(SshKey::toString)
        .containsExactly("the ssh-agent's keys");
  }

  @Test
  void leavesOutDefaultKeyFilesThatNeedAPassphraseOrCannotBeRead() {
    Map<Path, SshKey.KeyFile> files = Map.of(
        ED25519, SshKey.KeyFile.NEEDS_PASSPHRASE, ECDSA, SshKey.KeyFile.UNUSABLE);

    RemoteCallbacks.DefaultSshKeys defaults =
        RemoteCallbacks.defaultSshKeys("Linux", Map.of(), Optional.of(HOME), files::containsKey, files::get);

    assertThat(defaults.keys()).isEmpty();
    assertThat(defaults.skipped()).containsExactly(
        ED25519 + " needs a passphrase", ECDSA + " is not a private key libssh2 can read");
  }

  @Test
  void tellsUsableKeyFilesFromEncryptedAndUnreadableOnes(@TempDir Path directory) throws IOException {
    Path encryptedOpenSsh = write(directory, "encrypted", openSshKey("aes256-ctr", "bcrypt", "ssh-ed25519"));
    Path plainOpenSsh = write(directory, "plain", openSshKey("none", "none", "ssh-ed25519"));
    Path securityKey = write(directory, "sk", openSshKey("none", "none", "sk-ssh-ed25519@openssh.com"));
    Path encryptedSecurityKey =
        write(directory, "sk-encrypted", openSshKey("aes256-ctr", "bcrypt", "sk-ssh-ed25519@openssh.com"));
    Path plainPem = write(directory, "plain-pem", sec1(P256));
    Path otherCurvePem = write(directory, "secp256k1-pem", sec1(SECP256K1));
    Path stubPem =
        write(directory, "stub-pem", "-----BEGIN EC PRIVATE KEY-----\nAAAA\n-----END EC PRIVATE KEY-----\n");
    Path encryptedPem = write(directory, "pem", "-----BEGIN EC PRIVATE KEY-----\nProc-Type: 4,ENCRYPTED\n"
        + "DEK-Info: AES-128-CBC,00\n\nAAAA\n-----END EC PRIVATE KEY-----\n");
    Path encryptedPkcs8 = write(directory, "pkcs8", "-----BEGIN ENCRYPTED PRIVATE KEY-----\nAAAA\n"
        + "-----END ENCRYPTED PRIVATE KEY-----\n");
    Path garbage = write(
        directory, "garbage", "-----BEGIN OPENSSH PRIVATE KEY-----\n!!\n-----END OPENSSH PRIVATE KEY-----\n");

    assertThat(SshKey.inspectFile(plainOpenSsh)).isEqualTo(SshKey.KeyFile.USABLE);
    assertThat(SshKey.inspectFile(plainPem)).isEqualTo(SshKey.KeyFile.USABLE);
    assertThat(SshKey.inspectFile(encryptedOpenSsh)).isEqualTo(SshKey.KeyFile.NEEDS_PASSPHRASE);
    assertThat(SshKey.inspectFile(encryptedPem)).isEqualTo(SshKey.KeyFile.NEEDS_PASSPHRASE);
    assertThat(SshKey.inspectFile(encryptedPkcs8)).isEqualTo(SshKey.KeyFile.NEEDS_PASSPHRASE);
    assertThat(SshKey.inspectFile(securityKey)).isEqualTo(SshKey.KeyFile.UNUSABLE);
    assertThat(SshKey.inspectFile(encryptedSecurityKey)).isEqualTo(SshKey.KeyFile.UNUSABLE);
    assertThat(SshKey.inspectFile(otherCurvePem)).isEqualTo(SshKey.KeyFile.UNUSABLE);
    assertThat(SshKey.inspectFile(stubPem)).isEqualTo(SshKey.KeyFile.UNUSABLE);
    assertThat(SshKey.inspectFile(garbage)).isEqualTo(SshKey.KeyFile.UNUSABLE);
    assertThat(SshKey.inspectFile(directory.resolve("missing"))).isEqualTo(SshKey.KeyFile.UNUSABLE);
  }

  @Test
  void tellsRsaKeysInEveryFormatFromOtherKeys(@TempDir Path directory) throws Exception {
    Path rsaOpenSsh = write(directory, "rsa-openssh", openSshKey("none", "none", "ssh-rsa"));
    Path encryptedRsaOpenSsh = write(directory, "rsa-openssh-encrypted", openSshKey("aes256-ctr", "bcrypt", "ssh-rsa"));
    Path rsaPem = write(directory, "rsa-pem", "-----BEGIN RSA PRIVATE KEY-----\nAAAA\n-----END RSA PRIVATE KEY-----\n");
    Path rsaPkcs8 = write(directory, "rsa-pkcs8", pkcs8(KeyPairGenerator.getInstance("RSA")));
    Path garbagePkcs8 =
        write(directory, "garbage-pkcs8", "-----BEGIN PRIVATE KEY-----\n!!\n-----END PRIVATE KEY-----\n");

    assertThat(SshKey.inspectFile(rsaOpenSsh)).isEqualTo(SshKey.KeyFile.RSA);
    assertThat(SshKey.inspectFile(encryptedRsaOpenSsh)).isEqualTo(SshKey.KeyFile.RSA);
    assertThat(SshKey.inspectFile(rsaPem)).isEqualTo(SshKey.KeyFile.RSA);
    assertThat(SshKey.inspectFile(rsaPkcs8)).isEqualTo(SshKey.KeyFile.RSA);
    assertThat(SshKey.inspectFile(garbagePkcs8)).isEqualTo(SshKey.KeyFile.UNUSABLE);
  }

  @Test
  void acceptsOnlyThePkcs8KeyTypesAndCurvesLibssh2SignsWith(@TempDir Path directory) throws Exception {
    for (String curve : List.of("secp256r1", "secp384r1", "secp521r1")) {
      KeyPairGenerator ec = KeyPairGenerator.getInstance("EC");
      ec.initialize(new ECGenParameterSpec(curve));
      assertThat(SshKey.inspectFile(write(directory, curve, pkcs8(ec)))).as(curve).isEqualTo(SshKey.KeyFile.USABLE);
    }
    Path ed25519 = write(directory, "ed25519", pkcs8(KeyPairGenerator.getInstance("Ed25519")));
    Path ed448 = write(directory, "ed448", pkcs8(KeyPairGenerator.getInstance("Ed448")));
    Path x25519 = write(directory, "x25519", pkcs8(KeyPairGenerator.getInstance("X25519")));

    assertThat(SshKey.inspectFile(ed25519)).isEqualTo(SshKey.KeyFile.UNUSABLE);
    assertThat(SshKey.inspectFile(ed448)).isEqualTo(SshKey.KeyFile.UNUSABLE);
    assertThat(SshKey.inspectFile(x25519)).isEqualTo(SshKey.KeyFile.UNUSABLE);
  }

  @Test
  void leavesOutAnRsaKeySavedUnderADefaultName() {
    Map<Path, SshKey.KeyFile> files = Map.of(ED25519, SshKey.KeyFile.RSA, ECDSA, SshKey.KeyFile.USABLE);

    RemoteCallbacks.DefaultSshKeys defaults =
        RemoteCallbacks.defaultSshKeys("Linux", Map.of(), Optional.of(HOME), files::containsKey, files::get);

    assertThat(defaults.keys()).extracting(SshKey::toString).containsExactly("the key file " + ECDSA);
    assertThat(defaults.skipped())
        .containsExactly(ED25519 + " is an RSA key, which is only used through FetchOptions.sshKey");
  }

  private static String sec1(String curveOid) {
    String oid = "06" + derLength(curveOid) + curveOid;
    String parameters = "a0" + derLength(oid) + oid;
    String ecPrivateKey = "020101" + "0420" + "00".repeat(32) + parameters;
    byte[] der = HexFormat.of().parseHex("30" + derLength(ecPrivateKey) + ecPrivateKey);
    return "-----BEGIN EC PRIVATE KEY-----\n" + Base64.getMimeEncoder().encodeToString(der)
        + "\n-----END EC PRIVATE KEY-----\n";
  }

  private static String derLength(String hexContent) {
    return "%02x".formatted(hexContent.length() / 2);
  }

  private static String pkcs8(KeyPairGenerator generator) {
    String body = Base64.getMimeEncoder().encodeToString(generator.generateKeyPair().getPrivate().getEncoded());
    return "-----BEGIN PRIVATE KEY-----\n" + body + "\n-----END PRIVATE KEY-----\n";
  }

  private static List<SshKey> defaultKeys(
      String osName, Map<String, String> env, Optional<Path> home, Set<Path> files) {
    return RemoteCallbacks.defaultSshKeys(osName, env, home, files::contains, file -> SshKey.KeyFile.USABLE).keys();
  }

  private static String openSshKey(String cipher, String kdf, String keyType) {
    ByteBuffer publicKey = ByteBuffer.allocate(64);
    putString(publicKey, keyType);
    ByteBuffer key = ByteBuffer.allocate(256);
    key.put("openssh-key-v1\0".getBytes(StandardCharsets.US_ASCII));
    putString(key, cipher);
    putString(key, kdf);
    putString(key, "");
    key.putInt(1);
    key.putInt(publicKey.position()).put(publicKey.array(), 0, publicKey.position());
    String body = Base64.getMimeEncoder().encodeToString(Arrays.copyOf(key.array(), key.position()));
    return "-----BEGIN OPENSSH PRIVATE KEY-----\n" + body + "\n-----END OPENSSH PRIVATE KEY-----\n";
  }

  private static void putString(ByteBuffer buffer, String value) {
    buffer.putInt(value.length()).put(value.getBytes(StandardCharsets.US_ASCII));
  }

  private static Path write(Path directory, String name, String content) throws IOException {
    return Files.writeString(directory.resolve(name), content, StandardCharsets.US_ASCII);
  }

  @Test
  void neverShowsTheKeyOrThePassphrase() {
    assertThat(SshKey.fromMemory("-----BEGIN OPENSSH PRIVATE KEY-----").passphrase("secret"))
        .hasToString("a key from memory");
  }

  @Test
  void refusesOptionsThatDoNotApplyToTheSource() {
    assertThatThrownBy(() -> SshKey.fromAgent().passphrase("secret")).isInstanceOf(IllegalStateException.class);
    assertThatThrownBy(() -> SshKey.fromMemory("key").publicKey(Path.of("id.pub")))
        .isInstanceOf(IllegalStateException.class);
  }

  @Test
  void showsHostKeyFingerprintsAsSshKeygenDoes() {
    byte[] sha256 = new byte[32];
    HostKey key = new HostKey("example.com", HostKey.Type.ED25519, new byte[] {1}, sha256, false);
    sha256[0] = 1;

    assertThat(key.fingerprint()).contains("SHA256:AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA");
    assertThat(key).hasToString("ED25519 host key SHA256:AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA of example.com");
    assertThat(key).isEqualTo(new HostKey("example.com", HostKey.Type.ED25519, new byte[] {1}, new byte[32], false));
  }

  @Test
  void hasNoFingerprintWithoutASha256Hash() {
    HostKey key = new HostKey("example.com", HostKey.Type.ED25519, new byte[] {1}, new byte[0], true);

    assertThat(key.fingerprint()).isEmpty();
    assertThat(key).hasToString("ED25519 host key without a SHA-256 fingerprint of example.com, in known_hosts");
  }
}
