package com.marvinformatics.libgit4j;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

/**
 * git's credential helpers, asked through {@code git credential fill} as the git CLI asks them for an
 * HTTP(S) URL. It runs in an empty directory that no repository encloses, so only the global, XDG,
 * system and ProgramData config levels choose the helpers, never a repository's own config. It never
 * prompts: the terminal and {@code askpass} programs are turned off, so without a helper that answers
 * there are no credentials.
 */
final class CredentialHelper {

  private static final List<String> COMMAND = List.of("git", "-c", "core.askPass=", "credential", "fill");
  private static final List<String> REPOSITORY_VARIABLES =
      List.of("GIT_DIR", "GIT_WORK_TREE", "GIT_COMMON_DIR", "GIT_INDEX_FILE", "GIT_ASKPASS", "SSH_ASKPASS");

  record Credential(String username, String password) {

    @Override
    public String toString() {
      return "Credential[username=" + username + ", password=***]";
    }
  }

  private CredentialHelper() {}

  static Optional<Credential> fill(String url, String username) {
    if (breaksALine(url) || (username != null && breaksALine(username))) {
      return Optional.empty();
    }
    String request = "url=" + Urls.anonymize(url) + "\n" + (username == null ? "" : "username=" + username + "\n");
    try {
      Path outsideAnyRepository = Files.createTempDirectory("libgit4j-credential");
      try {
        return run(request + "\n", outsideAnyRepository);
      } finally {
        Files.delete(outsideAnyRepository);
      }
    } catch (IOException e) {
      throw new UncheckedIOException("Cannot run git credential fill in a directory of its own", e);
    }
  }

  private static boolean breaksALine(String value) {
    return value.chars().anyMatch(c -> c == '\n' || c == '\r' || c == '\0');
  }

  private static Optional<Credential> run(String request, Path directory) {
    ProcessBuilder builder = new ProcessBuilder(COMMAND).directory(directory.toFile());
    Map<String, String> environment = builder.environment();
    REPOSITORY_VARIABLES.forEach(environment::remove);
    environment.put("GIT_TERMINAL_PROMPT", "0");
    environment.put("GIT_CEILING_DIRECTORIES", directory.getParent().toString());
    Process process;
    try {
      process = builder.start();
    } catch (IOException noGit) {
      return Optional.empty();
    }
    try {
      CompletableFuture<String> stdout = readInBackground(process.getInputStream());
      readInBackground(process.getErrorStream());
      try (OutputStream stdin = process.getOutputStream()) {
        stdin.write(request.getBytes(StandardCharsets.UTF_8));
      } catch (IOException exitedEarly) {
        return Optional.empty();
      }
      String answer = stdout.join();
      return process.waitFor() == 0 ? parse(answer) : Optional.empty();
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw Native.newInterruptCancellationException();
    } finally {
      process.destroy();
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
        read.complete("");
      }
    });
    return read;
  }
}
