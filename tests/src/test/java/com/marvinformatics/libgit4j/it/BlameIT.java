package com.marvinformatics.libgit4j.it;

import static com.marvinformatics.libgit4j.it.GitCli.git;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import com.marvinformatics.libgit4j.Blame;
import com.marvinformatics.libgit4j.BlameHunk;
import com.marvinformatics.libgit4j.BlameOptions;
import com.marvinformatics.libgit4j.ErrorCode;
import com.marvinformatics.libgit4j.GitException;
import com.marvinformatics.libgit4j.Index;
import com.marvinformatics.libgit4j.InitOptions;
import com.marvinformatics.libgit4j.ObjectFormat;
import com.marvinformatics.libgit4j.Oid;
import com.marvinformatics.libgit4j.Repository;
import com.marvinformatics.libgit4j.Signature;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.Parameter;

/** Checks {@link Repository#blameFile} and {@link Blame} against {@code git blame --porcelain}. */
@BothFormats
class BlameIT {

  private static final Signature ALICE =
      new Signature("Alice", "alice@example.invalid", OffsetDateTime.parse("2026-01-02T03:04:05-03:00"));
  private static final Signature BOB =
      new Signature("Bob", "bob@example.invalid", OffsetDateTime.parse("2026-01-03T03:04:05-03:00"));

  @TempDir Path workTree;

  @Parameter ObjectFormat format;

  private Oid first;
  private Oid second;

  @BeforeEach
  void aliceWritesThreeLinesAndBobChangesTheMiddleOne() throws IOException {
    try (Repository repository =
            Repository.init(workTree, new InitOptions().objectFormat(format).initialBranch("main"));
        Index index = repository.index()) {
      Files.writeString(workTree.resolve("file.txt"), "one\ntwo\nthree\n");
      index.addAll();
      index.write();
      first = repository.commit("HEAD", ALICE, ALICE, "Alice writes\n", index.writeTree(), List.of());
      Files.writeString(workTree.resolve("file.txt"), "one\nTWO\nthree\n");
      index.addAll();
      index.write();
      second = repository.commit("HEAD", BOB, BOB, "Bob shouts\n", index.writeTree(), List.of(first));
    }
  }

  @Test
  void blamesEachLineOnTheCommitThatLastChangedIt() {
    try (Repository repository = Repository.open(workTree);
        Blame blame = repository.blameFile("file.txt")) {
      assertThat(blame.hunks())
          .extracting(BlameHunk::finalCommitId, BlameHunk::finalStartLineNumber, BlameHunk::linesInHunk)
          .containsExactly(
              tuple(first, 1L, 1L),
              tuple(second, 2L, 1L),
              tuple(first, 3L, 1L));
      BlameHunk bobs = blame.hunkByLine(2).orElseThrow();
      assertThat(bobs.finalSignature()).isEqualTo(BOB);
      assertThat(bobs.finalCommitter()).isEqualTo(BOB);
      assertThat(bobs.summary()).isEqualTo("Bob shouts");
      assertThat(bobs.origPath()).isEqualTo("file.txt");
      assertThat(bobs.origCommitId()).isEqualTo(second);
      assertThat(blame.hunkByLine(4)).isEmpty();
      assertThat(blame.lines()).containsExactly("one", "TWO", "three");
    }
    assertThat(git(workTree, "blame", "-s", "-l", "--root", "file.txt"))
        .isEqualTo(String.join("\n", first + " 1) one", second + " 2) TWO", first + " 3) three"));
  }

  @Test
  void blamesAnOlderCommitStopsAtTheOldestAndLimitsLines() {
    try (Repository repository = Repository.open(workTree);
        Blame asOfFirst = repository.blameFile("file.txt", new BlameOptions().newestCommit(first));
        Blame sinceFirst = repository.blameFile("file.txt", new BlameOptions().oldestCommit(first));
        Blame middle = repository.blameFile("file.txt", new BlameOptions().lines(2, 2))) {
      assertThat(asOfFirst.hunks()).extracting(BlameHunk::finalCommitId).containsOnly(first);
      assertThat(asOfFirst.lines()).containsExactly("one", "two", "three");
      assertThat(sinceFirst.hunkByLine(1).orElseThrow().boundary()).isTrue();
      assertThat(sinceFirst.hunkByLine(2).orElseThrow().boundary()).isFalse();
      assertThat(middle.hunks()).extracting(BlameHunk::finalCommitId).containsExactly(second);
    }
  }

  @Test
  void blamesUncommittedContentOnTopOfTheCommittedBlame() {
    try (Repository repository = Repository.open(workTree);
        Blame committed = repository.blameFile("file.txt");
        Blame edited = committed.blameBuffer("one\nTWO\nthree\nfour\n".getBytes(StandardCharsets.UTF_8))) {
      BlameHunk added = edited.hunkByLine(4).orElseThrow();

      assertThat(added.finalCommitId().isZero()).isTrue();
      assertThat(added.finalSignature()).isNull();
      assertThat(edited.hunkByLine(2).orElseThrow().finalCommitId()).isEqualTo(second);
      assertThat(edited.lines()).containsExactly("one", "TWO", "three", "four");
      assertThatThrownBy(() -> committed.blameBuffer(new byte[0])).isInstanceOf(IllegalArgumentException.class);
    }
  }

  @Test
  void aFileNotInTheCommitIsNotFound() {
    try (Repository repository = Repository.open(workTree)) {
      assertThatThrownBy(() -> repository.blameFile("missing.txt"))
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.NOT_FOUND));
    }
  }
}
