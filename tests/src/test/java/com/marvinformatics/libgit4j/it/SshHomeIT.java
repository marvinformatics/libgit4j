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
import org.apache.sshd.common.config.keys.KeyUtils;
import org.apache.sshd.common.config.keys.PublicKeyEntry;
import org.apache.sshd.common.keyprovider.KeyPairProvider;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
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

  @BeforeEach
  void serveRepository() throws IOException, GeneralSecurityException {
    Path workTree = root.resolve("work");
    git(root, "init", "-q", "-b", "main", workTree.toString());
    git(workTree, "commit", "-q", "--allow-empty", "-m", "one");
    Path served = Files.createDirectories(root.resolve("served"));
    git(root, "clone", "-q", "--bare", workTree.toString(), served.resolve("repo.git").toString());
    hostKey = KeyUtils.generateKeyPair(KeyPairProvider.SSH_ED25519, 256);
    server = new SshGitServer(served, hostKey);
  }

  @AfterEach
  void stopServerAndCleanHome() throws IOException {
    server.close();
    Files.deleteIfExists(SSH_DIR.resolve("known_hosts"));
    Files.deleteIfExists(SSH_DIR.resolve("id_ed25519"));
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
  void offersNoAgentKeysBecauseTheTestsRunWithoutSshAuthSock() throws Exception {
    Files.createDirectories(SSH_DIR);
    SshGitServer.writePrivateKey(
        KeyUtils.generateKeyPair(KeyPairProvider.SSH_ED25519, 256), null, SSH_DIR.resolve("id_ed25519"));

    assertThatThrownBy(() -> clone(new FetchOptions().hostKeyCheck(k -> true)))
        .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.AUTH))
        .hasMessageContaining("accepted none of [the key file " + SSH_DIR.resolve("id_ed25519") + "]");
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
