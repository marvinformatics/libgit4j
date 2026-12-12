package com.marvinformatics.libgit4j.it;

import static com.marvinformatics.libgit4j.it.GitCli.git;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import com.marvinformatics.libgit4j.ErrorCode;
import com.marvinformatics.libgit4j.GitException;
import com.marvinformatics.libgit4j.InitOptions;
import com.marvinformatics.libgit4j.ObjectFormat;
import com.marvinformatics.libgit4j.Oid;
import com.marvinformatics.libgit4j.Reflog;
import com.marvinformatics.libgit4j.ReflogEntry;
import com.marvinformatics.libgit4j.Repository;
import com.marvinformatics.libgit4j.Signature;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.Parameter;

/**
 * Reads, appends to, prunes, renames and deletes reflogs through the public API on SHA-1 and SHA-256
 * repositories, checking each result against {@code git reflog}.
 */
@BothFormats
class ReflogIT {

  private static final Signature MOVER =
      new Signature("mover", "mover@example.invalid", OffsetDateTime.parse("2026-01-02T03:04:05-03:00"));

  @TempDir Path workTree;

  @Parameter ObjectFormat format;

  private Oid first;
  private Oid second;
  private Oid zero;

  @BeforeEach
  void commitTwiceAndCheckOutABranch() throws IOException {
    Repository.init(workTree, new InitOptions().objectFormat(format).initialBranch("main")).close();
    Files.writeString(workTree.resolve("a.txt"), "one\n");
    git(workTree, "add", "a.txt");
    git(workTree, "commit", "-q", "-m", "first");
    first = oid("HEAD");
    Files.writeString(workTree.resolve("a.txt"), "two\n");
    git(workTree, "commit", "-q", "-am", "second");
    second = oid("HEAD");
    git(workTree, "switch", "-q", "-c", "topic");
    zero = Oid.fromString("0".repeat(first.toString().length()));
  }

  @Test
  void readsEntriesNewestFirstLikeGitReflog() {
    try (Repository repository = Repository.open(workTree);
        Reflog head = repository.reflog("HEAD");
        Reflog main = repository.reflog("refs/heads/main")) {
      assertThat(head.entryCount()).isEqualTo(3);
      assertThat(head.entries())
          .extracting(entry -> entry.message().orElseThrow())
          .containsExactlyElementsOf(git(workTree, "reflog", "--format=%gs", "HEAD").lines().toList());
      assertThat(head.entry(0).message()).contains("checkout: moving from main to topic");
      assertThat(head.entry(1)).satisfies(entry -> {
        assertThat(entry.oldId()).isEqualTo(first);
        assertThat(entry.newId()).isEqualTo(second);
        assertThat(entry.committer().name()).isEqualTo(git(workTree, "log", "-1", "--format=%cn"));
      });
      assertThat(head.entry(2).oldId()).isEqualTo(zero);
      assertThat(main.entries()).extracting(ReflogEntry::newId).containsExactly(second, first);
      assertThatThrownBy(() -> head.entry(3)).isInstanceOf(IndexOutOfBoundsException.class);
      assertThatThrownBy(() -> head.entry(-1)).isInstanceOf(IndexOutOfBoundsException.class);
    }
  }

  @Test
  void readsAnEmptyReflogForAReferenceWithoutOne() {
    try (Repository repository = Repository.open(workTree);
        Reflog missing = repository.reflog("refs/heads/missing")) {
      assertThat(missing.entries()).isEmpty();
    }
    assertThat(workTree.resolve(".git/logs/refs/heads/missing")).isEmptyFile();
  }

  @Test
  void appendsAndWritesEntriesGitReads() {
    try (Repository repository = Repository.open(workTree);
        Reflog topic = repository.reflog("refs/heads/topic")) {
      topic.append(first, MOVER, "moved by hand\nto first");
      topic.append(second, MOVER, null);

      assertThat(topic.entries())
          .startsWith(
              new ReflogEntry(first, second, MOVER, Optional.empty()),
              new ReflogEntry(second, first, MOVER, Optional.of("moved by hand to first")));
      assertThat(git(workTree, "reflog", "--format=%gs", "refs/heads/topic").lines()).hasSize(1);

      topic.write();
    }
    assertThat(git(workTree, "reflog", "--format=%H %gn %gs", "refs/heads/topic").lines())
        .startsWith(second + " mover ", first + " mover moved by hand to first");
  }

  @Test
  void removesEntriesAndRewritesTheNextOneOnlyWhenAsked() {
    try (Repository repository = Repository.open(workTree);
        Reflog head = repository.reflog("HEAD")) {
      head.remove(1, true);
      assertThat(head.entries()).extracting(ReflogEntry::oldId, ReflogEntry::newId)
          .containsExactly(tuple(first, second), tuple(zero, first));
      head.write();
    }
    assertThat(git(workTree, "reflog", "--format=%gs", "HEAD").lines())
        .containsExactly("checkout: moving from main to topic", "commit (initial): first");

    try (Repository repository = Repository.open(workTree);
        Reflog main = repository.reflog("refs/heads/main")) {
      main.remove(1, false);
      assertThat(main.entries()).singleElement().extracting(ReflogEntry::oldId).isEqualTo(first);
      assertThatThrownBy(() -> main.remove(1, false))
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.NOT_FOUND));
      assertThatThrownBy(() -> main.remove(-1, false)).isInstanceOf(IndexOutOfBoundsException.class);
      assertThat(main.entryCount()).isOne();
    }
  }

  @Test
  void renamesAndDeletesReflogs() {
    try (Repository repository = Repository.open(workTree)) {
      repository.reflogRename("refs/heads/main", "refs/heads/renamed");

      try (Reflog renamed = repository.reflog("refs/heads/renamed");
          Reflog main = repository.reflog("refs/heads/main")) {
        assertThat(renamed.entryCount()).isEqualTo(2);
        assertThat(main.entryCount()).isZero();
      }
      assertThatThrownBy(() -> repository.reflogRename("refs/heads/renamed", "refs/heads/bad..name"))
          .isInstanceOfSatisfying(
              GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.INVALID_SPEC));

      repository.reflogDelete("refs/heads/renamed");
      repository.reflogDelete("refs/heads/never-had-one");
    }
    assertThat(workTree.resolve(".git/logs/refs/heads/renamed")).doesNotExist();
    assertThat(workTree.resolve(".git/logs/refs/heads/main")).isEmptyFile();
    assertThat(git(workTree, "rev-parse", "main")).isEqualTo(second.toString());
  }

  private Oid oid(String revision) {
    return Oid.fromString(git(workTree, "rev-parse", revision));
  }
}
