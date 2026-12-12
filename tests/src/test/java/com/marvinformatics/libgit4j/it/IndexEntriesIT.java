package com.marvinformatics.libgit4j.it;

import static com.marvinformatics.libgit4j.it.GitCli.git;
import static com.marvinformatics.libgit4j.it.GitCli.gitWithInput;
import static org.assertj.core.api.Assertions.assertThat;

import com.marvinformatics.libgit4j.FileMode;
import com.marvinformatics.libgit4j.Index;
import com.marvinformatics.libgit4j.IndexEntry;
import com.marvinformatics.libgit4j.ObjectFormat;
import com.marvinformatics.libgit4j.Oid;
import com.marvinformatics.libgit4j.Repository;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.Parameter;

/**
 * Reads and changes SHA-1 and SHA-256 index entries through {@link Index} and compares each index
 * with {@code git ls-files --stage}, against a twin repository changed with the git CLI where git
 * has an equivalent command.
 */
@BothFormats
class IndexEntriesIT {

  @TempDir Path scratch;

  @Parameter ObjectFormat format;

  private Path ours;
  private Path theirs;

  @BeforeEach
  void stageEveryKindOfEntry() throws IOException {
    ours = stageEveryKindOfEntry("ours");
    theirs = stageEveryKindOfEntry("theirs");
  }

  private Path stageEveryKindOfEntry(String name) throws IOException {
    Path workTree = scratch.resolve(name);
    String objectFormat = "--object-format=" + format.name().toLowerCase(Locale.ROOT);
    git(scratch, "init", "-q", objectFormat, "-b", "main", workTree.toString());
    Files.writeString(workTree.resolve("a.txt"), "a\n");
    Files.createDirectories(workTree.resolve("dir"));
    Files.writeString(workTree.resolve("dir").resolve("b.txt"), "b\n");
    Files.writeString(workTree.resolve("dir").resolve("c.txt"), "c\n");
    git(workTree, "add", "-A");
    git(workTree, "update-index", "--add", "--cacheinfo", "100755," + blob(workTree, "run\n") + ",run.sh");
    git(workTree, "update-index", "--add", "--cacheinfo", "120000," + blob(workTree, "a.txt") + ",link");
    String conflict =
        "100644 " + blob(workTree, "base\n") + " 1\tconflict.txt\n"
            + "100644 " + blob(workTree, "ours\n") + " 2\tconflict.txt\n"
            + "100644 " + blob(workTree, "theirs\n") + " 3\tconflict.txt\n";
    gitWithInput(workTree, conflict, "update-index", "--index-info");
    return workTree;
  }

  @Test
  void listsEveryEntryLikeLsFilesStage() {
    try (Repository repository = Repository.open(ours);
        Index index = repository.index()) {
      assertThat(lsFilesStage(index.entries())).isEqualTo(git(ours, "ls-files", "--stage"));
      assertThat(index.entryCount()).isEqualTo(git(ours, "ls-files", "--stage").lines().count()).isEqualTo(8);
    }
  }

  @Test
  void readsTheSizeAndModificationTimeGitAddStored() {
    Matcher debug =
        Pattern.compile("(?s).*mtime: (\\d+):(\\d+).*size: (\\d+).*")
            .matcher(git(ours, "ls-files", "--debug", "--", "dir/b.txt"));
    assertThat(debug.matches()).isTrue();

    try (Repository repository = Repository.open(ours);
        Index index = repository.index()) {
      IndexEntry entry = index.entry("dir/b.txt").orElseThrow();

      assertThat(entry.size()).isEqualTo(Long.parseLong(debug.group(3)));
      assertThat(entry.modified())
          .isEqualTo(Instant.ofEpochSecond(Long.parseLong(debug.group(1)), Long.parseLong(debug.group(2))));
      assertThat(entry.stage()).isZero();
    }
  }

  @Test
  void findsAnEntryByPathAndStageLikeRevParse() {
    try (Repository repository = Repository.open(ours);
        Index index = repository.index()) {
      assertThat(index.entry("conflict.txt", 2).map(IndexEntry::id))
          .contains(Oid.fromString(git(ours, "rev-parse", ":2:conflict.txt")));
      assertThat(index.entry("conflict.txt")).isEmpty();
      assertThat(index.entry("link").map(IndexEntry::mode)).contains(FileMode.LINK);
      assertThat(index.entry("missing")).isEmpty();
    }
  }

  @Test
  void addsAndRemovesEntriesLikeUpdateIndex() {
    String blob = blob(theirs, "new\n");
    String resolved = blob(theirs, "resolved\n");
    git(theirs, "update-index", "--add", "--cacheinfo", "100755," + blob + ",new/x");
    String changes =
        "0 " + "0".repeat(blob.length()) + " 1\tconflict.txt\n"
            + "100644 " + git(theirs, "rev-parse", ":2:conflict.txt") + " 2\tconflict.txt\n"
            + "100644 " + resolved + " 3\tconflict.txt\n";
    gitWithInput(theirs, changes, "update-index", "--index-info");
    blob(ours, "new\n");
    blob(ours, "resolved\n");

    change(
        index -> {
          index.add(new IndexEntry("new/x", Oid.fromString(blob), FileMode.BLOB_EXECUTABLE));
          index.add(new IndexEntry("conflict.txt", Oid.fromString(resolved), FileMode.BLOB, 3, 0, Instant.EPOCH));
          index.remove("conflict.txt", 1);
        });

    assertThat(git(ours, "ls-files", "--stage")).isEqualTo(git(theirs, "ls-files", "--stage"));
  }

  @Test
  void removesWhatAPathspecMatchesLikeGitRmCached() {
    git(theirs, "rm", "-q", "--cached", "-r", "dir");

    change(index -> index.removeAll(List.of("dir")));

    assertThat(git(ours, "ls-files", "--stage")).isEqualTo(git(theirs, "ls-files", "--stage"));
    assertThat(ours.resolve("dir").resolve("b.txt")).exists();
  }

  @Test
  void restagesTrackedFilesLikeGitAddUpdate() throws IOException {
    for (Path workTree : List.of(ours, theirs)) {
      Files.writeString(workTree.resolve("a.txt"), "changed\n");
      Files.delete(workTree.resolve("dir").resolve("b.txt"));
      Files.writeString(workTree.resolve("untracked.txt"), "new\n");
    }
    git(theirs, "add", "-u", "--", "a.txt", "dir");

    change(index -> index.updateAll(List.of("a.txt", "dir")));

    assertThat(git(ours, "ls-files", "--stage")).isEqualTo(git(theirs, "ls-files", "--stage"));
  }

  @Test
  void emptiesTheIndexLikeReadTreeEmpty() {
    change(Index::clear);

    assertThat(git(ours, "ls-files", "--stage")).isEmpty();
  }

  private void change(Consumer<Index> change) {
    try (Repository repository = Repository.open(ours);
        Index index = repository.index()) {
      change.accept(index);
      index.write();
    }
  }

  private static String blob(Path workTree, String content) {
    return gitWithInput(workTree, content, "hash-object", "-w", "--stdin");
  }

  private static String lsFilesStage(List<IndexEntry> entries) {
    return entries.stream()
        .map(entry -> mode(entry.mode()) + " " + entry.id() + " " + entry.stage() + "\t" + entry.path())
        .collect(Collectors.joining("\n"));
  }

  private static String mode(FileMode mode) {
    return switch (mode) {
      case TREE -> "040000";
      case BLOB -> "100644";
      case BLOB_EXECUTABLE -> "100755";
      case LINK -> "120000";
      case COMMIT -> "160000";
      case UNREADABLE -> "000000";
    };
  }
}
