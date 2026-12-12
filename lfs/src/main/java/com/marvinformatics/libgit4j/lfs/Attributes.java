package com.marvinformatics.libgit4j.lfs;

import com.marvinformatics.libgit4j.Blob;
import com.marvinformatics.libgit4j.Commit;
import com.marvinformatics.libgit4j.Config;
import com.marvinformatics.libgit4j.ConfigLevel;
import com.marvinformatics.libgit4j.Libgit4j;
import com.marvinformatics.libgit4j.ObjectType;
import com.marvinformatics.libgit4j.Oid;
import com.marvinformatics.libgit4j.Repository;
import com.marvinformatics.libgit4j.Tree;
import com.marvinformatics.libgit4j.TreeWalkMode;
import com.marvinformatics.libgit4j.TreeWalkResult;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Whether any gitattributes a push could be filtered by say {@code filter=lfs}, found where libgit2
 * finds them: the {@code .gitattributes} files of every pushed commit, the repository's {@code
 * info/attributes}, the user's attributes file and the system one. When none do, a push has no LFS
 * objects to look for.
 */
final class Attributes {

  private static final String GITATTRIBUTES = ".gitattributes";
  private static final Pattern FILTER_LFS = Pattern.compile("(?:^|\\s)filter=lfs(?:\\s|$)", Pattern.MULTILINE);

  private Attributes() {}

  static boolean mentionLfs(Repository repository, List<Oid> commits) throws IOException {
    Optional<String> configured;
    try (Config config = repository.config()) {
      configured = config.get("core.attributesFile");
    }
    boolean underLibgit2sHomeDirectoryWhichLibgit4jCannotRead = configured.filter(path -> path.startsWith("~")).isPresent();
    if (underLibgit2sHomeDirectoryWhichLibgit4jCannotRead) {
      return true;
    }
    List<Path> files = new ArrayList<>();
    files.add(repository.commonDir().resolve("info/attributes"));
    configured.map(Path::of).or(() -> firstExisting(ConfigLevel.XDG, "attributes")).ifPresent(files::add);
    firstExisting(ConfigLevel.SYSTEM, "gitattributes").ifPresent(files::add);
    for (Path file : files) {
      if (Files.isRegularFile(file) && mentionsLfs(Files.readAllBytes(file))) {
        return true;
      }
    }
    Set<Oid> visited = new HashSet<>();
    for (Oid commit : commits) {
      if (treeMentionsLfs(repository, commit, visited)) {
        return true;
      }
    }
    return false;
  }

  private static boolean treeMentionsLfs(Repository repository, Oid commitId, Set<Oid> visited) {
    boolean[] found = {false};
    try (Commit commit = repository.findCommit(commitId);
        Tree tree = commit.tree()) {
      if (!visited.add(tree.id())) {
        return false;
      }
      tree.walk(
          TreeWalkMode.PRE_ORDER,
          (root, entry) -> {
            if (!visited.add(entry.id())) {
              return TreeWalkResult.SKIP;
            }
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

  private static Optional<Path> firstExisting(ConfigLevel level, String name) {
    return Libgit4j.configSearchPath(level).stream().map(directory -> directory.resolve(name)).filter(Files::isRegularFile).findFirst();
  }

  static boolean mentionsLfs(byte[] attributes) {
    return FILTER_LFS.matcher(new String(attributes, StandardCharsets.UTF_8)).find();
  }
}
