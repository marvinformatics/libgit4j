package com.marvinformatics.libgit4j.it;

import static com.marvinformatics.libgit4j.it.GitCli.git;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.marvinformatics.libgit4j.ErrorCode;
import com.marvinformatics.libgit4j.FetchOptions;
import com.marvinformatics.libgit4j.GitException;
import com.marvinformatics.libgit4j.InitOptions;
import com.marvinformatics.libgit4j.ObjectFormat;
import com.marvinformatics.libgit4j.Oid;
import com.marvinformatics.libgit4j.Operation;
import com.marvinformatics.libgit4j.Remote;
import com.marvinformatics.libgit4j.RemoteHead;
import com.marvinformatics.libgit4j.Repository;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.Parameter;

/**
 * Lists the references remotes advertise through the public API, over HTTP and from local paths, on
 * SHA-1 and SHA-256 repositories, checking each list against {@code git ls-remote --symref}.
 */
@BothFormats
class LsRemoteIT {

  @TempDir static Path root;
  @TempDir Path target;

  private static Fixture fixture;

  @Parameter ObjectFormat format;

  @BeforeAll
  static void createFixtureRepositoriesAndStartGitHttpBackend() throws IOException {
    fixture = new Fixture(root);
  }

  @AfterAll
  static void stopGitHttpBackend() {
    fixture.close();
  }

  @Test
  void listsReferencesOverHttpLikeGitLsRemote() {
    String url = fixture.url(Fixture.permissiveRepositoryName(format));
    RecordingLogger logger = new RecordingLogger();

    try (Repository repository = Repository.init(target, new InitOptions().objectFormat(format));
        Remote remote = repository.remoteAnonymous(url)) {
      List<RemoteHead> heads = remote.list(new FetchOptions().logger(logger));

      assertThat(heads).isEqualTo(gitLsRemote(url));
      assertThat(heads.getFirst())
          .isEqualTo(
              new RemoteHead("HEAD", Oid.fromString(fixture.history(format).tip()), Optional.of("refs/heads/main")));
      assertThat(heads).extracting(RemoteHead::name).contains("refs/heads/main", "refs/heads/feature");
      assertThat(logger.startedOperations).containsExactly(new Operation.LsRemote(url));
    }
  }

  @Test
  void listsALocalRepositoryWithoutFetching() {
    Path local = fixture.localPath(Fixture.strictRepositoryName(format));

    try (Repository repository = Repository.init(target, new InitOptions().objectFormat(format));
        Remote remote = repository.remoteAnonymous(local.toString())) {
      assertThat(remote.list()).isEqualTo(gitLsRemote(local.toString()));
    }
    assertThat(git(target, "for-each-ref")).isEmpty();
  }

  @Test
  void listsAPrivateRepositoryOnlyWithCredentials() {
    String url = fixture.url(Fixture.privateRepositoryName(format));

    try (Repository repository = Repository.init(target, new InitOptions().objectFormat(format));
        Remote remote = repository.remoteAnonymous(url)) {
      assertThatThrownBy(remote::list)
          .hasMessageContaining(url + " asked for credentials and none were given")
          .isInstanceOfSatisfying(
              GitException.class,
              e -> {
                assertThat(e.code()).isEqualTo(ErrorCode.AUTH);
                assertThat(e.isTransientNetworkFailure()).isFalse();
              });
      assertThatThrownBy(() -> remote.list(new FetchOptions().credentials(Fixture.USERNAME, "wrong")))
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.AUTH));

      assertThat(remote.list(new FetchOptions().credentials(Fixture.USERNAME, Fixture.PASSWORD)))
          .extracting(RemoteHead::name)
          .contains("HEAD", "refs/heads/main");
    }
  }

  @Test
  void failsWithAuthWhenTheServerRejectsTheCredentialsInTheUrl() {
    String url =
        fixture
            .url(Fixture.privateRepositoryName(format))
            .replace("http://", "http://" + Fixture.USERNAME + ":wrong-secret@");

    try (Repository repository = Repository.init(target, new InitOptions().objectFormat(format));
        Remote remote = repository.remoteAnonymous(url)) {
      assertThatThrownBy(remote::list)
          .hasMessageContaining(":***@127.0.0.1:")
          .hasMessageContaining(" asked for credentials beyond those in its URL")
          .hasMessageNotContaining("wrong-secret")
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.AUTH));
    }
  }

  private List<RemoteHead> gitLsRemote(String url) {
    String[] lines = git(target, "ls-remote", "--symref", url).split("\n");
    String headTarget = null;
    List<RemoteHead> heads = new ArrayList<>();
    for (String line : lines) {
      String[] columns = line.split("\t");
      if (columns[0].startsWith("ref: ")) {
        headTarget = columns[0].substring("ref: ".length());
      } else {
        Optional<String> symref = columns[1].equals("HEAD") ? Optional.ofNullable(headTarget) : Optional.empty();
        heads.add(new RemoteHead(columns[1], Oid.fromString(columns[0]), symref));
      }
    }
    return heads;
  }
}
