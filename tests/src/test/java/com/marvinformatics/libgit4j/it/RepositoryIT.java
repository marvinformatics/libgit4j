package com.marvinformatics.libgit4j.it;

import static com.marvinformatics.libgit4j.it.GitCli.git;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.marvinformatics.libgit4j.CloneBuilder;
import com.marvinformatics.libgit4j.Commit;
import com.marvinformatics.libgit4j.Config;
import com.marvinformatics.libgit4j.ErrorCode;
import com.marvinformatics.libgit4j.FetchOptions;
import com.marvinformatics.libgit4j.GitException;
import com.marvinformatics.libgit4j.GitObject;
import com.marvinformatics.libgit4j.InitOptions;
import com.marvinformatics.libgit4j.Logger;
import com.marvinformatics.libgit4j.ObjectFormat;
import com.marvinformatics.libgit4j.ObjectType;
import com.marvinformatics.libgit4j.Oid;
import com.marvinformatics.libgit4j.Remote;
import com.marvinformatics.libgit4j.Repository;
import com.marvinformatics.libgit4j.Retryer;
import com.marvinformatics.libgit4j.Submodule;
import java.io.IOException;
import java.net.ServerSocket;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class RepositoryIT {

  @TempDir static Path root;
  @TempDir Path target;

  private static Fixture fixture;

  @BeforeAll
  static void serve() throws IOException {
    fixture = new Fixture(root);
  }

  @AfterAll
  static void stop() {
    fixture.close();
  }

  @ParameterizedTest
  @EnumSource(ObjectFormat.class)
  void fetchesUnadvertisedIdIntoRefspecAtDepthOne(ObjectFormat format) {
    String middle = fixture.history(format).middle();

    try (Repository repository = Repository.init(target, new InitOptions().objectFormat(format));
        Remote origin = repository.addRemote("origin", fixture.url(Fixture.repository(format)))) {
      origin.fetch(List.of(middle + ":refs/remotes/origin/pinned"), new FetchOptions().depth(1));

      try (GitObject pinned = repository.revParse("refs/remotes/origin/pinned")) {
        assertThat(pinned.id()).isEqualTo(Oid.fromString(middle));
        assertThat(pinned.type()).isEqualTo(ObjectType.COMMIT);
      }
      assertThat(repository.isShallow()).isTrue();
      assertThat(repository.objectFormat()).isEqualTo(format);
    }
  }

  @ParameterizedTest
  @EnumSource(ObjectFormat.class)
  void localTransportFetchesIdOnlyWithFullHistory(ObjectFormat format) {
    String middle = fixture.history(format).middle();
    Path served = root.resolve("served").resolve(Fixture.strictRepository(format));
    List<String> refspecs = List.of(middle + ":refs/remotes/origin/pinned");

    try (Repository repository = Repository.init(target, new InitOptions().objectFormat(format));
        Remote origin = repository.addRemote("origin", served.toUri().toString())) {
      assertThatThrownBy(() -> origin.fetch(refspecs, new FetchOptions().depth(1)))
          .isInstanceOfSatisfying(
              GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.NOT_SUPPORTED));

      origin.fetch(refspecs);

      try (GitObject pinned = repository.revParse("refs/remotes/origin/pinned")) {
        assertThat(pinned.id()).isEqualTo(Oid.fromString(middle));
      }
      assertThat(repository.isShallow()).isFalse();
    }
  }

  @Test
  void findsRemotes() {
    try (Repository repository = Repository.init(target)) {
      repository.addRemote("origin", "https://example.invalid/repo.git");

      assertThat(repository.findRemote("origin").url()).isEqualTo("https://example.invalid/repo.git");
      assertThatThrownBy(() -> repository.findRemote("upstream"))
          .isInstanceOfSatisfying(
              GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.NOT_FOUND));
    }
  }

  @Test
  void readsAndWritesConfigWithDottedKeys() {
    try (Repository repository = Repository.init(target)) {
      Config config = repository.config();
      config.set("libgit4j.answer", "42");

      assertThat(config.get("libgit4j.answer")).contains("42");
      assertThat(config.get("libgit4j.missing")).isEmpty();
      try (Config file = Config.open(repository.path().resolve("config"))) {
        assertThat(file.get("libgit4j.answer")).contains("42");
      }
    }
  }

  @Test
  void closingTheRepositoryClosesItsHandles() {
    Repository repository = Repository.init(target);
    Remote remote = repository.addRemote("origin", "https://example.invalid/repo.git");
    Config config = repository.config();

    repository.close();

    assertThatThrownBy(remote::url).isInstanceOf(IllegalStateException.class);
    assertThatThrownBy(() -> config.get("core.bare")).isInstanceOf(IllegalStateException.class);
  }

  @ParameterizedTest
  @EnumSource(ObjectFormat.class)
  void updatesSubmodulesFromTheConfiguredUrl(ObjectFormat format) {
    String mirror = fixture.url(Fixture.childMirrorRepository(format));
    RecordingLogger logger = new RecordingLogger();

    try (Repository parent = Repository.clone(fixture.url(Fixture.parentRepository(format)), target)) {
      assertThat(parent.objectFormat()).isEqualTo(format);
      List<Submodule> submodules = parent.submodules();
      assertThat(submodules).extracting(Submodule::name).containsExactly("lib");
      Submodule lib = submodules.getFirst();
      assertThat(lib.path()).isEqualTo("lib");
      assertThat(lib.url()).isEqualTo(fixture.url(Fixture.childRepository(format)));
      assertThat(lib.headId()).contains(Oid.fromString(fixture.history(format).tip()));
      assertThat(lib.workdirId()).isEmpty();

      parent.config().set("submodule.lib.url", mirror);
      assertThat(lib.url()).isEqualTo(mirror);
      lib.update(new FetchOptions().logger(logger).logLevel(Logger.Level.BASIC));

      assertThat(lib.workdirId()).isEqualTo(lib.headId());
      try (Repository child = Repository.open(target.resolve("lib"));
          GitObject head = child.revParse("HEAD");
          Commit commit = head.peelToCommit()) {
        assertThat(child.objectFormat()).isEqualTo(format);
        assertThat(commit.id().toString()).isEqualTo(fixture.history(format).tip());
        assertThat(commit.summary()).isEqualTo("three");
      }
    }
    assertThat(fixture.server().requests())
        .contains("GET /" + Fixture.childMirrorRepository(format) + "/info/refs?service=git-upload-pack");
    assertThat(logger.lines)
        .contains("Submodule path 'lib': checked out '" + fixture.history(format).tip() + "'");
  }

  @Test
  void submoduleCredentialsGoOnlyToTheParentOrigin() {
    String otherOrigin = fixture.server().otherOrigin();
    FetchOptions options =
        new FetchOptions()
            .credentials(Fixture.USERNAME, Fixture.PASSWORD)
            .logLevel(Logger.Level.NONE);

    try (Repository parent =
        Repository.clone(fixture.url(Fixture.parentRepository(ObjectFormat.SHA1)), target)) {
      parent
          .config()
          .set("submodule.lib.url", fixture.server().otherOriginUrl(Fixture.privateRepository(ObjectFormat.SHA1)));
      Submodule lib = parent.submodules().getFirst();

      assertThatThrownBy(() -> lib.update(options))
          .isInstanceOfSatisfying(
              GitException.class,
              e -> {
                assertThat(e.code()).isEqualTo(ErrorCode.AUTH);
                assertThat(e.getMessage()).contains(otherOrigin);
              });
    }
    assertThat(fixture.server().authorizedRequests()).noneMatch(request -> request.startsWith(otherOrigin));
  }

  @Test
  void submoduleCredentialsGoToAnyPathOnTheParentOrigin() {
    FetchOptions options = new FetchOptions().credentials(Fixture.USERNAME, Fixture.PASSWORD);

    try (Repository parent =
        Repository.clone(fixture.url(Fixture.parentRepository(ObjectFormat.SHA1)), target)) {
      parent.config().set("submodule.lib.url", fixture.url(Fixture.privateRepository(ObjectFormat.SHA1)));
      Submodule lib = parent.submodules().getFirst();

      lib.update(options);

      assertThat(lib.workdirId()).isEqualTo(lib.headId());
    }
  }

  @Test
  void retryingASubmoduleKeepsTheGitDirOfASiblingNamedLikeItsPath(@TempDir Path scratch)
      throws IOException {
    String refused;
    try (ServerSocket socket = new ServerSocket(0)) {
      refused = "http://127.0.0.1:" + socket.getLocalPort() + "/missing.git";
    }
    String child = fixture.url(Fixture.childRepository(ObjectFormat.SHA1));
    Path work = scratch.resolve("work");
    git(scratch, "init", "-q", "-b", "main", work.toString());
    git(work, "submodule", "add", "-q", "--name", "lib", child, "a");
    git(work, "submodule", "add", "-q", "--name", "a", child, "b");
    git(work, "config", "-f", ".gitmodules", "submodule.a.url", refused);
    git(work, "commit", "-q", "-am", "submodules lib at a, a at b");
    String served = "sha1-renamed-submodules.git";
    git(scratch, "clone", "-q", "--bare", "--no-local", work.toString(),
        root.resolve("served").resolve(served).toString());
    FetchOptions retrying =
        new FetchOptions()
            .retryer(new Retryer.Default(2, Duration.ZERO, Duration.ZERO))
            .logLevel(Logger.Level.NONE);

    try (Repository parent = Repository.clone(fixture.url(served), target)) {
      Submodule lib = submodule(parent, "lib");
      lib.update();
      git(target.resolve("a"), "update-ref", "refs/heads/marker", "HEAD");

      assertThatThrownBy(() -> submodule(parent, "a").update(retrying))
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.isNetwork()).isTrue());
    }
    try (Repository sibling = Repository.open(target.resolve("a"));
        GitObject marker = sibling.revParse("refs/heads/marker")) {
      assertThat(marker.id()).isEqualTo(Oid.fromString(fixture.history(ObjectFormat.SHA1).tip()));
    }
  }

  @Test
  void aBareRepositoryListsNoSubmodules() {
    try (Repository parent =
        new CloneBuilder()
            .bare(true)
            .clone(fixture.url(Fixture.parentRepository(ObjectFormat.SHA1)), target)) {
      assertThatThrownBy(parent::submodules)
          .isInstanceOf(GitException.class)
          .hasMessageContaining("without a working tree");
    }
  }

  private static Submodule submodule(Repository parent, String name) {
    return parent.submodules().stream().filter(s -> s.name().equals(name)).findFirst().orElseThrow();
  }
}
