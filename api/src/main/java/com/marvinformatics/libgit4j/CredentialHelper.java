package com.marvinformatics.libgit4j;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.lang.ProcessBuilder.Redirect;
import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.stream.Stream;

/**
 * git's credential helpers, asked through {@code git credential fill} as the git CLI asks them for an
 * HTTP(S) URL, and told through {@code approve} or {@code reject} whether the server took the answer.
 * It runs in an empty directory that no repository encloses, so only the global, XDG, system and
 * ProgramData config levels and the caller's {@code GitBuilder.withConfigs}, passed as {@code
 * GIT_CONFIG_COUNT} entries, choose the helpers, never a repository's own config. git
 * neither prompts on the terminal nor runs an {@code askpass} program, and Git Credential Manager is
 * told never to interact; a helper's own UI, such as the macOS keychain's access dialog, is beyond
 * its reach. An interrupted thread stops it and the processes under it, and gets no credentials; on
 * Windows, a process that Git for Windows' shell starts in the background is no longer under it and
 * keeps running. A call that completes leaves a helper's background processes, such as a cache
 * daemon, running, as the git CLI does.
 */
final class CredentialHelper {

  private static final Logger LOG = System.getLogger("com.marvinformatics.libgit4j");
  private static final Duration EXIT_TIMEOUT = Duration.ofSeconds(10);
  private static final boolean KILLED_DESCENDANTS_EXIT_WITHOUT_A_REAPER =
      System.getProperty("os.name").startsWith("Windows");
  private static final List<String> COMMAND = List.of("git", "-c", "core.askPass=", "credential");
  private static final List<String> REPOSITORY_VARIABLES =
      List.of("GIT_DIR", "GIT_WORK_TREE", "GIT_COMMON_DIR", "GIT_INDEX_FILE", "GIT_ASKPASS", "SSH_ASKPASS");
  private static final Map<String, String> NON_INTERACTIVE =
      Map.of("GIT_TERMINAL_PROMPT", "0", "GCM_INTERACTIVE", "never", "GCM_GUI_PROMPT", "false");

  record Credential(String username, String password, String answer) {

    @Override
    public String toString() {
      return "Credential[username=" + username + ", password=***]";
    }
  }

  private CredentialHelper() {}

  static Optional<Credential> fill(String url, String username, Map<String, String> configs) {
    return fill(url, username, configs, System.getenv());
  }

  static Optional<Credential> fill(
      String url, String username, Map<String, String> configs, Map<String, String> inherited) {
    return request(url, username)
        .flatMap(request -> run("fill", request, configs, inherited))
        .flatMap(CredentialHelper::parse);
  }

  static void approve(Credential credential, Map<String, String> configs) {
    approve(credential, configs, System.getenv());
  }

  static void approve(Credential credential, Map<String, String> configs, Map<String, String> inherited) {
    tell("approve", credential, configs, inherited);
  }

  static void reject(Credential credential, Map<String, String> configs) {
    tell("reject", credential, configs, System.getenv());
  }

  private static void tell(
      String action, Credential credential, Map<String, String> configs, Map<String, String> inherited) {
    try {
      run(action, credential.answer() + "\n", configs, inherited);
    } catch (RuntimeException e) {
      LOG.log(Level.WARNING, "git credential {0} failed: {1}", action, e);
    }
  }

  private static Optional<String> run(
      String action, String input, Map<String, String> configs, Map<String, String> inherited) {
    Path outsideAnyRepository;
    try {
      outsideAnyRepository = Files.createTempDirectory("libgit4j-credential");
    } catch (IOException e) {
      throw new UncheckedIOException("Cannot create a directory to run git credential " + action + " in", e);
    }
    try {
      return run(action, input, configs, outsideAnyRepository, inherited);
    } finally {
      deleteOrWarn(outsideAnyRepository);
    }
  }

  static Optional<String> request(String url, String username) {
    if (breaksALine(url) || (username != null && breaksALine(username))) {
      return Optional.empty();
    }
    String user = username == null ? "" : "username=" + username + "\n";
    return Optional.of("url=" + Urls.anonymize(url) + "\n" + user + "\n");
  }

  private static void deleteOrWarn(Path directory) {
    try {
      Files.deleteIfExists(directory);
    } catch (IOException e) {
      LOG.log(Level.WARNING, "Cannot delete {0}: {1}", directory, e);
    }
  }

  private static boolean breaksALine(String value) {
    return value.chars().anyMatch(c -> c == '\n' || c == '\r' || c == '\0');
  }

  private static Optional<String> run(
      String action, String input, Map<String, String> configs, Path directory, Map<String, String> inherited) {
    List<String> command = new ArrayList<>(COMMAND);
    command.add(action);
    ProcessBuilder builder = new ProcessBuilder(command).directory(directory.toFile()).redirectError(Redirect.DISCARD);
    Map<String, String> environment = builder.environment();
    environment.clear();
    environment.putAll(inherited);
    REPOSITORY_VARIABLES.forEach(environment::remove);
    environment.putAll(NON_INTERACTIVE);
    environment.put("GIT_CEILING_DIRECTORIES", directory.getParent().toString());
    addConfigs(environment, configs);
    Process process;
    try {
      process = builder.start();
    } catch (IOException noGit) {
      return Optional.empty();
    }
    try {
      CompletableFuture<String> stdout = readInBackground(process.getInputStream());
      try (OutputStream stdin = process.getOutputStream()) {
        stdin.write(input.getBytes(StandardCharsets.UTF_8));
      } catch (IOException exitedEarly) {
        return Optional.empty();
      }
      return process.waitFor() == 0 ? Optional.of(stdout.get()) : Optional.empty();
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      return Optional.empty();
    } catch (ExecutionException unreadable) {
      return Optional.empty();
    } finally {
      if (process.isAlive()) {
        abandon(process);
      }
    }
  }

  static void addConfigs(Map<String, String> environment, Map<String, String> configs) {
    if (configs.isEmpty()) {
      return;
    }
    int count;
    try {
      count = Integer.parseInt(environment.getOrDefault("GIT_CONFIG_COUNT", "0"));
    } catch (NumberFormatException malformed) {
      return;
    }
    if (count < 0) {
      return;
    }
    for (Map.Entry<String, String> config : configs.entrySet()) {
      environment.put("GIT_CONFIG_KEY_" + count, config.getKey());
      environment.put("GIT_CONFIG_VALUE_" + count, config.getValue());
      count++;
    }
    environment.put("GIT_CONFIG_COUNT", Integer.toString(count));
  }

  private static void abandon(Process process) {
    List<ProcessHandle> started = Stream.concat(process.descendants(), Stream.of(process.toHandle())).toList();
    started.forEach(ProcessHandle::destroyForcibly);
    List<ProcessHandle> awaited = KILLED_DESCENDANTS_EXIT_WITHOUT_A_REAPER ? started : List.of(process.toHandle());
    boolean interrupted = Thread.interrupted();
    try {
      CompletableFuture.allOf(awaited.stream().map(ProcessHandle::onExit).toArray(CompletableFuture[]::new))
          .get(EXIT_TIMEOUT.toMillis(), TimeUnit.MILLISECONDS);
    } catch (InterruptedException e) {
      interrupted = true;
    } catch (ExecutionException | TimeoutException e) {
      LOG.log(Level.WARNING, "git credential did not exit within {0}: {1}", EXIT_TIMEOUT, e);
    } finally {
      if (interrupted) {
        Thread.currentThread().interrupt();
      }
    }
  }

  static Optional<Credential> parse(String answer) {
    String username = null;
    String password = null;
    for (String line : answer.lines().toList()) {
      if (line.startsWith("username=")) {
        username = line.substring("username=".length());
      } else if (line.startsWith("password=")) {
        password = line.substring("password=".length());
      }
    }
    return username == null || password == null
        ? Optional.empty()
        : Optional.of(new Credential(username, password, answer));
  }

  private static CompletableFuture<String> readInBackground(InputStream stream) {
    CompletableFuture<String> read = new CompletableFuture<>();
    Thread.ofVirtual().start(() -> {
      try (stream) {
        read.complete(new String(stream.readAllBytes(), StandardCharsets.UTF_8));
      } catch (IOException e) {
        read.completeExceptionally(e);
      }
    });
    return read;
  }
}
