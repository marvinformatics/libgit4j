package com.marvinformatics.libgit4j;

import static org.assertj.core.api.Assertions.assertThat;

import com.marvinformatics.libgit4j.CredentialHelper.Credential;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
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
  void leavesNoProcessAliveThatTheHelperStartedInTheBackground(@TempDir Path scratch) throws IOException {
    Path childPid = scratch.resolve("child-pid");
    String helper = "!f() { sleep 600 </dev/null >/dev/null 2>&1 & child=$!; "
        + "if test -r /proc/$child/winpid; then child=$(cat /proc/$child/winpid); fi; "
        + "echo $child > '" + childPid.toString().replace('\\', '/') + "'; "
        + "sleep 1; echo username=jane; echo password=s3cret; }; f";
    Map<String, String> environment = isolatedFrom(scratch, scratch.resolve("gitconfig"));

    Optional<Credential> credential =
        CredentialHelper.fill(URL, null, Map.of("credential.helper", helper), environment);
    Optional<ProcessHandle> child = ProcessHandle.of(Long.parseLong(Files.readString(childPid).strip()));
    try {
      assertThat(credential).isPresent();
      assertThat(child.filter(ProcessHandle::isAlive)).isEmpty();
    } finally {
      child.ifPresent(ProcessHandle::destroyForcibly);
    }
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
