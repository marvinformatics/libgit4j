package com.marvinformatics.libgit4j.it;

import static com.marvinformatics.libgit4j.it.GitCli.git;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.marvinformatics.libgit4j.CloneBuilder;
import com.marvinformatics.libgit4j.ErrorCode;
import com.marvinformatics.libgit4j.FetchOptions;
import com.marvinformatics.libgit4j.GitException;
import com.marvinformatics.libgit4j.Repository;
import com.marvinformatics.libgit4j.SshKey;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.util.Base64;
import java.util.Set;
import java.util.stream.Collectors;
import org.apache.sshd.common.config.keys.KeyUtils;
import org.apache.sshd.common.config.keys.PublicKeyEntry;
import org.apache.sshd.common.keyprovider.KeyPairProvider;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.parallel.Isolated;

/**
 * SSH defaults read from the home directory every libgit2 call in this JVM shares: its {@code
 * known_hosts} and its default key. It runs alone, so no concurrent test sees the files it writes
 * there.
 */
@Isolated
class SshHomeIT {

  private static final Path SSH_DIR = IsolatedGitConfig.HOME.resolve(".ssh");

  @TempDir Path root;
  @TempDir Path target;

  private KeyPair hostKey;
  private SshGitServer server;
  private String tip;
  private Set<Long> possibleGitProcessesBefore;

  @BeforeEach
  void serveRepository() throws IOException, GeneralSecurityException {
    possibleGitProcessesBefore = possibleGitProcesses();
    Path workTree = root.resolve("work");
    git(root, "init", "-q", "-b", "main", workTree.toString());
    git(workTree, "commit", "-q", "--allow-empty", "-m", "one");
    tip = git(workTree, "rev-parse", "HEAD");
    Path served = Files.createDirectories(root.resolve("served"));
    git(root, "clone", "-q", "--bare", workTree.toString(), served.resolve("repo.git").toString());
    hostKey = KeyUtils.generateKeyPair(KeyPairProvider.SSH_ED25519, 256);
    server = new SshGitServer(served, hostKey);
  }

  @AfterEach
  void stopServerAndCleanHome() throws IOException {
    try {
      server.close();
      assertThat(possibleGitProcesses())
          .as("git processes, or processes whose command is unknown, still running after SshGitServer.close()")
          .isSubsetOf(possibleGitProcessesBefore);
    } finally {
      Files.deleteIfExists(SSH_DIR.resolve("known_hosts"));
      Files.deleteIfExists(SSH_DIR.resolve("id_ed25519"));
      Files.deleteIfExists(SSH_DIR.resolve("id_ecdsa"));
    }
  }

  private static Set<Long> possibleGitProcesses() {
    return ProcessHandle.current().descendants()
        .filter(process -> process.info().command()
            .map(command -> Path.of(command).getFileName().toString().startsWith("git"))
            .orElse(true))
        .map(ProcessHandle::pid)
        .collect(Collectors.toSet());
  }

  @Test
  void trustsHostKeysListedInKnownHostsByDefault() throws Exception {
    Path key = authorizedKeyFile(target.resolve("id"));
    Files.createDirectories(SSH_DIR);
    Files.writeString(SSH_DIR.resolve("known_hosts"),
        "[127.0.0.1]:" + server.port() + " " + PublicKeyEntry.toString(hostKey.getPublic()) + "\n",
        StandardCharsets.UTF_8);

    try (Repository cloned = clone(new FetchOptions().sshKey(SshKey.fromFile(key)))) {
      assertThat(cloned.head().target()).isPresent();
    }
  }

  @Test
  void usesTheEd25519KeyOfTheHomeDirectoryByDefault() throws Exception {
    Files.createDirectories(SSH_DIR);
    authorizedKeyFile(SSH_DIR.resolve("id_ed25519"));

    try (Repository cloned = clone(new FetchOptions().hostKeyCheck(k -> true))) {
      assertThat(cloned.head().target()).isPresent();
    }
  }

  @Test
  void skipsAnEncryptedEd25519KeyAndUsesTheEcdsaKeyOfTheHomeDirectory() throws Exception {
    Files.createDirectories(SSH_DIR);
    KeyPair encrypted = KeyUtils.generateKeyPair(KeyPairProvider.SSH_ED25519, 256);
    server.authorize(encrypted.getPublic());
    SshGitServer.writePrivateKey(encrypted, "a passphrase", SSH_DIR.resolve("id_ed25519"));
    KeyPair ecdsa = KeyUtils.generateKeyPair(KeyPairProvider.ECDSA_SHA2_NISTP256, 256);
    server.authorize(ecdsa.getPublic());
    SshGitServer.writePrivateKey(ecdsa, null, SSH_DIR.resolve("id_ecdsa"));

    try (Repository cloned = clone(new FetchOptions().hostKeyCheck(k -> true))) {
      assertThat(cloned.head().target()).isPresent();
    }
  }

  @Test
  void skipsAnEd25519KeyFileLibssh2CannotReadAndUsesTheEcdsaKey() throws Exception {
    Files.createDirectories(SSH_DIR);
    Files.writeString(SSH_DIR.resolve("id_ed25519"), "not a private key\n", StandardCharsets.UTF_8);
    KeyPair ecdsa = KeyUtils.generateKeyPair(KeyPairProvider.ECDSA_SHA2_NISTP256, 256);
    server.authorize(ecdsa.getPublic());
    SshGitServer.writePrivateKey(ecdsa, null, SSH_DIR.resolve("id_ecdsa"));

    try (Repository cloned = clone(new FetchOptions().hostKeyCheck(k -> true))) {
      assertThat(cloned.head().target()).isPresent();
    }
  }

  @Test
  void triesTheKeysAsTheUrlsUserWhenTheCredentialsAreForAnotherUser() throws Exception {
    Files.createDirectories(SSH_DIR);
    authorizedKeyFile(SSH_DIR.resolve("id_ed25519"));
    server.acceptPassword("open sesame");

    try (Repository cloned = clone(new FetchOptions().credentials("bob", "open sesame").hostKeyCheck(k -> true))) {
      assertThat(cloned.head().target()).isPresent();
    }
    assertThat(server.passwordAttempts()).isEmpty();
  }

  @Test
  void namesTheDefaultKeyThatNeedsAPassphraseWhenNoKeyIsAccepted() throws Exception {
    Files.createDirectories(SSH_DIR);
    SshGitServer.writePrivateKey(
        KeyUtils.generateKeyPair(KeyPairProvider.SSH_ED25519, 256), "a passphrase", SSH_DIR.resolve("id_ed25519"));
    String agent = OS.WINDOWS.isCurrentOs()
        ? "accepted none of [the ssh-agent's keys] for user 'git'; "
        : "asked for an SSH key, and ";

    assertThatThrownBy(() -> clone(new FetchOptions().hostKeyCheck(k -> true)))
        .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.AUTH))
        .hasMessageContaining(agent + SSH_DIR.resolve("id_ed25519") + " needs a passphrase; set FetchOptions.sshKey");
  }

  @Test
  void skipsAndNamesAPkcs8Ed25519KeyBecauseLibssh2SignsOnlyWithOpenSshEd25519Files() throws Exception {
    Files.createDirectories(SSH_DIR);
    byte[] pkcs8 = KeyPairGenerator.getInstance("Ed25519").generateKeyPair().getPrivate().getEncoded();
    Files.writeString(SSH_DIR.resolve("id_ed25519"), "-----BEGIN PRIVATE KEY-----\n"
        + Base64.getMimeEncoder().encodeToString(pkcs8) + "\n-----END PRIVATE KEY-----\n", StandardCharsets.US_ASCII);
    String agent = OS.WINDOWS.isCurrentOs()
        ? "accepted none of [the ssh-agent's keys] for user 'git'; "
        : "asked for an SSH key, and ";

    assertThatThrownBy(() -> clone(new FetchOptions().hostKeyCheck(k -> true)))
        .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.AUTH))
        .hasMessageContaining(agent + SSH_DIR.resolve("id_ed25519") + " is not a private key libssh2 can read");
  }

  @Test
  void offersTheAgentOnlyOnWindowsBecauseTheTestsRunWithoutSshAuthSock() throws Exception {
    Files.createDirectories(SSH_DIR);
    SshGitServer.writePrivateKey(
        KeyUtils.generateKeyPair(KeyPairProvider.SSH_ED25519, 256), null, SSH_DIR.resolve("id_ed25519"));
    String agent = OS.WINDOWS.isCurrentOs() ? "the ssh-agent's keys, " : "";

    assertThatThrownBy(() -> clone(new FetchOptions().hostKeyCheck(k -> true)))
        .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.AUTH))
        .hasMessageContaining("accepted none of [" + agent + "the key file " + SSH_DIR.resolve("id_ed25519") + "]");
  }

  @Test
  void triesTheDefaultKeyForAnSshSubmoduleWhenTheCredentialsAreForTheParentsHttpsOrigin() throws Exception {
    Files.createDirectories(SSH_DIR);
    authorizedKeyFile(SSH_DIR.resolve("id_ed25519"));
    Path parent = root.resolve("parent");
    git(root, "init", "-q", "-b", "main", parent.toString());
    Files.writeString(parent.resolve(".gitmodules"),
        "[submodule \"lib\"]\n\tpath = lib\n\turl = " + server.url("repo.git") + "\n", StandardCharsets.UTF_8);
    git(parent, "add", ".gitmodules");
    git(parent, "update-index", "--add", "--cacheinfo", "160000," + tip + ",lib");
    git(parent, "commit", "-q", "-m", "lib over ssh");
    git(parent, "remote", "add", "origin", "https://127.0.0.1:1/parent.git");
    Files.createDirectories(parent.resolve("lib"));

    try (Repository repository = Repository.open(parent)) {
      repository.submodules().getFirst()
          .update(new FetchOptions().credentials("git", "for the parent").hostKeyCheck(k -> true));
    }

    assertThat(git(parent.resolve("lib"), "rev-parse", "HEAD")).isEqualTo(tip);
    assertThat(server.passwordAttempts()).isEmpty();
  }

  private Repository clone(FetchOptions options) {
    return new CloneBuilder().fetchOptions(options).clone(server.url("repo.git"), target.resolve("clone"));
  }

  private Path authorizedKeyFile(Path file) throws Exception {
    KeyPair key = KeyUtils.generateKeyPair(KeyPairProvider.SSH_ED25519, 256);
    server.authorize(key.getPublic());
    SshGitServer.writePrivateKey(key, null, file);
    return file;
  }
}
