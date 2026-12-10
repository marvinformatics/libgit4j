package com.marvinformatics.libgit4j.it;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.marvinformatics.libgit4j.CloneBuilder;
import com.marvinformatics.libgit4j.Commit;
import com.marvinformatics.libgit4j.ErrorCode;
import com.marvinformatics.libgit4j.FetchOptions;
import com.marvinformatics.libgit4j.GitException;
import com.marvinformatics.libgit4j.Logger;
import com.marvinformatics.libgit4j.ObjectFormat;
import com.marvinformatics.libgit4j.Operation;
import com.marvinformatics.libgit4j.Reference;
import com.marvinformatics.libgit4j.Repository;
import com.marvinformatics.libgit4j.Retryer;
import java.io.IOException;
import java.net.ServerSocket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

class CloneIT {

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

  @AfterEach
  void clearInterrupt() {
    Thread.interrupted();
  }

  @ParameterizedTest
  @EnumSource(ObjectFormat.class)
  void detectsObjectFormatOverProtocolV0(ObjectFormat format) throws IOException {
    try (Repository repository = Repository.clone(fixture.url(Fixture.repository(format)), target)) {
      assertThat(repository.objectFormat()).isEqualTo(format);
      assertThat(headCommit(repository)).isEqualTo(fixture.history(format).tip());
      assertThat(repository.isShallow()).isFalse();
    }
    assertThat(Files.readString(target.resolve("three"))).isEqualToNormalizingNewlines("three\n");
    assertThat(fixture.server().gitProtocolHeaders(Fixture.repository(format))).isEmpty();
  }

  @ParameterizedTest
  @EnumSource(ObjectFormat.class)
  void clonesOnlyTheRevisionIdAtDepthOne(ObjectFormat format) {
    String middle = fixture.history(format).middle();

    try (Repository repository =
        new CloneBuilder().revision(middle).fetchOptions(new FetchOptions().depth(1)).clone(fixture.url(Fixture.repository(format)), target)) {
      assertThat(repository.objectFormat()).isEqualTo(format);
      try (Reference head = repository.head()) {
        assertThat(head.name()).isEqualTo("HEAD");
      }
      assertThat(headCommit(repository)).isEqualTo(middle);
      assertThat(repository.isShallow()).isTrue();
      assertThatThrownBy(() -> repository.revParse(middle + "^")).isInstanceOf(GitException.class);
      assertThatThrownBy(() -> repository.revParse(fixture.history(format).tip()))
          .isInstanceOf(GitException.class);
    }
    assertThat(target.resolve("two")).exists();
    assertThat(target.resolve("three")).doesNotExist();
  }

  @ParameterizedTest
  @EnumSource(ObjectFormat.class)
  void clonesReachableRevisionIdWithoutServerOptIn(ObjectFormat format) {
    String middle = fixture.history(format).middle();

    try (Repository repository =
        new CloneBuilder().revision(middle).fetchOptions(new FetchOptions().depth(1)).clone(fixture.url(Fixture.strictRepository(format)), target)) {
      assertThat(headCommit(repository)).isEqualTo(middle);
    }
  }

  @ParameterizedTest
  @EnumSource(ObjectFormat.class)
  void clonesUnreachableRevisionIdWhenServerAllowsAnyId(ObjectFormat format) {
    String unreachable = fixture.history(format).unreachable();

    try (Repository repository =
        new CloneBuilder().revision(unreachable).fetchOptions(new FetchOptions().depth(1)).clone(fixture.url(Fixture.repository(format)), target)) {
      assertThat(headCommit(repository)).isEqualTo(unreachable);
    }
  }

  @ParameterizedTest
  @EnumSource(ObjectFormat.class)
  void rejectsUnreachableRevisionIdWithoutServerOptIn(ObjectFormat format) {
    String unreachable = fixture.history(format).unreachable();

    assertThatThrownBy(
            () ->
                new CloneBuilder()
                    .revision(unreachable)
                    .fetchOptions(new FetchOptions().depth(1))
                    .clone(fixture.url(Fixture.strictRepository(format)), target))
        .isInstanceOf(GitException.class)
        .hasMessageContaining("unexpected packet type");
  }

  @ParameterizedTest
  @EnumSource(ObjectFormat.class)
  void resolvesNonDefaultBranchThroughOrigin(ObjectFormat format) {
    try (Repository repository =
        new CloneBuilder().revision("feature").fetchOptions(new FetchOptions().depth(1)).clone(fixture.url(Fixture.repository(format)), target)) {
      assertThat(headCommit(repository)).isEqualTo(fixture.history(format).feature());
    }
    assertThat(target.resolve("feature")).exists();
  }

  @ParameterizedTest
  @EnumSource(ObjectFormat.class)
  void resolvesAbbreviatedRevisionInFullHistory(ObjectFormat format) {
    String middle = fixture.history(format).middle();

    try (Repository repository =
        new CloneBuilder().revision(middle.substring(0, 10)).clone(fixture.url(Fixture.repository(format)), target)) {
      assertThat(headCommit(repository)).isEqualTo(middle);
    }
  }

  @ParameterizedTest
  @EnumSource(ObjectFormat.class)
  void cannotResolveAbbreviatedRevisionBeyondDepth(ObjectFormat format) {
    String middle = fixture.history(format).middle();

    assertThatThrownBy(
            () ->
                new CloneBuilder()
                    .revision(middle.substring(0, 10))
                    .fetchOptions(new FetchOptions().depth(1))
                    .clone(fixture.url(Fixture.repository(format)), target))
        .isInstanceOfSatisfying(
            GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.NOT_FOUND));
  }

  @Test
  void authenticatesWithCredentials() {
    FetchOptions options = new FetchOptions().credentials(Fixture.USERNAME, Fixture.PASSWORD);

    try (Repository repository =
        new CloneBuilder()
            .fetchOptions(options)
            .clone(fixture.url(Fixture.privateRepository(ObjectFormat.SHA256)), target)) {
      assertThat(headCommit(repository)).isEqualTo(fixture.history(ObjectFormat.SHA256).tip());
    }
  }

  @Test
  void failsOnceWithAuthWhenCredentialsAreRejected() {
    int before = fixture.server().unauthorizedResponses();
    FetchOptions options = new FetchOptions().credentials(Fixture.USERNAME, "wrong");

    assertThatThrownBy(
            () ->
                new CloneBuilder()
                    .fetchOptions(options)
                    .clone(fixture.url(Fixture.privateRepository(ObjectFormat.SHA256)), target))
        .isInstanceOfSatisfying(
            GitException.class,
            e -> {
              assertThat(e.code()).isEqualTo(ErrorCode.AUTH);
              assertThat(e.isNetwork()).isFalse();
            });
    assertThat(fixture.server().unauthorizedResponses() - before).isEqualTo(2);
  }

  @Test
  void interruptCancelsTheTransfer() {
    Thread.currentThread().interrupt();

    assertThatThrownBy(() -> Repository.clone(fixture.url(Fixture.repository(ObjectFormat.SHA256)), target))
        .isInstanceOfSatisfying(
            GitException.class,
            e -> {
              assertThat(e.isCancelled()).isTrue();
              assertThat(e.isNetwork()).isFalse();
            });
    assertThat(Thread.interrupted()).isTrue();
  }

  @Test
  void connectionFailureIsNetwork() throws IOException {
    String refused = refusedUrl();

    assertThatThrownBy(() -> Repository.clone(refused, target))
        .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.isNetwork()).isTrue());
  }

  @Test
  void cloneByFullIdIntoNonEmptyDirectoryKeepsTheFiles() throws IOException {
    Files.writeString(target.resolve("precious.txt"), "mine");
    Files.createDirectories(target.resolve("sub"));
    Files.writeString(target.resolve("sub").resolve("nested.txt"), "mine");
    FetchOptions options =
        new FetchOptions()
            .retryer(new Retryer.Default(2, Duration.ZERO, Duration.ZERO))
            .logLevel(Logger.Level.NONE);
    String refused = refusedUrl();

    assertThatThrownBy(
            () ->
                new CloneBuilder()
                    .revision(fixture.history(ObjectFormat.SHA1).middle())
                    .fetchOptions(options)
                    .clone(refused, target))
        .isInstanceOfSatisfying(
            GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.EXISTS));
    assertThat(target.resolve("precious.txt")).hasContent("mine");
    assertThat(target.resolve("sub").resolve("nested.txt")).hasContent("mine");
    assertThat(target.resolve(".git")).doesNotExist();
  }

  @Test
  void cloneByFullIdIntoAnExistingRepositoryLeavesItUntouched() throws IOException {
    Repository.init(target).close();
    byte[] config = Files.readAllBytes(target.resolve(".git").resolve("config"));

    assertThatThrownBy(
            () ->
                new CloneBuilder()
                    .revision(fixture.history(ObjectFormat.SHA256).middle())
                    .clone(fixture.url(Fixture.repository(ObjectFormat.SHA256)), target))
        .isInstanceOfSatisfying(
            GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.EXISTS));
    assertThat(target.resolve(".git").resolve("config")).hasBinaryContent(config);
  }

  @Test
  void credentialsFollowARedirectOnTheSameOrigin() {
    FetchOptions options = new FetchOptions().credentials(Fixture.USERNAME, Fixture.PASSWORD);

    try (Repository repository =
        new CloneBuilder()
            .fetchOptions(options)
            .clone(
                fixture.server().redirectUrl(Fixture.privateRepository(ObjectFormat.SHA1)), target)) {
      assertThat(headCommit(repository)).isEqualTo(fixture.history(ObjectFormat.SHA1).tip());
    }
  }

  @ParameterizedTest
  @ValueSource(booleans = {false, true})
  void credentialsNeverFollowARedirectToAnotherHost(boolean byFullId) {
    FetchOptions options =
        new FetchOptions()
            .credentials(Fixture.USERNAME, Fixture.PASSWORD)
            .logLevel(Logger.Level.NONE);
    String otherOrigin = fixture.server().otherOrigin();
    CloneBuilder builder = new CloneBuilder().fetchOptions(options);
    if (byFullId) {
      builder.revision(fixture.history(ObjectFormat.SHA1).middle());
    }

    assertThatThrownBy(
            () ->
                builder
                    .clone(
                        fixture.server().offSiteRedirectUrl(Fixture.privateRepository(ObjectFormat.SHA1)),
                        target))
        .isInstanceOf(GitException.class)
        .hasMessageContaining("cannot redirect");
    assertThat(fixture.server().authorizedRequests()).noneMatch(request -> request.startsWith(otherOrigin));
  }

  @ParameterizedTest
  @ValueSource(strings = {"x-access-token:dummy-stale", "dummy-stale", "x-access-token:dummy%40stale"})
  void neverReportsSecretsFromTheUrl(String userInfo) {
    RecordingLogger logger = new RecordingLogger();
    FetchOptions options =
        new FetchOptions()
            .credentials(Fixture.USERNAME, "wrong")
            .logger(logger)
            .logLevel(Logger.Level.FULL);
    String url =
        fixture
            .url(Fixture.privateRepository(ObjectFormat.SHA1))
            .replace("http://", "http://" + userInfo + "@");

    assertThatThrownBy(() -> new CloneBuilder().fetchOptions(options).clone(url, target))
        .isInstanceOfSatisfying(
            GitException.class,
            e -> {
              assertThat(e.code()).isEqualTo(ErrorCode.AUTH);
              assertThat(e.getMessage()).doesNotContain("stale");
            });
    assertThat(logger.lines).isNotEmpty().noneMatch(line -> line.contains("stale"));
  }

  @Test
  void aFailingLoggerFailsTheCloneWithItsCause() {
    IllegalStateException broken = new IllegalStateException("broken logger");
    Logger logger =
        new Logger() {
          @Override
          protected void log(Operation operation, String format, Object... args) {}

          @Override
          protected void logCheckoutProgress(Operation operation, String path, long completed, long total) {
            throw broken;
          }
        };
    FetchOptions options =
        new FetchOptions()
            .logger(logger)
            .retryer(new Retryer.Default(3, Duration.ZERO, Duration.ZERO));

    assertThatThrownBy(
            () -> new CloneBuilder().fetchOptions(options).clone(fixture.url(Fixture.repository(ObjectFormat.SHA1)), target))
        .isInstanceOfSatisfying(
            GitException.class,
            e -> {
              assertThat(e.code()).isEqualTo(ErrorCode.USER);
              assertThat(e.isNetwork()).isFalse();
            })
        .hasCause(broken);
  }

  private static String refusedUrl() throws IOException {
    try (ServerSocket socket = new ServerSocket(0)) {
      return "http://127.0.0.1:" + socket.getLocalPort() + "/missing.git";
    }
  }

  @Test
  void retriesTransientFailuresAfterCleaningTheTarget() {
    RecordingLogger logger = new RecordingLogger();
    FetchOptions options =
        new FetchOptions()
            .retryer(new Retryer.Default(3, Duration.ZERO, Duration.ZERO))
            .logger(logger)
            .logLevel(Logger.Level.BASIC);
    fixture.server().failNextRequests(1);

    try (Repository repository =
        new CloneBuilder()
            .revision(fixture.history(ObjectFormat.SHA256).middle())
            .fetchOptions(options)
            .clone(fixture.url(Fixture.repository(ObjectFormat.SHA256)), target)) {
      assertThat(headCommit(repository)).isEqualTo(fixture.history(ObjectFormat.SHA256).middle());
    }
    assertThat(logger.retries).hasSize(1).allSatisfy(e -> assertThat(e.isNetwork()).isTrue());
    assertThat(logger.errors).isEmpty();
  }

  @Test
  void reportsTheOperation() {
    RecordingLogger logger = new RecordingLogger();
    FetchOptions options =
        new FetchOptions()
            .depth(1)
            .credentials(Fixture.USERNAME, Fixture.PASSWORD)
            .logger(logger)
            .logLevel(Logger.Level.FULL);
    String url = fixture.url(Fixture.privateRepository(ObjectFormat.SHA256));
    String middle = fixture.history(ObjectFormat.SHA256).middle();

    new CloneBuilder().revision(middle).fetchOptions(options).clone(url, target).close();

    Operation expected = new Operation.Clone(url, middle, 1);
    assertThat(logger.started).containsExactly(expected);
    assertThat(logger.ended).containsExactly(expected);
    assertThat(logger.credentialUsers).containsExactly(Fixture.USERNAME);
    assertThat(logger.transfers).isNotEmpty();
    assertThat(logger.remoteMessages).isNotEmpty();
    assertThat(logger.lines).noneMatch(line -> line.contains(Fixture.PASSWORD));
  }

  private static String headCommit(Repository repository) {
    try (Reference head = repository.head();
        Commit commit = head.peelToCommit()) {
      return commit.id().toString();
    }
  }
}
