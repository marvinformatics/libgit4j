package com.marvinformatics.libgit4j.it;

import static com.marvinformatics.libgit4j.it.GitCli.git;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.marvinformatics.libgit4j.CloneBuilder;
import com.marvinformatics.libgit4j.ErrorClass;
import com.marvinformatics.libgit4j.ErrorCode;
import com.marvinformatics.libgit4j.FetchOptions;
import com.marvinformatics.libgit4j.GitException;
import com.marvinformatics.libgit4j.HostKey;
import com.marvinformatics.libgit4j.ObjectFormat;
import com.marvinformatics.libgit4j.Remote;
import com.marvinformatics.libgit4j.Repository;
import com.marvinformatics.libgit4j.SshKey;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.apache.sshd.common.config.keys.KeyUtils;
import org.apache.sshd.common.keyprovider.KeyPairProvider;
import org.apache.sshd.common.config.keys.PublicKeyEntry;
import org.apache.sshd.common.digest.BuiltinDigests;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.Parameter;

/**
 * Clones and pushes over SSH through libssh2 against an Apache MINA server on an ephemeral port,
 * with ed25519 and ECDSA client keys from files and memory, and checks that unknown host keys, keys
 * the server refuses, and servers offering only SHA-1 {@code ssh-rsa} fail as documented.
 */
@BothFormats
class SshIT {

  @TempDir Path root;
  @TempDir Path target;

  @Parameter ObjectFormat format;

  private KeyPair hostKey;
  private SshGitServer server;
  private String tip;

  @BeforeEach
  void serveRepository() throws IOException, GeneralSecurityException {
    String formatName = format.name().toLowerCase(Locale.ROOT);
    Path workTree = root.resolve("work");
    git(root, "init", "-q", "--object-format=" + formatName, "-b", "main", workTree.toString());
    Files.writeString(workTree.resolve("readme"), "over ssh\n");
    git(workTree, "add", "readme");
    git(workTree, "commit", "-q", "-m", "readme");
    tip = git(workTree, "rev-parse", "HEAD");
    Path served = Files.createDirectories(root.resolve("served"));
    git(root, "clone", "-q", "--bare", workTree.toString(), served.resolve("repo.git").toString());
    hostKey = KeyUtils.generateKeyPair(KeyPairProvider.SSH_ED25519, 256);
    server = new SshGitServer(served, hostKey);
  }

  @AfterEach
  void stopServer() throws IOException {
    server.close();
  }

  @Test
  void clonesWithAnEd25519KeyFileTrustingAPinnedHostKey() throws Exception {
    Path key = authorizedKeyFile(KeyPairProvider.SSH_ED25519, 256, null, target.resolve("id"));
    List<HostKey> presented = new ArrayList<>();

    try (Repository cloned = clone(new FetchOptions().sshKey(SshKey.fromFile(key)).hostKeyCheck(hostKey -> {
      presented.add(hostKey);
      return hostKey.fingerprint().equals(Optional.of(fingerprint(this.hostKey)));
    }))) {
      assertThat(cloned.head().target()).hasValueSatisfying(oid -> assertThat(oid.toString()).isEqualTo(tip));
    }
    assertThat(presented).singleElement().satisfies(hostKey -> {
      assertThat(hostKey.type()).isEqualTo(HostKey.Type.ED25519);
      assertThat(hostKey.host()).isEqualTo("127.0.0.1");
      assertThat(hostKey.knownHost()).isFalse();
      assertThat(hostKey.key()).isEqualTo(wireFormat(this.hostKey));
    });
  }

  @Test
  void clonesWithAPassphraseProtectedEcdsaKeyFromMemory() throws Exception {
    Path key = authorizedKeyFile(KeyPairProvider.ECDSA_SHA2_NISTP256, 256, "open sesame", target.resolve("id"));
    String privateKey = Files.readString(key);

    try (Repository cloned = clone(
        new FetchOptions().sshKey(SshKey.fromMemory(privateKey).passphrase("open sesame")).hostKeyCheck(k -> true))) {
      assertThat(cloned.head().target()).hasValueSatisfying(oid -> assertThat(oid.toString()).isEqualTo(tip));
    }
  }

  @Test
  void refusesAHostKeyKnownHostsDoesNotListByDefault() throws Exception {
    Path key = authorizedKeyFile(KeyPairProvider.SSH_ED25519, 256, null, target.resolve("id"));

    assertThatThrownBy(() -> clone(new FetchOptions().sshKey(SshKey.fromFile(key))))
        .isInstanceOfSatisfying(GitException.class, e -> {
          assertThat(e.code()).isEqualTo(ErrorCode.CERTIFICATE);
          assertThat(e.errorClass()).isEqualTo(ErrorClass.SSH);
          assertThat(e.getMessage()).contains(fingerprint(hostKey), "known_hosts does not list for it");
        });
  }

  @Test
  void failsWithUserWhenTheHostKeyCheckThrows() throws Exception {
    Path key = authorizedKeyFile(KeyPairProvider.SSH_ED25519, 256, null, target.resolve("id"));
    IllegalStateException thrown = new IllegalStateException("no trust store");

    assertThatThrownBy(() -> clone(new FetchOptions().sshKey(SshKey.fromFile(key)).hostKeyCheck(hostKey -> {
      throw thrown;
    })))
        .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.USER))
        .hasRootCause(thrown);
  }

  @Test
  void failsWithAuthWhenTheServerAcceptsNoneOfTheKeys() throws Exception {
    authorizedKeyFile(KeyPairProvider.SSH_ED25519, 256, null, target.resolve("authorized"));
    Path stranger = target.resolve("stranger");
    SshGitServer.writePrivateKey(KeyUtils.generateKeyPair(KeyPairProvider.SSH_ED25519, 256), null, stranger);

    assertThatThrownBy(() -> clone(new FetchOptions().sshKey(SshKey.fromFile(stranger)).hostKeyCheck(k -> true)))
        .isInstanceOfSatisfying(GitException.class, e -> {
          assertThat(e.code()).isEqualTo(ErrorCode.AUTH);
          assertThat(e.errorClass()).isEqualTo(ErrorClass.SSH);
          assertThat(e.getMessage()).contains("accepted none of [the key file " + stranger + "]", "user 'git'");
        });
  }

  @Test
  void clonesWithAPasswordTheServerAccepts() {
    server.acceptPassword("open sesame");

    try (Repository cloned = clone(new FetchOptions().credentials("git", "open sesame").hostKeyCheck(k -> true))) {
      assertThat(cloned.head().target()).hasValueSatisfying(oid -> assertThat(oid.toString()).isEqualTo(tip));
    }
  }

  @Test
  void logsInAsTheCredentialsUserWhenTheUrlNamesNone() {
    server.acceptPassword("open sesame");
    String withoutUser = "ssh://127.0.0.1:" + server.port() + "/repo.git";

    try (Repository cloned = new CloneBuilder()
        .fetchOptions(new FetchOptions().credentials("git", "open sesame").hostKeyCheck(k -> true))
        .clone(withoutUser, target.resolve("clone"))) {
      assertThat(cloned.head().target()).hasValueSatisfying(oid -> assertThat(oid.toString()).isEqualTo(tip));
    }
  }

  @Test
  void sendsNoPasswordWhenTheUrlNamesAnotherUserThanTheCredentials() {
    server.acceptPassword("open sesame");
    String asAlice = "ssh://alice@127.0.0.1:" + server.port() + "/repo.git";

    assertThatThrownBy(() -> new CloneBuilder()
        .fetchOptions(new FetchOptions().credentials("git", "open sesame").hostKeyCheck(k -> true))
        .clone(asAlice, target.resolve("clone")))
        .isInstanceOfSatisfying(GitException.class, e -> {
          assertThat(e.code()).isEqualTo(ErrorCode.AUTH);
          assertThat(e.errorClass()).isEqualTo(ErrorClass.SSH);
          assertThat(e.getMessage())
              .contains("names user 'alice', but the credentials are for user 'git'")
              .contains("the password was not sent, and it");
        });
    assertThat(server.passwordAttempts()).isEmpty();
  }

  @Test
  void signsWithAnRsaClientKeyUsingSha2AgainstAServerThatRefusesSha1() throws Exception {
    server.close();
    server = new SshGitServer(root.resolve("served"), hostKey, SshGitServer.sha2Only());
    Path key = authorizedKeyFile(KeyPairProvider.SSH_RSA, 3072, null, target.resolve("id_rsa"));

    try (Repository cloned = clone(new FetchOptions().sshKey(SshKey.fromFile(key)).hostKeyCheck(k -> true))) {
      assertThat(cloned.head().target()).hasValueSatisfying(oid -> assertThat(oid.toString()).isEqualTo(tip));
    }
  }

  @Test
  void failsWithAuthOfClassSshWhenTheServerRejectsThePassword() {
    server.acceptPassword("open sesame");

    assertThatThrownBy(() -> clone(new FetchOptions().credentials("git", "wrong").hostKeyCheck(k -> true)))
        .isInstanceOfSatisfying(GitException.class, e -> {
          assertThat(e.code()).isEqualTo(ErrorCode.AUTH);
          assertThat(e.errorClass()).isEqualTo(ErrorClass.SSH);
          assertThat(e.getMessage()).contains("rejected the credentials for user 'git'");
        });
  }

  @Test
  void pushesOverSsh() throws Exception {
    Path key = authorizedKeyFile(KeyPairProvider.ECDSA_SHA2_NISTP384, 384, null, target.resolve("id"));
    FetchOptions options = new FetchOptions().sshKey(SshKey.fromFile(key)).hostKeyCheck(k -> true);
    Path clone = target.resolve("clone");

    try (Repository cloned = new CloneBuilder().fetchOptions(options).clone(server.url("repo.git"), clone)) {
      Files.writeString(clone.resolve("pushed"), "pushed\n");
      git(clone, "add", "pushed");
      git(clone, "commit", "-q", "-m", "pushed");
      try (Remote origin = cloned.findRemote("origin")) {
        if (format == ObjectFormat.SHA256) {
          assertThatThrownBy(() -> origin.push(List.of("refs/heads/main:refs/heads/main"), options))
              .hasMessageContaining("libgit2#7568")
              .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.NOT_SUPPORTED));
          return;
        }
        origin.push(List.of("refs/heads/main:refs/heads/main"), options);
      }
    }
    assertThat(git(root.resolve("served").resolve("repo.git"), "rev-parse", "main"))
        .isEqualTo(git(clone, "rev-parse", "HEAD"));
  }

  @Test
  void refusesAServerThatSignsOnlyWithSha1Rsa() throws Exception {
    server.close();
    server = new SshGitServer(
        root.resolve("served"), KeyUtils.generateKeyPair(KeyPairProvider.SSH_RSA, 3072), SshGitServer.sha1RsaOnly());
    Path key = authorizedKeyFile(KeyPairProvider.SSH_ED25519, 256, null, target.resolve("id"));

    assertThatThrownBy(() -> clone(new FetchOptions().sshKey(SshKey.fromFile(key)).hostKeyCheck(k -> true)))
        .isInstanceOfSatisfying(GitException.class, e -> {
          assertThat(e.errorClass()).isEqualTo(ErrorClass.SSH);
          assertThat(e.getMessage()).contains("Unable to exchange encryption keys");
        });
  }

  private Repository clone(FetchOptions options) {
    return new CloneBuilder().fetchOptions(options).clone(server.url("repo.git"), target.resolve("clone"));
  }

  private Path authorizedKeyFile(String type, int bits, String passphrase, Path file) throws Exception {
    KeyPair key = KeyUtils.generateKeyPair(type, bits);
    server.authorize(key.getPublic());
    SshGitServer.writePrivateKey(key, passphrase, file);
    return file;
  }

  private static byte[] wireFormat(KeyPair key) {
    return Base64.getDecoder().decode(PublicKeyEntry.toString(key.getPublic()).split(" ")[1]);
  }

  private static String fingerprint(KeyPair key) {
    return KeyUtils.getFingerPrint(BuiltinDigests.sha256, key.getPublic());
  }
}
