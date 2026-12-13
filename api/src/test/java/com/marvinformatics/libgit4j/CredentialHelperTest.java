package com.marvinformatics.libgit4j;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.entry;

import com.marvinformatics.libgit4j.CredentialHelper.Credential;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

/** Checks how {@link CredentialHelper} reads git's answer and what it refuses to ask. */
class CredentialHelperTest {

  private static final String URL = "https://example.com/repo.git";
  private static final String ANSWERING_HELPER = "!f() { echo username=jane; echo password=s3cret; }; f";

  @Test
  void readsTheUsernameAndPasswordOfGitsAnswer() {
    String answer = "protocol=https\nhost=example.com\nusername=jane\npassword=s3cret=token\ncapability[]=authtype\n";

    assertThat(CredentialHelper.parse(answer)).contains(new Credential("jane", "s3cret=token", answer));
    assertThat(CredentialHelper.parse("protocol=https\nhost=example.com\nusername=jane\n")).isEmpty();
  }

  @Test
  void neverShowsThePassword() {
    assertThat(new Credential("jane", "s3cret", "username=jane\npassword=s3cret\n"))
        .hasToString("Credential[username=jane, password=***]");
  }

  @Test
  void hasNoRequestForAUrlOrUsernameThatWouldAddALineToIt() {
    assertThat(CredentialHelper.request("https://example.com/\nhost=evil.example", null)).isEmpty();
    assertThat(CredentialHelper.request(URL, "jane\rpassword=x")).isEmpty();
    assertThat(CredentialHelper.request(URL, "jane\0")).isEmpty();
    assertThat(CredentialHelper.request(URL, "jane")).contains("url=" + URL + "\nusername=jane\n\n");
  }

  @Test
  void ignoresTheRepositoryThatGitDirAndGitWorkTreeName(@TempDir Path scratch)
      throws IOException, InterruptedException {
    Path globalConfig = Files.writeString(scratch.resolve("gitconfig"), "");
    Map<String, String> environment = isolatedFrom(scratch, globalConfig);
    Path repository = scratch.resolve("repository");
    git(environment, scratch, "init", "-q", repository.toString());
    configureHelper(environment, scratch, repository.resolve(".git").resolve("config"));
    environment.put("GIT_DIR", repository.resolve(".git").toString());
    environment.put("GIT_WORK_TREE", repository.toString());

    assertThat(CredentialHelper.fill(URL, null, Map.of(), environment)).isEmpty();

    configureHelper(environment, scratch, globalConfig);
    assertThat(CredentialHelper.fill(URL, null, Map.of(), environment))
        .hasValueSatisfying(credential -> assertThat(credential.password()).isEqualTo("s3cret"));
  }

  @Test
  void asksTheHelpersTheCallersConfigsNameAndKeepsTheInheritedConfigs(@TempDir Path scratch) {
    Map<String, String> environment = isolatedFrom(scratch, scratch.resolve("gitconfig"));
    Map<String, String> callers = Map.of("credential.helper", ANSWERING_HELPER);

    assertThat(CredentialHelper.fill(URL, null, Map.of(), environment)).isEmpty();
    assertThat(CredentialHelper.fill(URL, null, callers, environment))
        .hasValueSatisfying(credential -> assertThat(credential.username()).isEqualTo("jane"));

    environment.put("GIT_CONFIG_COUNT", "1");
    environment.put("GIT_CONFIG_KEY_0", "credential.helper");
    environment.put("GIT_CONFIG_VALUE_0", ANSWERING_HELPER);
    assertThat(CredentialHelper.fill(URL, null, Map.of("credential.useHttpPath", "false"), environment))
        .hasValueSatisfying(credential -> assertThat(credential.username()).isEqualTo("jane"));
  }

  @Test
  void leavesTheEnvironmentAloneWithoutConfigsOrWithAMalformedGitConfigCount() {
    Map<String, String> noConfigs = new HashMap<>();
    CredentialHelper.addConfigs(noConfigs, Map.of());
    assertThat(noConfigs).isEmpty();

    for (String count : List.of("many", "-1")) {
      Map<String, String> environment = new HashMap<>(Map.of("GIT_CONFIG_COUNT", count));
      CredentialHelper.addConfigs(environment, Map.of("credential.helper", "store"));
      assertThat(environment).containsExactly(entry("GIT_CONFIG_COUNT", count));
    }
  }

  @Test
  void stopsAHangingHelperAndTheProcessesUnderItWhenTheThreadIsInterrupted(@TempDir Path scratch)
      throws IOException, InterruptedException {
    Path childPid = scratch.resolve("child-pid");
    Path helperPid = scratch.resolve("helper-pid");
    String helper = "!f() { " + startSleepingChild(childPid) + " helper=$$; " + windowsPid("helper")
        + "echo $helper > '" + forwardSlashes(helperPid) + "'; exec sleep 600; }; f";
    Map<String, String> environment = isolatedFrom(scratch, scratch.resolve("gitconfig"));
    Map<String, String> configs = Map.of("credential.helper", helper);
    AtomicReference<Optional<Credential>> credential = new AtomicReference<>();
    Thread asking =
        Thread.ofPlatform().start(() -> credential.set(CredentialHelper.fill(URL, null, configs, environment)));
    long hanging = awaitPid(helperPid, asking);
    long child = Long.parseLong(Files.readString(childPid).strip());
    try {
      long interrupted = System.nanoTime();
      asking.interrupt();
      asking.join(Duration.ofMinutes(1));
      Duration abandoning = Duration.ofNanos(System.nanoTime() - interrupted);

      assertThat(asking.isAlive()).isFalse();
      assertThat(abandoning).as("the time to abandon the call").isLessThan(Duration.ofSeconds(5));
      assertThat(credential.get()).isEmpty();
      assertThat(exitsWithin(hanging, Duration.ofSeconds(10)))
          .as("the hanging helper %d exits once killed", hanging)
          .isTrue();
      if (!OS.WINDOWS.isCurrentOs()) {
        assertThat(exitsWithin(child, Duration.ofSeconds(10)))
            .as("the helper's background child %d exits once killed", child)
            .isTrue();
      }
    } finally {
      ProcessHandle.of(hanging).ifPresent(ProcessHandle::destroyForcibly);
      ProcessHandle.of(child).ifPresent(ProcessHandle::destroyForcibly);
    }
  }

  @Test
  void leavesTheDaemonAHelperStartsRunningOnceApproveCompletes(@TempDir Path scratch)
      throws IOException, InterruptedException {
    Path daemonPid = scratch.resolve("daemon-pid");
    String helper = "!f() { if test \"$1\" = store; then " + startSleepingChild(daemonPid) + " fi; }; f";
    Map<String, String> environment = isolatedFrom(scratch, scratch.resolve("gitconfig"));
    Credential credential =
        new Credential("jane", "s3cret", "protocol=https\nhost=example.com\nusername=jane\npassword=s3cret\n");

    CredentialHelper.approve(credential, Map.of("credential.helper", helper), environment);
    long daemon = Long.parseLong(Files.readString(daemonPid).strip());
    try {
      assertThat(isRunning(daemon)).as("the helper's daemon %d is running", daemon).isTrue();
    } finally {
      ProcessHandle.of(daemon).ifPresent(ProcessHandle::destroyForcibly);
    }
  }

  private static String startSleepingChild(Path pidFile) {
    return "sleep 600 </dev/null >/dev/null 2>&1 & child=$!; " + windowsPid("child")
        + "echo $child > '" + forwardSlashes(pidFile) + "';";
  }

  private static String windowsPid(String variable) {
    String winpid = "/proc/$" + variable + "/winpid";
    return "if test -r " + winpid + "; then " + variable + "=$(cat " + winpid + "); fi; ";
  }

  private static String forwardSlashes(Path path) {
    return path.toString().replace('\\', '/');
  }

  private static long awaitPid(Path pidFile, Thread whileAlive) throws IOException, InterruptedException {
    while (whileAlive.isAlive() && (!Files.exists(pidFile) || !Files.readString(pidFile).endsWith("\n"))) {
      Thread.sleep(10);
    }
    return Long.parseLong(Files.readString(pidFile).strip());
  }

  private static boolean exitsWithin(long pid, Duration timeout) throws IOException, InterruptedException {
    Optional<ProcessHandle> handle = ProcessHandle.of(pid).filter(ProcessHandle::isAlive);
    if (handle.isEmpty() || !isRunning(pid)) {
      return true;
    }
    try {
      handle.get().onExit().get(timeout.toMillis(), TimeUnit.MILLISECONDS);
      return true;
    } catch (ExecutionException | TimeoutException e) {
      return !isRunning(pid);
    }
  }

  private static boolean isRunning(long pid) throws IOException {
    Path stat = Path.of("/proc", Long.toString(pid), "stat");
    boolean zombie = Files.exists(stat) && Files.readString(stat).replaceFirst("^.*\\) ", "").startsWith("Z");
    return !zombie && ProcessHandle.of(pid).filter(ProcessHandle::isAlive).isPresent();
  }

  private static Map<String, String> isolatedFrom(Path home, Path globalConfig) {
    Map<String, String> environment = new HashMap<>(System.getenv());
    environment.keySet().removeIf(name -> name.toUpperCase(Locale.ROOT).startsWith("GIT_"));
    environment.put("GIT_CONFIG_NOSYSTEM", "1");
    environment.put("GIT_CONFIG_GLOBAL", globalConfig.toString());
    environment.put("HOME", home.toString());
    environment.put("XDG_CONFIG_HOME", home.toString());
    return environment;
  }

  private static void configureHelper(Map<String, String> environment, Path directory, Path config)
      throws IOException, InterruptedException {
    git(environment, directory, "config", "--file", config.toString(), "credential.helper", ANSWERING_HELPER);
  }

  private static void git(Map<String, String> environment, Path directory, String... arguments)
      throws IOException, InterruptedException {
    List<String> command = new ArrayList<>(List.of("git"));
    command.addAll(List.of(arguments));
    ProcessBuilder builder = new ProcessBuilder(command).directory(directory.toFile()).inheritIO();
    builder.environment().clear();
    builder.environment().putAll(environment);
    assertThat(builder.start().waitFor()).as("exit status of %s", command).isZero();
  }
}
