package com.marvinformatics.libgit4j.lfs;

import com.marvinformatics.libgit4j.Blob;
import com.marvinformatics.libgit4j.Commit;
import com.marvinformatics.libgit4j.Config;
import com.marvinformatics.libgit4j.ObjectType;
import com.marvinformatics.libgit4j.Oid;
import com.marvinformatics.libgit4j.Repository;
import com.marvinformatics.libgit4j.Tree;
import com.marvinformatics.libgit4j.TreeWalkMode;
import com.marvinformatics.libgit4j.TreeWalkResult;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Whether any gitattributes a push could be filtered by say {@code filter=lfs}: the {@code
 * .gitattributes} files of the pushed commits, the repository's {@code info/attributes} and the
 * user's {@code core.attributesFile}. When none do, a push has no LFS objects to look for.
 */
final class Attributes {

  private static final String GITATTRIBUTES = ".gitattributes";
  private static final Pattern FILTER_LFS = Pattern.compile("(?:^|\\s)filter=lfs(?:\\s|$)", Pattern.MULTILINE);

  private Attributes() {}

  static boolean mentionLfs(Repository repository, List<Oid> commits) {
    return Stream.concat(Stream.of(repository.commonDir().resolve("info/attributes")), userAttributesFile(repository).stream())
            .anyMatch(Attributes::fileMentionsLfs)
        || commits.stream().anyMatch(commit -> treeMentionsLfs(repository, commit));
  }

  private static boolean treeMentionsLfs(Repository repository, Oid commitId) {
    boolean[] found = {false};
    try (Commit commit = repository.findCommit(commitId);
        Tree tree = commit.tree()) {
      tree.walk(
          TreeWalkMode.PRE_ORDER,
          (root, entry) -> {
            if (entry.type() == ObjectType.BLOB && entry.name().equals(GITATTRIBUTES)) {
              try (Blob blob = repository.findBlob(entry.id())) {
                found[0] = mentionsLfs(blob.content());
              }
            }
            return found[0] ? TreeWalkResult.ABORT : TreeWalkResult.OK;
          });
    }
    return found[0];
  }

  private static Optional<Path> userAttributesFile(Repository repository) {
    Optional<String> configured;
    try (Config config = repository.config()) {
      configured = config.get("core.attributesFile");
    }
    Path home = Path.of(System.getProperty("user.home"));
    if (configured.isPresent()) {
      String path = configured.get();
      return Optional.of(path.startsWith("~/") ? home.resolve(path.substring(2)) : Path.of(path));
    }
    String xdg = System.getenv("XDG_CONFIG_HOME");
    Path configHome = xdg == null || xdg.isEmpty() ? home.resolve(".config") : Path.of(xdg);
    return Optional.of(configHome.resolve("git/attributes"));
  }

  private static boolean fileMentionsLfs(Path file) {
    try {
      return Files.isRegularFile(file) && mentionsLfs(Files.readAllBytes(file));
    } catch (IOException e) {
      throw new UncheckedIOException("cannot read " + file, e);
    }
  }

  static boolean mentionsLfs(byte[] attributes) {
    return FILTER_LFS.matcher(new String(attributes, StandardCharsets.UTF_8)).find();
  }
}
