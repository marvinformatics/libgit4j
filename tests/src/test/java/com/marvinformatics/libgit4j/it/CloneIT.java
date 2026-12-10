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
        new CloneBuilder().revision(middle).depth(1).clone(fixture.url(Fixture.repository(format)), target)) {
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
        new CloneBuilder().revision(middle).depth(1).clone(fixture.url(Fixture.strictRepository(format)), target)) {
      assertThat(headCommit(repository)).isEqualTo(middle);
    }
  }

  @ParameterizedTest
  @EnumSource(ObjectFormat.class)
  void clonesUnreachableRevisionIdWhenServerAllowsAnyId(ObjectFormat format) {
    String unreachable = fixture.history(format).unreachable();

    try (Repository repository =
        new CloneBuilder().revision(unreachable).depth(1).clone(fixture.url(Fixture.repository(format)), target)) {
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
                    .depth(1)
                    .clone(fixture.url(Fixture.strictRepository(format)), target))
        .isInstanceOf(GitException.class)
        .hasMessageContaining("unexpected packet type");
  }

  @ParameterizedTest
  @EnumSource(ObjectFormat.class)
  void resolvesNonDefaultBranchThroughOrigin(ObjectFormat format) {
    try (Repository repository =
        new CloneBuilder().revision("feature").depth(1).clone(fixture.url(Fixture.repository(format)), target)) {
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
                    .depth(1)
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
    int closedPort;
    try (ServerSocket socket = new ServerSocket(0)) {
      closedPort = socket.getLocalPort();
    }

    assertThatThrownBy(() -> Repository.clone("http://127.0.0.1:" + closedPort + "/missing.git", target))
        .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.isNetwork()).isTrue());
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
            .credentials(Fixture.USERNAME, Fixture.PASSWORD)
            .logger(logger)
            .logLevel(Logger.Level.FULL);
    String url = fixture.url(Fixture.privateRepository(ObjectFormat.SHA256));
    String middle = fixture.history(ObjectFormat.SHA256).middle();

    new CloneBuilder().revision(middle).depth(1).fetchOptions(options).clone(url, target).close();

    Operation expected =
        new Operation(Operation.Kind.CLONE, url, middle, ObjectFormat.SHA256, 1, null);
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
