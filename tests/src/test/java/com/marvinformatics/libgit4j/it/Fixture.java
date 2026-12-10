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
 * Repositories served over smart HTTP by {@code git http-backend}, one set per object format.
 *
 * <pre>
 * main:    one - two - three
 * feature:        \- feature
 * (none):         \- unreachable   (its branch was deleted on the server)
 * </pre>
 *
 * {@code <format>.git} allows fetching any id; {@code <format>-strict.git} uses git's defaults;
 * {@code <format>-private.git} needs basic auth; {@code <format>-parent.git} has submodule {@code
 * lib} pointing at {@code <format>-child.git}, and {@code <format>-child-mirror.git} is a copy.
 */
final class Fixture implements AutoCloseable {

  static final String USERNAME = "x-access-token";
  static final String PASSWORD = "s3cret-token";

  record History(String middle, String tip, String feature, String unreachable) {}

  private final Map<ObjectFormat, History> histories = new EnumMap<>(ObjectFormat.class);
  private final GitHttpBackend server;

  Fixture(Path root) throws IOException {
    Path served = Files.createDirectories(root.resolve("served"));
    server = new GitHttpBackend(served, root.resolve("http-backend.log"));
    for (ObjectFormat format : ObjectFormat.values()) {
      String name = name(format);
      Path work = root.resolve("work-" + name);
      git(root, "init", "-q", "--object-format=" + name, "-b", "main", work.toString());
      commit(work, "one");
      String middle = commit(work, "two");
      String tip = commit(work, "three");
      git(work, "checkout", "-q", "-b", "feature", middle);
      String feature = commit(work, "feature");
      git(work, "checkout", "-q", "-b", "side", middle);
      String unreachable = commit(work, "side");
      git(work, "checkout", "-q", "main");
      histories.put(format, new History(middle, tip, feature, unreachable));

      Path permissive = bareCopy(work, served.resolve(repository(format)));
      git(permissive, "config", "uploadpack.allowReachableSHA1InWant", "true");
      git(permissive, "config", "uploadpack.allowAnySHA1InWant", "true");
      bareCopy(work, served.resolve(strictRepository(format)));
      bareCopy(work, served.resolve(privateRepository(format)));
      server.requireBasicAuth(privateRepository(format), USERNAME, PASSWORD);

      bareCopy(work, served.resolve(childRepository(format)));
      bareCopy(work, served.resolve(childMirrorRepository(format)));
      Path parentWork = root.resolve("parent-" + name);
      git(root, "init", "-q", "--object-format=" + name, "-b", "main", parentWork.toString());
      commit(parentWork, "readme");
      git(parentWork, "submodule", "add", "-q", url(childRepository(format)), "lib");
      git(parentWork, "commit", "-q", "-m", "add lib");
      git(root, "clone", "-q", "--bare", "--no-local", parentWork.toString(),
          served.resolve(parentRepository(format)).toString());
    }
  }

  GitHttpBackend server() {
    return server;
  }

  History history(ObjectFormat format) {
    return histories.get(format);
  }

  String url(String repository) {
    return server.url(repository);
  }

  static String repository(ObjectFormat format) {
    return name(format) + ".git";
  }

  static String strictRepository(ObjectFormat format) {
    return name(format) + "-strict.git";
  }

  static String privateRepository(ObjectFormat format) {
    return name(format) + "-private.git";
  }

  static String parentRepository(ObjectFormat format) {
    return name(format) + "-parent.git";
  }

  static String childRepository(ObjectFormat format) {
    return name(format) + "-child.git";
  }

  static String childMirrorRepository(ObjectFormat format) {
    return name(format) + "-child-mirror.git";
  }

  @Override
  public void close() {
    server.close();
  }

  private static String name(ObjectFormat format) {
    return format.name().toLowerCase(Locale.ROOT);
  }

  private static Path bareCopy(Path work, Path bare) {
    git(work.getParent(), "clone", "-q", "--bare", "--no-local", work.toString(), bare.toString());
    if (!git(bare, "branch", "--list", "side").isEmpty()) {
      git(bare, "update-ref", "-d", "refs/heads/side");
    }
    return bare;
  }

  private static String commit(Path work, String name) {
    try {
      Files.writeString(work.resolve(name), name + "\n");
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
    git(work, "add", name);
    git(work, "commit", "-q", "-m", name);
    return git(work, "rev-parse", "HEAD");
  }
}
