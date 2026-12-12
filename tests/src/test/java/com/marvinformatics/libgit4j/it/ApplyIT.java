package com.marvinformatics.libgit4j.it;

import static com.marvinformatics.libgit4j.it.GitCli.git;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.marvinformatics.libgit4j.ApplyLocation;
import com.marvinformatics.libgit4j.ApplyOptions;
import com.marvinformatics.libgit4j.Diff;
import com.marvinformatics.libgit4j.ErrorCode;
import com.marvinformatics.libgit4j.GitException;
import com.marvinformatics.libgit4j.Index;
import com.marvinformatics.libgit4j.ObjectFormat;
import com.marvinformatics.libgit4j.Oid;
import com.marvinformatics.libgit4j.Repository;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.Parameter;

/**
 * Applies SHA-1 and SHA-256 patches that {@code git diff --binary} and {@code git format-patch}
 * wrote, with {@link Repository#apply} and {@link Repository#applyToTree}, and compares each result
 * with what {@code git apply} does to a clone of the same commit.
 */
@BothFormats
class ApplyIT {

  @TempDir Path scratch;

  @Parameter ObjectFormat format;

  private Path ours;
  private Path theirs;
  private Path author;
  private Path patch;

  @BeforeEach
  void writeAPatchOfEveryKindOfChange() throws IOException {
    Path origin = scratch.resolve("origin");
    String objectFormat = "--object-format=" + format.name().toLowerCase(Locale.ROOT);
    git(scratch, "init", "-q", objectFormat, "-b", "main", origin.toString());
    Files.writeString(origin.resolve("a.txt"), "one\ntwo\nthree\nfour\nfive\nsix\nseven\n");
    Files.writeString(origin.resolve("gone.txt"), "gone\n");
    Files.writeString(origin.resolve("moved.txt"), "a file long enough\nto be detected\nas a rename\nby git diff\n");
    Files.writeString(origin.resolve("run.sh"), "echo run\n");
    Files.write(origin.resolve("bin.dat"), new byte[] {0, 1, 2, 3, 0, 5});
    git(origin, "add", "-A");
    git(origin, "commit", "-q", "-m", "base");
    for (String name : new String[] {"ours", "theirs", "author"}) {
      git(scratch, "clone", "-q", origin.toString(), scratch.resolve(name).toString());
    }
    ours = scratch.resolve("ours");
    theirs = scratch.resolve("theirs");
    author = scratch.resolve("author");

    Files.writeString(author.resolve("a.txt"), "one\ntwo\n3\nfour\nfive\nsix\nseven, changed\n");
    git(author, "rm", "-q", "gone.txt");
    git(author, "mv", "moved.txt", "renamed.txt");
    Files.createDirectories(author.resolve("dir"));
    Files.writeString(author.resolve("dir").resolve("new.txt"), "new\n");
    Files.write(author.resolve("bin.dat"), new byte[] {0, 1, 2, 3, 0, 5, 6, 7});
    git(author, "add", "-A");
    git(author, "update-index", "--chmod=+x", "run.sh");
    git(author, "commit", "-q", "-m", "every kind of change");
    patch = scratch.resolve("change.diff");
    Files.writeString(patch, git(author, "diff", "--binary", "-M", "HEAD~1", "HEAD") + "\n");
  }

  @Test
  void appliesToTheWorkTreeLikeGitApply() throws IOException {
    git(theirs, "apply", patch.toString());

    apply(ApplyLocation.WORK_TREE);

    assertThat(git(ours, "status", "--porcelain")).isEqualTo(git(theirs, "status", "--porcelain"));
    assertThat(treeOfWorkTree(ours)).isEqualTo(treeOfWorkTree(theirs));
    assertThat(Files.readAllBytes(ours.resolve("bin.dat"))).isEqualTo(Files.readAllBytes(author.resolve("bin.dat")));
  }

  @Test
  void appliesToTheIndexAloneLikeGitApplyCached() throws IOException {
    git(theirs, "apply", "--cached", patch.toString());

    apply(ApplyLocation.INDEX);

    assertThat(git(ours, "status", "--porcelain")).isEqualTo(git(theirs, "status", "--porcelain"));
    assertThat(git(ours, "write-tree")).isEqualTo(git(theirs, "write-tree")).isEqualTo(headTree(author));
  }

  @Test
  void appliesToTheIndexAndWorkTreeLikeGitApplyIndex() throws IOException {
    git(theirs, "apply", "--index", patch.toString());

    apply(ApplyLocation.BOTH);

    assertThat(git(ours, "status", "--porcelain")).isEqualTo(git(theirs, "status", "--porcelain"));
    assertThat(git(ours, "write-tree")).isEqualTo(headTree(author));
  }

  @Test
  void appliesToATreeInMemoryWithoutTouchingTheRepository() throws IOException {
    String treeBefore = headTree(ours);

    try (Repository repository = Repository.open(ours);
        Diff diff = repository.diffFromBuffer(Files.readAllBytes(patch));
        Index result = repository.applyToTree(Oid.fromString(treeBefore), diff)) {
      assertThat(result.writeTreeTo(repository).toString()).isEqualTo(headTree(author));
    }
    assertThat(git(ours, "status", "--porcelain")).isEmpty();
  }

  @Test
  void appliesWhatGitFormatPatchWrote() throws IOException {
    Path mail = scratch.resolve("change.patch");
    Files.writeString(mail, git(author, "format-patch", "--binary", "-M", "-1", "--stdout") + "\n");

    try (Repository repository = Repository.open(ours);
        Diff diff = repository.diffFromBuffer(Files.readAllBytes(mail))) {
      repository.apply(diff, ApplyLocation.BOTH);
    }

    assertThat(git(ours, "write-tree")).isEqualTo(headTree(author));
  }

  @Test
  void checksWithoutChangingAnythingLikeGitApplyCheck() throws IOException {
    git(theirs, "apply", "--check", patch.toString());

    try (Repository repository = Repository.open(ours);
        Diff diff = repository.diffFromBuffer(Files.readAllBytes(patch))) {
      repository.apply(diff, ApplyLocation.BOTH, new ApplyOptions().check(true));
    }

    assertThat(git(ours, "status", "--porcelain")).isEmpty();
  }

  @Test
  void refusesAPatchThatDoesNotApplyWithOrWithoutCheckAndChangesNothingLikeGitApply() throws IOException {
    for (Path workTree : new Path[] {ours, theirs}) {
      Files.writeString(workTree.resolve("a.txt"), "rewritten\n");
    }
    assertThatThrownBy(() -> git(theirs, "apply", patch.toString())).hasMessageContaining("patch does not apply");
    String statusBefore = git(ours, "status", "--porcelain");

    assertThatThrownBy(() -> git(theirs, "apply", "--check", patch.toString()))
        .hasMessageContaining("patch does not apply");

    try (Repository repository = Repository.open(ours);
        Diff diff = repository.diffFromBuffer(Files.readAllBytes(patch))) {
      assertThatThrownBy(() -> repository.apply(diff, ApplyLocation.WORK_TREE, new ApplyOptions().check(true)))
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.APPLY_FAIL));
      assertThatThrownBy(() -> repository.apply(diff, ApplyLocation.WORK_TREE))
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.APPLY_FAIL));
    }

    assertThat(git(ours, "status", "--porcelain"))
        .isEqualTo(statusBefore)
        .isEqualTo(git(theirs, "status", "--porcelain"));
    assertThat(ours.resolve("gone.txt")).exists();
  }

  private void apply(ApplyLocation location) throws IOException {
    try (Repository repository = Repository.open(ours);
        Diff diff = repository.diffFromBuffer(Files.readAllBytes(patch))) {
      repository.apply(diff, location);
    }
  }

  private static String treeOfWorkTree(Path workTree) {
    git(workTree, "add", "-A");
    return git(workTree, "write-tree");
  }

  private static String headTree(Path workTree) {
    return git(workTree, "rev-parse", "HEAD^{tree}");
  }
}
