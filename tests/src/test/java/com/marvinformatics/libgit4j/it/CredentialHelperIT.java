package com.marvinformatics.libgit4j.it;

import static com.marvinformatics.libgit4j.it.GitCli.git;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.marvinformatics.libgit4j.ErrorCode;
import com.marvinformatics.libgit4j.FetchOptions;
import com.marvinformatics.libgit4j.Git;
import com.marvinformatics.libgit4j.GitException;
import com.marvinformatics.libgit4j.PushOptions;
import com.marvinformatics.libgit4j.Signature;
import com.marvinformatics.libgit4j.Tags;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.parallel.Isolated;

/**
 * git's credential helpers for HTTPS, configured in the global git config the integration tests run
 * with ({@code GIT_CONFIG_GLOBAL}). They run alone, so no concurrent test sees the helpers they set.
 */
@Isolated
class CredentialHelperIT {

  private static final String REPOSITORY = "private.git";
  private static final String USERNAME = "x-access-token";
  private static final String PASSWORD = "s3cret-token";
  private static final Signature JANE = Signature.now("Jane Doe", "jane@example.com");

  @TempDir Path served;
  @TempDir Path work;
  @TempDir Path scratch;

  private final Path globalConfig = Path.of(
      Objects.requireNonNull(System.getenv("GIT_CONFIG_GLOBAL"), "run through failsafe: GIT_CONFIG_GLOBAL unset"));
  private GitHttpBackend server;
  private String url;

  @BeforeEach
  void serveARepositoryThatNeedsCredentials() throws IOException {
    git(work, "init", "-q", "-b", "main");
    git(work, "commit", "-q", "--allow-empty", "-m", "one");
    git(served, "clone", "-q", "--bare", work.toString(), REPOSITORY);
    git(served.resolve(REPOSITORY), "config", "http.receivepack", "true");
    server = new GitHttpBackend(served, served.resolve("http-backend.log"));
    server.requireBasicAuth(REPOSITORY, USERNAME, PASSWORD);
    url = server.url(REPOSITORY);
  }

  @AfterEach
  void stopTheServerAndForgetTheHelper() throws IOException {
    server.close();
    Files.deleteIfExists(globalConfig);
  }

  @Test
  void clonesAndPushesWithTheGlobalHelperLikeGit() {
    configure(globalConfig, "store --file=" + forwardSlashes(storedCredentials(PASSWORD)));
    Path clone = scratch.resolve("clone");

    try (Git git = Git.local().withIdentity(JANE).clone(url, clone)) {
      git.commit().allowEmpty().message("two").call();
      git.push();

      assertThat(git(served.resolve(REPOSITORY), "rev-parse", "main")).isEqualTo(git.head().toString());
    }
  }

  @Test
  void pushesWithTheGlobalHelperWhenThePushHasItsOwnFetchOptions() {
    configure(globalConfig, "store --file=" + forwardSlashes(storedCredentials(PASSWORD)));
    PushOptions noTags = new PushOptions().fetchOptions(new FetchOptions().tags(Tags.NONE));

    try (Git git = Git.local().withIdentity(JANE).clone(url, scratch.resolve("clone"))) {
      git.commit().allowEmpty().message("two").call();
      git.push(noTags);

      assertThat(git(served.resolve(REPOSITORY), "rev-parse", "main")).isEqualTo(git.head().toString());
    }
  }

  @Test
  void asksTheHelperFromABuilderOnlyWhenToldTo() {
    configure(globalConfig, "store --file=" + forwardSlashes(storedCredentials(PASSWORD)));

    assertThatThrownBy(() -> Git.builder().clone(url, scratch.resolve("without")))
        .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.AUTH))
        .hasMessageContaining("asked for credentials and none were given");
    Git.builder().withCredentialHelper().clone(url, scratch.resolve("with")).close();
  }

  @Test
  void keepsCredentialsAndTheHelperWhicheverOrderTheFetchOptionsComeIn() {
    FetchOptions noTags = new FetchOptions().tags(Tags.NONE);

    Git.builder().withCredentials(USERNAME, PASSWORD).withFetchOptions(noTags).clone(url, scratch.resolve("a")).close();
    Git.builder().withFetchOptions(noTags).withCredentials(USERNAME, PASSWORD).clone(url, scratch.resolve("b")).close();
    configure(globalConfig, "store --file=" + forwardSlashes(storedCredentials(PASSWORD)));
    Git.builder().withCredentialHelper().withFetchOptions(noTags).clone(url, scratch.resolve("c")).close();
    Git.builder().withFetchOptions(noTags).withCredentialHelper().clone(url, scratch.resolve("d")).close();
  }

  @Test
  void failsOnceWhenTheServerRejectsTheHelpersCredentials() {
    configure(globalConfig, "store --file=" + forwardSlashes(storedCredentials("wrong")));

    assertThatThrownBy(() -> Git.local().clone(url, scratch.resolve("clone")))
        .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.AUTH))
        .hasMessageContaining("rejected the credentials for user '" + USERNAME + "'");
  }

  @Test
  void approvesAcceptedAndRejectsRefusedCredentialsLikeGit() throws IOException {
    for (String password : List.of(PASSWORD, "wrong")) {
      Path cliLog = scratch.resolve("cli-" + password + ".log");
      Path libgit4jLog = scratch.resolve("libgit4j-" + password + ".log");
      boolean cliCloned = clones(() -> git(scratch, "-c", "credential.helper=" + loggingHelper(cliLog, password),
          "clone", "-q", url, scratch.resolve("cli-" + password).toString()));
      configure(globalConfig, loggingHelper(libgit4jLog, password));
      boolean cloned = clones(() -> Git.local().clone(url, scratch.resolve("libgit4j-" + password)).close());

      assertThat(cloned).isEqualTo(cliCloned).isEqualTo(password.equals(PASSWORD));
      assertThat(Files.readString(libgit4jLog))
          .isEqualTo(Files.readString(cliLog))
          .isEqualTo(cloned ? "get\nstore\n" : "get\nerase\n");
    }
  }

  @Test
  void asksTheHelperThatWithConfigsNames() {
    Map<String, String> helper =
        Map.of("credential.helper", "store --file=" + forwardSlashes(storedCredentials(PASSWORD)));

    assertThatThrownBy(() -> Git.builder().withCredentialHelper().clone(url, scratch.resolve("without")))
        .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.AUTH));
    Git.builder().withConfigs(helper).withCredentialHelper().clone(url, scratch.resolve("with")).close();
  }

  private String loggingHelper(Path log, String password) {
    return "!f() { echo \"$1\" >> '" + forwardSlashes(log) + "'; if test \"$1\" = get; then echo username="
        + USERNAME + "; echo password=" + password + "; fi; }; f";
  }

  private static boolean clones(Runnable clone) {
    try {
      clone.run();
      return true;
    } catch (GitException | IllegalStateException failed) {
      return false;
    }
  }

  @Test
  void cancelsWhenTheThreadIsInterruptedWhileAHelperHangs() throws InterruptedException {
    Path started = scratch.resolve("helper-started");
    configure(globalConfig, "!f() { echo started > '" + forwardSlashes(started) + "'; sleep 600; }; f");
    AtomicReference<Throwable> thrown = new AtomicReference<>();
    Thread cloning = Thread.ofPlatform().start(() -> {
      try {
        Git.local().clone(url, scratch.resolve("clone")).close();
      } catch (Throwable e) {
        thrown.set(e);
      }
    });
    while (!Files.exists(started) && cloning.isAlive()) {
      Thread.sleep(10);
    }

    cloning.interrupt();
    cloning.join(Duration.ofMinutes(1));

    assertThat(cloning.isAlive()).isFalse();
    assertThat(thrown.get()).isInstanceOfSatisfying(GitException.class, e -> assertThat(e.isCancelled()).isTrue());
  }

  private Path storedCredentials(String password) {
    URI server = URI.create(url);
    Path store = scratch.resolve("stored-credentials");
    try {
      Files.writeString(
          store, server.getScheme() + "://" + USERNAME + ":" + password + "@" + server.getAuthority() + "\n");
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
    return store;
  }

  private void configure(Path config, String helper) {
    git(scratch, "config", "--file", config.toString(), "credential.helper", helper);
  }

  private static String forwardSlashes(Path path) {
    return path.toString().replace('\\', '/');
  }
}
