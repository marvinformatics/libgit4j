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
 * HTTP(S) URL. It runs in an empty directory that no repository encloses, so only the global, XDG,
 * system and ProgramData config levels choose the helpers, never a repository's own config. git
 * neither prompts on the terminal nor runs an {@code askpass} program, and Git Credential Manager is
 * told never to interact; a helper's own UI, such as the macOS keychain's access dialog, is beyond
 * its reach. An interrupted thread stops it and every process it started, and gets no credentials.
 */
final class CredentialHelper {

  private static final Logger LOG = System.getLogger("com.marvinformatics.libgit4j");
  private static final Duration EXIT_TIMEOUT = Duration.ofSeconds(10);
  private static final List<String> COMMAND = List.of("git", "-c", "core.askPass=", "credential", "fill");
  private static final List<String> REPOSITORY_VARIABLES =
      List.of("GIT_DIR", "GIT_WORK_TREE", "GIT_COMMON_DIR", "GIT_INDEX_FILE", "GIT_ASKPASS", "SSH_ASKPASS");
  private static final Map<String, String> NON_INTERACTIVE =
      Map.of("GIT_TERMINAL_PROMPT", "0", "GCM_INTERACTIVE", "never", "GCM_GUI_PROMPT", "false");

  record Credential(String username, String password) {

    @Override
    public String toString() {
      return "Credential[username=" + username + ", password=***]";
    }
  }

  private CredentialHelper() {}

  static Optional<Credential> fill(String url, String username) {
    return fill(url, username, System.getenv());
  }

  static Optional<Credential> fill(String url, String username, Map<String, String> inherited) {
    Optional<String> request = request(url, username);
    if (request.isEmpty()) {
      return Optional.empty();
    }
    Path outsideAnyRepository;
    try {
      outsideAnyRepository = Files.createTempDirectory("libgit4j-credential");
    } catch (IOException e) {
      throw new UncheckedIOException("Cannot create a directory to run git credential fill in", e);
    }
    try {
      return run(request.get(), outsideAnyRepository, inherited);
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

  private static Optional<Credential> run(String request, Path directory, Map<String, String> inherited) {
    ProcessBuilder builder = new ProcessBuilder(COMMAND).directory(directory.toFile()).redirectError(Redirect.DISCARD);
    Map<String, String> environment = builder.environment();
    environment.clear();
    environment.putAll(inherited);
    REPOSITORY_VARIABLES.forEach(environment::remove);
    environment.putAll(NON_INTERACTIVE);
    environment.put("GIT_CEILING_DIRECTORIES", directory.getParent().toString());
    Process process;
    try {
      process = builder.start();
    } catch (IOException noGit) {
      return Optional.empty();
    }
    try {
      CompletableFuture<String> stdout = readInBackground(process.getInputStream());
      try (OutputStream stdin = process.getOutputStream()) {
        stdin.write(request.getBytes(StandardCharsets.UTF_8));
      } catch (IOException exitedEarly) {
        return Optional.empty();
      }
      return process.waitFor() == 0 ? parse(stdout.get()) : Optional.empty();
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      return Optional.empty();
    } catch (ExecutionException unreadable) {
      return Optional.empty();
    } finally {
      stop(process);
    }
  }

  private static void stop(Process process) {
    List<ProcessHandle> started = Stream.concat(process.descendants(), Stream.of(process.toHandle())).toList();
    started.forEach(ProcessHandle::destroyForcibly);
    boolean interrupted = Thread.interrupted();
    try {
      CompletableFuture.allOf(started.stream().map(ProcessHandle::onExit).toArray(CompletableFuture[]::new))
          .get(EXIT_TIMEOUT.toMillis(), TimeUnit.MILLISECONDS);
    } catch (InterruptedException e) {
      interrupted = true;
    } catch (ExecutionException | TimeoutException e) {
      LOG.log(Level.WARNING, "git credential fill did not exit within {0}: {1}", EXIT_TIMEOUT, e);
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
    return username == null || password == null ? Optional.empty() : Optional.of(new Credential(username, password));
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
