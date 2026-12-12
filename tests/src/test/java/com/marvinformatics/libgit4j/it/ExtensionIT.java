package com.marvinformatics.libgit4j.it;

import static com.marvinformatics.libgit4j.it.GitCli.git;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.marvinformatics.libgit4j.ErrorCode;
import com.marvinformatics.libgit4j.Extension;
import com.marvinformatics.libgit4j.FetchOptions;
import com.marvinformatics.libgit4j.GitException;
import com.marvinformatics.libgit4j.InitOptions;
import com.marvinformatics.libgit4j.Libgit4j;
import com.marvinformatics.libgit4j.ObjectFormat;
import com.marvinformatics.libgit4j.Oid;
import com.marvinformatics.libgit4j.PushContext;
import com.marvinformatics.libgit4j.PushUpdate;
import com.marvinformatics.libgit4j.Reference;
import com.marvinformatics.libgit4j.Remote;
import com.marvinformatics.libgit4j.Repository;
import java.io.IOException;
import java.net.PasswordAuthentication;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.Parameter;

/**
 * A registered {@link Extension} sees every push before its references go, with the repository, the
 * remote, the updates and the push's credentials for its own origin only, on SHA-1 and SHA-256.
 */
@BothFormats
class ExtensionIT {

  private static final ThreadLocal<OnPush> ON_PUSH = new ThreadLocal<>();
  private static final AtomicInteger STARTS = new AtomicInteger();

  @TempDir Path directory;

  @Parameter ObjectFormat format;

  private Path workTree;
  private Path bare;
  private Oid main;

  @BeforeEach
  void registerTheExtensionAndCommit() throws IOException {
    Libgit4j.registerExtension(new Recording());
    workTree = directory.resolve("work");
    bare = directory.resolve("served").resolve("origin.git");
    Repository.init(workTree, new InitOptions().objectFormat(format).initialBranch("main")).close();
    Repository.init(bare, new InitOptions().objectFormat(format).bare(true).initialBranch("main")).close();
    Files.writeString(workTree.resolve("a.txt"), "a\n");
    git(workTree, "add", "a.txt");
    git(workTree, "commit", "-q", "-m", "one");
    main = Oid.fromString(git(workTree, "rev-parse", "main"));
  }

  @AfterEach
  void stopRecording() {
    ON_PUSH.remove();
  }

  @Test
  void startsOnceHoweverOftenItIsRegistered() {
    Libgit4j.registerExtension(new Recording());

    assertThat(STARTS).hasValue(1);
  }

  @Test
  void anExtensionThatFailsToStartIsNamedAndLeavesLibgit4jWorking() {
    IllegalStateException broken = new IllegalStateException("cannot start");

    assertThatThrownBy(() -> Libgit4j.registerExtension(new FailingToStart(broken)))
        .isInstanceOf(IllegalStateException.class)
        .hasMessage(
            "libgit4j extension " + FailingToStart.class.getName() + " failed to start: "
                + IllegalStateException.class.getName())
        .hasCause(broken);
    try (Repository repository = Repository.open(workTree);
        Reference head = repository.head()) {
      assertThat(head.target()).contains(main);
    }
  }

  @Test
  void seesANamedRemotesPushBeforeItsReferencesMove() {
    List<PushContext> seen = new ArrayList<>();
    ON_PUSH.set(
        push -> {
          seen.add(push);
          assertThat(git(bare, "for-each-ref")).isEmpty();
        });

    try (Repository repository = Repository.open(workTree);
        Remote origin = repository.addRemote("origin", bare.toString())) {
      origin.push(List.of("refs/heads/main:refs/heads/main"), new FetchOptions());

      assertThat(seen).singleElement().satisfies(push -> {
        assertThat(push.repository()).isSameAs(repository);
        assertThat(push.remoteName()).contains("origin");
        assertThat(push.url()).isEqualTo(bare.toString());
        assertThat(push.updates())
            .containsExactly(
                new PushUpdate(
                    "refs/heads/main", "refs/heads/main", Oid.fromString("0".repeat(main.toString().length())), main));
      });
    }
    assertThat(git(bare, "rev-parse", "main")).isEqualTo(main.toString());
  }

  @Test
  void anExceptionAbortsThePush() {
    IOException refused = new IOException("refused by the extension");
    ON_PUSH.set(
        push -> {
          throw refused;
        });

    assertThatThrownBy(() -> pushAnonymously(bare.toString(), new FetchOptions()))
        .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.USER))
        .hasCause(refused);
    assertThat(git(bare, "for-each-ref")).isEmpty();
  }

  @Test
  void givesThePushsCredentialsOnlyToItsOrigin() throws IOException {
    git(bare, "config", "http.receivepack", "true");
    List<Optional<PasswordAuthentication>> sameOrigin = new ArrayList<>();
    List<Optional<PasswordAuthentication>> otherOrigin = new ArrayList<>();
    try (GitHttpBackend server = new GitHttpBackend(bare.getParent(), directory.resolve("http-backend.log"))) {
      ON_PUSH.set(
          push -> {
            sameOrigin.add(push.credentialsFor(server.url("origin.git/info/lfs")));
            otherOrigin.add(push.credentialsFor(server.otherOriginUrl("origin.git/info/lfs")));
          });
      FetchOptions options = new FetchOptions().credentials("user", "s3cret");

      if (format == ObjectFormat.SHA256) {
        assertThatThrownBy(() -> pushAnonymously(server.url("origin.git"), options))
            .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.NOT_SUPPORTED));
        return;
      }
      pushAnonymously(server.url("origin.git"), options);
    }

    assertThat(sameOrigin)
        .singleElement()
        .satisfies(login -> {
          assertThat(login).isPresent();
          assertThat(login.get().getUserName()).isEqualTo("user");
          assertThat(login.get().getPassword()).containsExactly("s3cret".toCharArray());
        });
    assertThat(otherOrigin).containsExactly(Optional.empty());
  }

  private void pushAnonymously(String url, FetchOptions options) {
    try (Repository repository = Repository.open(workTree);
        Remote remote = repository.remoteAnonymous(url)) {
      remote.push(List.of("refs/heads/main:refs/heads/main"), options);
    }
  }

  @FunctionalInterface
  private interface OnPush {
    void accept(PushContext push) throws IOException;
  }

  private static final class FailingToStart implements Extension {
    private final RuntimeException failure;

    FailingToStart(RuntimeException failure) {
      this.failure = failure;
    }

    @Override
    public void start() {
      throw failure;
    }
  }

  private static final class Recording implements Extension {
    @Override
    public void start() {
      STARTS.incrementAndGet();
    }

    @Override
    public void beforePush(PushContext push) throws IOException {
      OnPush onPush = ON_PUSH.get();
      if (onPush != null) {
        onPush.accept(push);
      }
    }
  }
}
