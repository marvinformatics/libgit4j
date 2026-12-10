package com.marvinformatics.libgit4j.it;

import static com.marvinformatics.libgit4j.it.GitCli.git;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.marvinformatics.libgit4j.internal.ffi.git2_h;
import com.marvinformatics.libgit4j.it.RawRepository.LibgitError;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.Map;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class SmartHttpFetchIT {

  enum Format {
    SHA1("sha1", 40),
    SHA256("sha256", 64);

    final String objectFormat;
    final int hexLength;

    Format(String objectFormat, int hexLength) {
      this.objectFormat = objectFormat;
      this.hexLength = hexLength;
    }

    int oidType() {
      return this == SHA1 ? git2_h.GIT_OID_SHA1() : git2_h.GIT_OID_SHA256();
    }

    String permissiveRepository() {
      return objectFormat + ".git";
    }

    String strictRepository() {
      return objectFormat + "-strict.git";
    }
  }

  record History(String middle, String tip, String unreachable) {}

  @TempDir static Path root;

  private static final Map<Format, History> HISTORY = new EnumMap<>(Format.class);
  private static GitHttpBackend server;

  @BeforeAll
  static void serveRepositories() throws IOException {
    Path served = Files.createDirectories(root.resolve("served"));
    for (Format format : Format.values()) {
      Path work = root.resolve("work-" + format.objectFormat);
      git(root, "init", "--object-format=" + format.objectFormat, "-b", "main", work.toString());
      commit(work, "one");
      String middle = commit(work, "two");
      String tip = commit(work, "three");
      git(work, "checkout", "-q", "-b", "side", middle);
      String unreachable = commit(work, "side");
      git(work, "checkout", "-q", "main");
      HISTORY.put(format, new History(middle, tip, unreachable));

      Path permissive = bareCopy(work, served.resolve(format.permissiveRepository()));
      git(permissive, "config", "uploadpack.allowReachableSHA1InWant", "true");
      git(permissive, "config", "uploadpack.allowAnySHA1InWant", "true");
      bareCopy(work, served.resolve(format.strictRepository()));
    }
    server = new GitHttpBackend(served, root.resolve("http-backend.log"));
  }

  @AfterAll
  static void stopServer() {
    server.close();
  }

  @ParameterizedTest
  @EnumSource(Format.class)
  void clonesOverSmartHttpProtocolV0(Format format) throws IOException {
    Path target = root.resolve("clone-" + format.objectFormat);
    String url = server.url(format.permissiveRepository());

    try (RawRepository repository = RawRepository.cloneFrom(url, target)) {
      assertThat(repository.oidType()).isEqualTo(format.oidType());
      assertThat(repository.revparse("HEAD"))
          .hasSize(format.hexLength)
          .isEqualTo(HISTORY.get(format).tip());
      assertThat(repository.revparse("origin/main")).isEqualTo(HISTORY.get(format).tip());
      assertThat(repository.isShallow()).isFalse();
    }
    assertThat(Files.readString(target.resolve("three"))).isEqualToNormalizingNewlines("three\n");
    assertThat(server.requests())
        .contains(
            "GET /" + format.permissiveRepository() + "/info/refs?service=git-upload-pack",
            "POST /" + format.permissiveRepository() + "/git-upload-pack");
    assertThat(server.gitProtocolHeaders()).isEmpty();
  }

  @ParameterizedTest
  @EnumSource(Format.class)
  void fetchesReachableUnadvertisedCommitAtDepthOne(Format format) {
    String middle = HISTORY.get(format).middle();

    try (RawRepository repository = fetchPinned(format, format.permissiveRepository(), middle)) {
      assertThat(repository.revparse("refs/remotes/origin/pinned")).isEqualTo(middle);
      assertThat(repository.revparse(middle + "^{commit}")).isEqualTo(middle);
      assertThat(repository.isShallow()).isTrue();
      assertThatThrownBy(() -> repository.revparse(middle + "^"))
          .isInstanceOf(LibgitError.class);
      assertThatThrownBy(() -> repository.revparse(HISTORY.get(format).tip()))
          .isInstanceOf(LibgitError.class);
    }
  }

  @ParameterizedTest
  @EnumSource(Format.class)
  void fetchesReachableUnadvertisedCommitWithoutServerOptIn(Format format) {
    String middle = HISTORY.get(format).middle();

    try (RawRepository repository = fetchPinned(format, format.strictRepository(), middle)) {
      assertThat(repository.revparse("refs/remotes/origin/pinned")).isEqualTo(middle);
      assertThat(repository.isShallow()).isTrue();
    }
  }

  @ParameterizedTest
  @EnumSource(Format.class)
  void fetchesUnreachableCommitWhenServerAllowsAnyIdInWant(Format format) {
    String unreachable = HISTORY.get(format).unreachable();

    try (RawRepository repository =
        fetchPinned(format, format.permissiveRepository(), unreachable)) {
      assertThat(repository.revparse("refs/remotes/origin/pinned")).isEqualTo(unreachable);
      assertThat(repository.isShallow()).isTrue();
    }
  }

  @ParameterizedTest
  @EnumSource(Format.class)
  void rejectsUnreachableCommitWhenServerDoesNotAllowIt(Format format) {
    String unreachable = HISTORY.get(format).unreachable();

    assertThatThrownBy(() -> fetchPinned(format, format.strictRepository(), unreachable).close())
        .isInstanceOf(LibgitError.class);
  }

  private static RawRepository fetchPinned(Format format, String served, String commit) {
    Path target = root.resolve("fetch-" + served + "-" + commit.substring(0, 12));
    RawRepository repository = RawRepository.init(target, format.oidType());
    try {
      repository.fetch(server.url(served), 1, commit + ":refs/remotes/origin/pinned");
      return repository;
    } catch (RuntimeException e) {
      repository.close();
      throw e;
    }
  }

  private static Path bareCopy(Path work, Path bare) {
    git(root, "clone", "-q", "--bare", "--no-local", work.toString(), bare.toString());
    String unreachable = git(bare, "rev-parse", "refs/heads/side");
    git(bare, "update-ref", "-d", "refs/heads/side");
    git(bare, "cat-file", "-e", unreachable);
    return bare;
  }

  private static String commit(Path work, String name) {
    try {
      Files.writeString(work.resolve(name), name + "\n");
    } catch (IOException e) {
      throw new IllegalStateException(e);
    }
    git(work, "add", name);
    git(work, "commit", "-q", "-m", name);
    return git(work, "rev-parse", "HEAD");
  }
}
