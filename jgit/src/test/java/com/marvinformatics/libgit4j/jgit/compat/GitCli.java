package com.marvinformatics.libgit4j.jgit.compat;

import static java.nio.charset.StandardCharsets.UTF_8;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/// Builds fixtures and observes results with the git CLI, outside both implementations under test.
public final class GitCli {

  public record Result(int exitCode, String out, String err) {}

  private static final String DATE = "2026-12-10T09:00:00-03:00";

  private GitCli() {}

  public static String git(Path dir, String... args) {
    Result result = run(dir, args);
    if (result.exitCode() != 0) {
      throw new IllegalStateException("git " + String.join(" ", args) + " failed: " + result.err());
    }
    return result.out();
  }

  public static Result run(Path dir, String... args) {
    List<String> command = new ArrayList<>();
    command.add("git");
    command.addAll(List.of(args));
    ProcessBuilder builder = new ProcessBuilder(command).directory(dir.toFile());
    Map<String, String> env = builder.environment();
    env.put("GIT_CONFIG_GLOBAL", "/dev/null");
    env.put("GIT_CONFIG_NOSYSTEM", "1");
    env.put("GIT_AUTHOR_NAME", "Fixture");
    env.put("GIT_AUTHOR_EMAIL", "fixture@example.com");
    env.put("GIT_AUTHOR_DATE", DATE);
    env.put("GIT_COMMITTER_NAME", "Fixture");
    env.put("GIT_COMMITTER_EMAIL", "fixture@example.com");
    env.put("GIT_COMMITTER_DATE", DATE);
    try {
      Process process = builder.start();
      String out = new String(process.getInputStream().readAllBytes(), UTF_8).strip();
      String err = new String(process.getErrorStream().readAllBytes(), UTF_8).strip();
      return new Result(process.waitFor(), out, err);
    } catch (IOException e) {
      throw new IllegalStateException(e);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException(e);
    }
  }

  public static Path repository(Path dir, String objectFormat, Map<String, String> files) {
    try {
      Files.createDirectories(dir);
      git(dir, "init", "-q", "--object-format=" + objectFormat, "-b", "main");
      git(dir, "config", "uploadpack.allowReachableSHA1InWant", "true");
      git(dir, "config", "uploadpack.allowAnySHA1InWant", "true");
      commit(dir, files, "initial");
      return dir;
    } catch (IOException e) {
      throw new IllegalStateException(e);
    }
  }

  public static String commit(Path dir, Map<String, String> files, String message) {
    try {
      for (Map.Entry<String, String> file : files.entrySet()) {
        Path target = dir.resolve(file.getKey());
        Files.createDirectories(target.getParent());
        Files.writeString(target, file.getValue());
      }
      git(dir, "add", "-A");
      git(dir, "commit", "-q", "--no-gpg-sign", "--allow-empty", "-m", message);
      return git(dir, "rev-parse", "HEAD");
    } catch (IOException e) {
      throw new IllegalStateException(e);
    }
  }

  public static String addSubmodule(Path parent, String url, String path) {
    git(parent, "-c", "protocol.file.allow=always", "submodule", "add", "-q", url, path);
    git(parent, "commit", "-q", "--no-gpg-sign", "-m", "add " + path);
    return git(parent, "rev-parse", "HEAD");
  }

  public static List<String> files(Path worktree) {
    try (Stream<Path> walk = Files.walk(worktree)) {
      return walk.filter(Files::isRegularFile)
          .map(worktree::relativize)
          .map(Path::toString)
          .filter(p -> !p.equals(".git") && !p.startsWith(".git/") && !p.contains("/.git"))
          .sorted()
          .toList();
    } catch (IOException e) {
      throw new IllegalStateException(e);
    }
  }
}
