package com.marvinformatics.libgit4j.it;

import static com.marvinformatics.libgit4j.it.GitCli.git;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.marvinformatics.libgit4j.Blob;
import com.marvinformatics.libgit4j.Delta;
import com.marvinformatics.libgit4j.Diff;
import com.marvinformatics.libgit4j.DiffDelta;
import com.marvinformatics.libgit4j.DiffHunk;
import com.marvinformatics.libgit4j.DiffLine;
import com.marvinformatics.libgit4j.DiffLineStats;
import com.marvinformatics.libgit4j.DiffLineType;
import com.marvinformatics.libgit4j.DiffOptions;
import com.marvinformatics.libgit4j.ObjectFormat;
import com.marvinformatics.libgit4j.Oid;
import com.marvinformatics.libgit4j.Patch;
import com.marvinformatics.libgit4j.Repository;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.Parameter;

/**
 * Reads diffs hunk by hunk and line by line, and diffs two buffers, through the public API on SHA-1
 * and SHA-256 repositories, rebuilding each patch from its hunks and lines and checking it against
 * {@code git diff}.
 */
@BothFormats
class PatchIT {

  private static final String OLD_LINES =
      IntStream.rangeClosed(1, 30).mapToObj(i -> "line " + i + "\n").collect(Collectors.joining());
  private static final String NEW_LINES =
      OLD_LINES.replace("line 3\n", "line three\n").replace("line 25\n", "line 25\nline 25.5\n");

  @TempDir Path workTree;

  @Parameter ObjectFormat format;

  private Oid oldTree;
  private Oid newTree;

  @BeforeEach
  void commitTextBinaryAndNoNewlineChanges() throws IOException {
    git(workTree, "init", "-q", "--object-format=" + format.name().toLowerCase(Locale.ROOT), "-b", "main");
    Files.writeString(workTree.resolve("lines.txt"), OLD_LINES);
    Files.writeString(workTree.resolve("no-newline.txt"), "x\ny");
    Files.write(workTree.resolve("binary.dat"), new byte[] {0, 1, 2, 3});
    git(workTree, "add", "-A");
    git(workTree, "commit", "-q", "-m", "old");
    Files.writeString(workTree.resolve("lines.txt"), NEW_LINES);
    Files.writeString(workTree.resolve("no-newline.txt"), "x\nz");
    Files.write(workTree.resolve("binary.dat"), new byte[] {0, 1, 2, 4});
    Files.writeString(workTree.resolve("added.txt"), "added\n");
    git(workTree, "add", "-A");
    git(workTree, "commit", "-q", "-m", "new");
    oldTree = Oid.fromString(git(workTree, "rev-parse", "HEAD~1^{tree}"));
    newTree = Oid.fromString(git(workTree, "rev-parse", "HEAD^{tree}"));
  }

  @Test
  void hunksAndLinesRebuildGitDiffOfEachFile() {
    try (Repository repository = Repository.open(workTree);
        Diff diff = repository.diffTreeToTree(oldTree, newTree, new DiffOptions())) {
      List<DiffDelta> deltas = diff.deltas();
      assertThat(deltas).extracting(delta -> delta.newFile().path())
          .containsExactly("added.txt", "binary.dat", "lines.txt", "no-newline.txt");

      for (int i = 0; i < deltas.size(); i++) {
        String path = deltas.get(i).newFile().path();
        String gitDiff = git(workTree, "diff", "--abbrev=7", "HEAD~1", "HEAD", "--", path) + "\n";
        try (Patch patch = Patch.fromDiff(diff, i).orElseThrow()) {
          assertThat(patch.delta().status()).isEqualTo(deltas.get(i).status());
          assertThat(patch.delta().newFile().id()).isEqualTo(deltas.get(i).newFile().id());
          assertThat(patch.toText()).isEqualTo(gitDiff);
          assertThat(hunksAndLines(patch)).isEqualTo(fromFirstHunk(gitDiff));
          String[] numstat = git(workTree, "diff", "--numstat", "HEAD~1", "HEAD", "--", path).split("\t");
          if (!numstat[0].equals("-")) {
            DiffLineStats stats = patch.lineStats();
            assertThat(stats.additions()).isEqualTo(Long.parseLong(numstat[0]));
            assertThat(stats.deletions()).isEqualTo(Long.parseLong(numstat[1]));
          }
        }
      }
    }
  }

  @Test
  void numbersEachLineOnItsSide() {
    try (Repository repository = Repository.open(workTree);
        Diff diff = repository.diffTreeToTree(oldTree, newTree, new DiffOptions().contextLines(0));
        Patch patch = Patch.fromDiff(diff, 2).orElseThrow()) {
      assertThat(patch.hunkCount()).isEqualTo(2);
      assertThat(patch.hunk(0)).isEqualTo(new DiffHunk(3, 1, 3, 1, "@@ -3 +3 @@ line 2\n"));
      assertThat(patch.hunk(1)).isEqualTo(new DiffHunk(25, 0, 26, 1, "@@ -25,0 +26 @@ line 25\n"));
      assertThat(patch.lineInHunk(0, 0)).isEqualTo(new DiffLine(DiffLineType.DELETION, 3, -1, 1, 14, "line 3\n"));
      assertThat(patch.lineInHunk(0, 1)).isEqualTo(new DiffLine(DiffLineType.ADDITION, -1, 3, 1, 14, "line three\n"));
      assertThat(patch.lineStats()).isEqualTo(new DiffLineStats(0, 2, 1));
      assertThat(hunksAndLines(patch))
          .isEqualTo(fromFirstHunk(git(workTree, "diff", "-U0", "HEAD~1", "HEAD", "--", "lines.txt") + "\n"));
      assertThat(patch.size(false, false, false)).isEqualTo("+line three\n+line 25.5\n-line 3\n".length());
    }
  }

  @Test
  void refusesHunksAndLinesOutOfRange() {
    try (Repository repository = Repository.open(workTree);
        Diff diff = repository.diffTreeToTree(oldTree, newTree, new DiffOptions());
        Patch patch = Patch.fromDiff(diff, 2).orElseThrow()) {
      assertThatThrownBy(() -> patch.hunk(2)).isInstanceOf(IndexOutOfBoundsException.class);
      assertThatThrownBy(() -> patch.lineInHunk(0, patch.lineCountInHunk(0)))
          .isInstanceOf(IndexOutOfBoundsException.class);
      assertThatThrownBy(() -> Patch.fromDiff(diff, 4)).isInstanceOf(IndexOutOfBoundsException.class);
    }
  }

  @Test
  void aPatchOutlivesItsDiff() {
    Patch patch;
    try (Repository repository = Repository.open(workTree)) {
      try (Diff diff = repository.diffTreeToTree(oldTree, newTree, new DiffOptions())) {
        patch = Patch.fromDiff(diff, 2).orElseThrow();
      }
      assertThat(patch.lineInHunk(1, 3).content()).isEqualTo("line 25.5\n");
    }
    assertThat(patch).hasToString("Patch (closed)");
  }

  @Test
  void diffsTwoBuffersLikeGitDiffOfTheirBlobs() throws IOException {
    byte[] oldContent = OLD_LINES.getBytes(StandardCharsets.UTF_8);
    byte[] newContent = NEW_LINES.getBytes(StandardCharsets.UTF_8);
    String oldBlob = hashObject("old.txt", OLD_LINES);
    String newBlob = hashObject("new.txt", NEW_LINES);

    try (Patch patch = Patch.fromBuffers(oldContent, "old.txt", newContent, "new.txt", new DiffOptions())) {
      assertThat(patch.delta().status()).isEqualTo(Delta.MODIFIED);
      assertThat(patch.delta().oldFile().path()).isEqualTo("old.txt");
      assertThat(patch.delta().newFile().path()).isEqualTo("new.txt");
      assertThat(hunksAndLines(patch)).isEqualTo(fromFirstHunk(git(workTree, "diff", oldBlob, newBlob) + "\n"));
      System.gc();
      assertThat(patch.lineInHunk(0, 3).content()).isEqualTo("line three\n");
    }
  }

  @Test
  void diffsTwoBlobsAndABlobAgainstNewContentLikeGitDiff() throws IOException {
    String oldBlob = hashObject("old.txt", OLD_LINES);
    String newBlob = hashObject("new.txt", NEW_LINES);
    String gitDiff = fromFirstHunk(git(workTree, "diff", oldBlob, newBlob) + "\n");

    try (Repository repository = Repository.open(workTree)) {
      Patch blobs;
      Patch blobAndBuffer;
      try (Blob oldContent = repository.findBlob(Oid.fromString(oldBlob));
          Blob newContent = repository.findBlob(Oid.fromString(newBlob))) {
        blobs = Patch.fromBlobs(oldContent, "lines.txt", newContent, "lines.txt", new DiffOptions());
        blobAndBuffer =
            Patch.fromBlobAndBuffer(
                oldContent, "lines.txt", NEW_LINES.getBytes(StandardCharsets.UTF_8), "lines.txt", new DiffOptions());
      }
      try (blobs;
          blobAndBuffer) {
        assertThat(hunksAndLines(blobs)).isEqualTo(gitDiff);
        assertThat(hunksAndLines(blobAndBuffer)).isEqualTo(gitDiff);
        assertThat(blobs.delta().oldFile().id().toString()).isEqualTo(oldBlob);
        assertThat(blobs.delta().newFile().id().toString()).isEqualTo(newBlob);
        assertThat(blobAndBuffer.delta().newFile().id().toString()).isEqualTo(newBlob);
      }
    }
  }

  @Test
  void aMissingBufferIsAnAddedOrDeletedFile() {
    byte[] content = "only\n".getBytes(StandardCharsets.UTF_8);

    try (Patch added = Patch.fromBuffers(null, null, content, "file.txt", new DiffOptions());
        Patch deleted = Patch.fromBuffers(content, "file.txt", null, null, new DiffOptions());
        Patch unchanged = Patch.fromBuffers(content, "file.txt", content, "file.txt", new DiffOptions())) {
      assertThat(added.delta().status()).isEqualTo(Delta.ADDED);
      assertThat(added.hunk(0)).isEqualTo(new DiffHunk(0, 0, 1, 1, "@@ -0,0 +1 @@\n"));
      assertThat(deleted.delta().status()).isEqualTo(Delta.DELETED);
      assertThat(deleted.lineInHunk(0, 0).type()).isEqualTo(DiffLineType.DELETION);
      assertThat(unchanged.delta().status()).isEqualTo(Delta.UNMODIFIED);
      assertThat(unchanged.hunkCount()).isZero();
    }
  }

  private String hashObject(String fileName, String content) throws IOException {
    Files.writeString(workTree.resolve(fileName), content);
    return git(workTree, "hash-object", "-w", fileName);
  }

  private static String hunksAndLines(Patch patch) {
    StringBuilder text = new StringBuilder();
    for (int hunk = 0; hunk < patch.hunkCount(); hunk++) {
      text.append(patch.hunk(hunk).header());
      for (int line = 0; line < patch.lineCountInHunk(hunk); line++) {
        DiffLine diffLine = patch.lineInHunk(hunk, line);
        switch (diffLine.type()) {
          case CONTEXT, ADDITION, DELETION -> text.append(diffLine.type().origin()).append(diffLine.content());
          default -> text.append(diffLine.content());
        }
      }
    }
    return text.toString();
  }

  private static String fromFirstHunk(String gitDiff) {
    int firstHunk = gitDiff.indexOf("\n@@ ");
    return firstHunk < 0 ? "" : gitDiff.substring(firstHunk + 1);
  }
}
