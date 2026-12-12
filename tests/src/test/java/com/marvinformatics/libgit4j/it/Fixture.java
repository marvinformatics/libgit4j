package com.marvinformatics.libgit4j.it;

import static com.marvinformatics.libgit4j.it.GitCli.git;

import com.marvinformatics.libgit4j.ObjectFormat;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;

/**
 * Repositories served over smart HTTP by {@code git http-backend}, one set for each object format.
 *
 * <pre>
 * main:    one - two - three
 * feature:        \- feature
 * (none):         \- unreachable   (its branch was deleted on the server)
 * </pre>
 *
 * <ul>
 *   <li>{@code <format>.git} allows fetching any id;
 *   <li>{@code <format>-strict.git} uses git's default {@code uploadpack} settings;
 *   <li>{@code <format>-private.git} needs basic auth;
 *   <li>{@code <format>-superproject.git} has a submodule {@code lib} pointing at {@code
 *       <format>-submodule.git};
 *   <li>{@code <format>-submodule-mirror.git} is a copy of {@code <format>-submodule.git}.
 * </ul>
 */
final class Fixture implements AutoCloseable {

  static final String USERNAME = "x-access-token";
  static final String PASSWORD = "s3cret-token";

  /**
   * The commit ids of one object format's history.
   *
   * @param middle commit {@code two}
   * @param tip commit {@code three}, the tip of {@code main}
   * @param feature the tip of {@code feature}
   * @param unreachable a commit no served ref reaches
   */
  record History(String middle, String tip, String feature, String unreachable) {}

  private final Map<ObjectFormat, History> histories = new EnumMap<>(ObjectFormat.class);
  private final Path served;
  private final Path serverLog;
  private final GitHttpBackend server;

  Fixture(Path root) throws IOException {
    served = Files.createDirectories(root.resolve("served"));
    serverLog = root.resolve("http-backend.log");
    server = startOwnServer();
    for (ObjectFormat format : ObjectFormat.values()) {
      String formatName = toGitObjectFormat(format);
      Path workTree = root.resolve("work-" + formatName);
      git(root, "init", "-q", "--object-format=" + formatName, "-b", "main", workTree.toString());
      commitNewFile(workTree, "one");
      String middle = commitNewFile(workTree, "two");
      String tip = commitNewFile(workTree, "three");
      git(workTree, "checkout", "-q", "-b", "feature", middle);
      String feature = commitNewFile(workTree, "feature");
      git(workTree, "checkout", "-q", "-b", "side", middle);
      String unreachable = commitNewFile(workTree, "side");
      git(workTree, "checkout", "-q", "main");
      histories.put(format, new History(middle, tip, feature, unreachable));

      Path permissive = cloneBareWithoutSideBranch(workTree, served.resolve(permissiveRepositoryName(format)));
      git(permissive, "config", "uploadpack.allowReachableSHA1InWant", "true");
      git(permissive, "config", "uploadpack.allowAnySHA1InWant", "true");
      cloneBareWithoutSideBranch(workTree, served.resolve(strictRepositoryName(format)));
      cloneBareWithoutSideBranch(workTree, served.resolve(privateRepositoryName(format)));

      cloneBareWithoutSideBranch(workTree, served.resolve(submoduleRepositoryName(format)));
      cloneBareWithoutSideBranch(workTree, served.resolve(submoduleMirrorRepositoryName(format)));
      Path superprojectWorkTree = root.resolve("superproject-" + formatName);
      git(root, "init", "-q", "--object-format=" + formatName, "-b", "main", superprojectWorkTree.toString());
      commitNewFile(superprojectWorkTree, "readme");
      git(superprojectWorkTree, "submodule", "add", "-q", url(submoduleRepositoryName(format)), "lib");
      git(superprojectWorkTree, "commit", "-q", "-m", "add lib");
      git(root, "clone", "-q", "--bare", "--no-local", superprojectWorkTree.toString(),
          served.resolve(superprojectRepositoryName(format)).toString());
    }
  }

  GitHttpBackend server() {
    return server;
  }

  GitHttpBackend startOwnServer() throws IOException {
    GitHttpBackend started = new GitHttpBackend(served, serverLog);
    for (ObjectFormat format : ObjectFormat.values()) {
      started.requireBasicAuth(privateRepositoryName(format), USERNAME, PASSWORD);
    }
    return started;
  }

  History history(ObjectFormat format) {
    return histories.get(format);
  }

  String url(String repositoryName) {
    return server.url(repositoryName);
  }

  Path localPath(String repositoryName) {
    return served.resolve(repositoryName);
  }

  static String permissiveRepositoryName(ObjectFormat format) {
    return toGitObjectFormat(format) + ".git";
  }

  static String strictRepositoryName(ObjectFormat format) {
    return toGitObjectFormat(format) + "-strict.git";
  }

  static String privateRepositoryName(ObjectFormat format) {
    return toGitObjectFormat(format) + "-private.git";
  }

  static String superprojectRepositoryName(ObjectFormat format) {
    return toGitObjectFormat(format) + "-superproject.git";
  }

  static String submoduleRepositoryName(ObjectFormat format) {
    return toGitObjectFormat(format) + "-submodule.git";
  }

  static String submoduleMirrorRepositoryName(ObjectFormat format) {
    return toGitObjectFormat(format) + "-submodule-mirror.git";
  }

  @Override
  public void close() {
    server.close();
  }

  private static String toGitObjectFormat(ObjectFormat format) {
    return format.name().toLowerCase(Locale.ROOT);
  }

  private static Path cloneBareWithoutSideBranch(Path workTree, Path bareRepository) {
    git(workTree.getParent(), "clone", "-q", "--bare", "--no-local", workTree.toString(), bareRepository.toString());
    if (!git(bareRepository, "branch", "--list", "side").isEmpty()) {
      git(bareRepository, "update-ref", "-d", "refs/heads/side");
    }
    return bareRepository;
  }

  private static String commitNewFile(Path workTree, String fileName) {
    try {
      Files.writeString(workTree.resolve(fileName), fileName + "\n");
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
    git(workTree, "add", fileName);
    git(workTree, "commit", "-q", "-m", fileName);
    return git(workTree, "rev-parse", "HEAD");
  }
}
