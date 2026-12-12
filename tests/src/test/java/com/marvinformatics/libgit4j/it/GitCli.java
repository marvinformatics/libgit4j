package com.marvinformatics.libgit4j.it;

import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Runs the git CLI for the fixtures, isolated from the user's and the system's git configuration, so
 * the integration tests compare libgit4j against real git repositories on any machine.
 */
final class GitCli {

  private static final Map<String, String> ISOLATED_ENV = createIsolatedEnv();

  private GitCli() {}

  static Map<String, String> isolatedEnv() {
    return ISOLATED_ENV;
  }

  private static Map<String, String> createIsolatedEnv() {
    try {
      Path globalConfig = Files.writeString(
          Files.createTempFile("libgit4j-gitconfig", ""), "[maintenance]\n\tauto = false\n[gc]\n\tauto = 0\n");
      Runtime.getRuntime().addShutdownHook(Thread.ofPlatform().unstarted(() -> deleteIfExists(globalConfig)));
      return Map.of(
          "GIT_AUTHOR_NAME", "libgit4j",
          "GIT_AUTHOR_EMAIL", "libgit4j@example.invalid",
          "GIT_COMMITTER_NAME", "libgit4j",
          "GIT_COMMITTER_EMAIL", "libgit4j@example.invalid",
          "GIT_CONFIG_NOSYSTEM", "1",
          "GIT_EDITOR", "true",
          "GIT_CONFIG_GLOBAL", globalConfig.toString());
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private static void deleteIfExists(Path file) {
    try {
      Files.deleteIfExists(file);
    } catch (IOException bestEffortAtExit) {
    }
  }

  static String git(Path workDir, String... args) {
    return gitWithInput(workDir, "", args);
  }

  static String gitWithInput(Path workDir, String input, String... args) {
    List<String> command = new ArrayList<>();
    command.add("git");
    command.addAll(List.of(args));
    ProcessBuilder builder = new ProcessBuilder(command).directory(workDir.toFile());
    builder.environment().remove("GIT_SEQUENCE_EDITOR");
    builder.environment().putAll(isolatedEnv());
    builder.redirectErrorStream(true);
    try {
      Process process = builder.start();
      AtomicReference<IOException> writeFailure = new AtomicReference<>();
      Thread writer =
          Thread.ofVirtual()
              .start(
                  () -> {
                    try (OutputStream stdin = process.getOutputStream()) {
                      stdin.write(input.getBytes(StandardCharsets.UTF_8));
                    } catch (IOException e) {
                      writeFailure.set(e);
                    }
                  });
      String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
      int exit = process.waitFor();
      writer.join();
      if (exit != 0) {
        throw new IllegalStateException(command + " failed with " + exit + ":\n" + output);
      }
      if (writeFailure.get() != null) {
        throw writeFailure.get();
      }
      return output.stripTrailing();
    } catch (IOException e) {
      throw new UncheckedIOException("Cannot run " + command, e);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException("Interrupted running " + command, e);
    }
  }
}
