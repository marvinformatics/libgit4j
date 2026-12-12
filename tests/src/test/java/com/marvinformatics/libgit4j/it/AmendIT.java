package com.marvinformatics.libgit4j.it;

import static com.marvinformatics.libgit4j.it.GitCli.git;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.marvinformatics.libgit4j.Commit;
import com.marvinformatics.libgit4j.ErrorClass;
import com.marvinformatics.libgit4j.GitException;
import com.marvinformatics.libgit4j.Index;
import com.marvinformatics.libgit4j.ObjectFormat;
import com.marvinformatics.libgit4j.Oid;
import com.marvinformatics.libgit4j.Reference;
import com.marvinformatics.libgit4j.Repository;
import com.marvinformatics.libgit4j.Signature;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.util.Locale;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.Parameter;

/**
 * Amends SHA-1 and SHA-256 commits with {@link Commit#amend} and compares each new commit with the
 * one {@code git commit --amend} writes in a clone of the same history.
 */
@BothFormats
class AmendIT {

  @TempDir Path scratch;

  @Parameter ObjectFormat format;

  private Path ours;
  private Path theirs;

  @BeforeEach
  void commitTwice() throws IOException {
    theirs = scratch.resolve("theirs");
    String objectFormat = "--object-format=" + format.name().toLowerCase(Locale.ROOT);
    git(scratch, "init", "-q", objectFormat, "-b", "main", theirs.toString());
    Files.writeString(theirs.resolve("a.txt"), "one\n");
    git(theirs, "add", "a.txt");
    git(theirs, "commit", "-q", "-m", "first");
    Files.writeString(theirs.resolve("b.txt"), "two\n");
    git(theirs, "add", "b.txt");
    git(theirs, "commit", "-q", "-m", "second");
    ours = scratch.resolve("ours");
    git(scratch, "clone", "-q", theirs.toString(), ours.toString());
  }

  @Test
  void amendsHeadWithTheIndexLikeGitCommitAmend() throws IOException {
    Files.writeString(theirs.resolve("a.txt"), "changed\n");
    git(theirs, "add", "a.txt");
    git(theirs, "commit", "-q", "--amend", "-m", "amended");
    Signature committer =
        new Signature(
            git(theirs, "log", "-1", "--format=%cn"),
            git(theirs, "log", "-1", "--format=%ce"),
            OffsetDateTime.parse(git(theirs, "log", "-1", "--format=%cI")));
    Files.writeString(ours.resolve("a.txt"), "changed\n");

    Oid amended;
    try (Repository repository = Repository.open(ours);
        Index index = repository.index();
        Reference reference = repository.head();
        Commit head = reference.peelToCommit()) {
      index.addPath("a.txt");
      index.write();
      amended = head.amend("HEAD", null, committer, "amended\n", index.writeTree());
    }

    assertThat(amended.toString()).isEqualTo(git(theirs, "rev-parse", "HEAD"));
    assertThat(git(ours, "rev-parse", "main")).isEqualTo(amended.toString());
    assertThat(git(ours, "status", "--porcelain")).isEmpty();
  }

  @Test
  void keepsEverythingNotGivenAndMovesNoReferenceWithoutOne() {
    String head = git(ours, "rev-parse", "HEAD");

    Oid amended;
    try (Repository repository = Repository.open(ours);
        Commit commit = repository.findCommit(Oid.fromString(head))) {
      amended = commit.amend(null, null, null, "reworded\n", null);
    }

    assertThat(git(ours, "rev-parse", "HEAD")).isEqualTo(head);
    assertThat(git(ours, "cat-file", "commit", amended.toString()))
        .isEqualTo(git(ours, "cat-file", "commit", head).replace("\n\nsecond", "\n\nreworded"));
  }

  @Test
  void refusesAReferenceThatDoesNotPointAtTheCommit() {
    String head = git(ours, "rev-parse", "HEAD");
    String parent = git(ours, "rev-parse", "HEAD~1");

    try (Repository repository = Repository.open(ours);
        Commit commit = repository.findCommit(Oid.fromString(parent))) {
      assertThatThrownBy(() -> commit.amend("HEAD", null, null, "nope\n", null))
          .isInstanceOfSatisfying(
              GitException.class, e -> assertThat(e.errorClass()).isEqualTo(ErrorClass.REFERENCE))
          .hasMessageContaining("not the tip");
    }
    assertThat(git(ours, "rev-parse", "HEAD")).isEqualTo(head);
  }
}
