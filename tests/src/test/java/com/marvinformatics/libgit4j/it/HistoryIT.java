package com.marvinformatics.libgit4j.it;

import static com.marvinformatics.libgit4j.it.GitCli.git;
import static com.marvinformatics.libgit4j.it.GitCli.gitWithInput;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.marvinformatics.libgit4j.Commit;
import com.marvinformatics.libgit4j.Diff;
import com.marvinformatics.libgit4j.DiffFormat;
import com.marvinformatics.libgit4j.DiffOptions;
import com.marvinformatics.libgit4j.ErrorCode;
import com.marvinformatics.libgit4j.GitException;
import com.marvinformatics.libgit4j.GitObject;
import com.marvinformatics.libgit4j.ObjectFormat;
import com.marvinformatics.libgit4j.Oid;
import com.marvinformatics.libgit4j.Repository;
import com.marvinformatics.libgit4j.Revwalk;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.Parameter;

/**
 * Shows commits, walks to parents, ancestors and children, and finds the tags a branch reaches through
 * the public API on SHA-1 and SHA-256 repositories, checking each result against the git CLI.
 *
 * <pre>
 * main:  one - two - merge
 *           \       /
 * side:      side --
 * other:     \- other
 * </pre>
 */
@BothFormats
class HistoryIT {

  @TempDir Path workTree;

  @Parameter ObjectFormat format;

  private String one;
  private String two;
  private String merge;

  @BeforeEach
  void commitABranchedHistoryWithTags() throws IOException {
    git(workTree, "init", "-q", "--object-format=" + format.name().toLowerCase(Locale.ROOT), "-b", "main");
    one = commitNewFile("one", "one");
    git(workTree, "tag", "-a", "v1", "-m", "first release");
    git(workTree, "checkout", "-q", "-b", "side");
    commitNewFile("side", "side");
    git(workTree, "tag", "v-side");
    git(workTree, "checkout", "-q", "-b", "other", one);
    commitNewFile("other", "other");
    git(workTree, "tag", "v-other");
    git(workTree, "checkout", "-q", "main");
    Files.writeString(workTree.resolve("two"), "two\n");
    git(workTree, "add", "two");
    git(workTree, "-c", "i18n.commitEncoding=ISO-8859-1", "commit", "-q", "-m", "two\n\nThe body,\nin two lines.\n");
    two = git(workTree, "rev-parse", "HEAD");
    git(workTree, "merge", "-q", "--no-ff", "-m", "merge side", "side");
    merge = git(workTree, "rev-parse", "HEAD");
  }

  @Test
  void readsAMultiLineHeaderLikeGitCatFile() {
    String tree = git(workTree, "rev-parse", two + "^{tree}");
    String signed =
        gitWithInput(
            workTree,
            "tree " + tree + "\nparent " + two + "\n"
                + "author A <a@example.com> 1700000000 +0000\ncommitter C <c@example.com> 1700000000 +0000\n"
                + "gpgsig -----BEGIN PGP SIGNATURE-----\n \n iQEz\n -----END PGP SIGNATURE-----\n"
                + "x-custom first\n second\n\nsigned\n",
            "hash-object", "-t", "commit", "-w", "--stdin");
    List<String> catFile = git(workTree, "cat-file", "commit", signed).lines().toList();

    try (Repository repository = Repository.open(workTree);
        Commit commit = repository.findCommit(Oid.fromString(signed))) {
      assertThat(commit.headerField("gpgsig")).contains(headerFromCatFile(catFile, "gpgsig"));
      assertThat(commit.headerField("x-custom")).contains(headerFromCatFile(catFile, "x-custom"));
      assertThat(commit.headerField("x-custom")).contains("first\nsecond");
    }
  }

  private static String headerFromCatFile(List<String> lines, String field) {
    List<String> value = new ArrayList<>();
    for (String line : lines) {
      if (line.startsWith(field + " ")) {
        value.add(line.substring(field.length() + 1));
      } else if (!value.isEmpty() && line.startsWith(" ")) {
        value.add(line.substring(1));
      } else if (!value.isEmpty()) {
        break;
      }
    }
    return String.join("\n", value);
  }

  @Test
  void showsACommitLikeGitShowAndCatFile() {
    String catFile = git(workTree, "cat-file", "commit", two) + "\n";
    int blankLine = catFile.indexOf("\n\n");

    try (Repository repository = Repository.open(workTree);
        Commit commit = repository.findCommit(Oid.fromString(two));
        Commit parent = commit.parent(0);
        Diff diff = repository.diffTreeToTree(parent.treeId(), commit.treeId(), new DiffOptions())) {
      assertThat(commit.summary()).isEqualTo(git(workTree, "log", "-1", "--format=%s", two));
      assertThat(commit.body()).contains(git(workTree, "log", "-1", "--format=%b", two));
      assertThat(commit.rawHeader()).isEqualTo(catFile.substring(0, blankLine + 1));
      assertThat(commit.messageRaw()).isEqualTo(catFile.substring(blankLine + 2));
      assertThat(commit.messageEncoding()).contains("ISO-8859-1");
      assertThat(commit.headerField("encoding")).contains("ISO-8859-1");
      assertThat(commit.headerField("gpgsig")).isEmpty();
      assertThat(diff.toText(DiffFormat.PATCH))
          .isEqualTo(git(workTree, "show", "--format=", "--abbrev=7", two) + "\n");
    }
    try (Repository repository = Repository.open(workTree);
        Commit root = repository.findCommit(Oid.fromString(one));
        GitObject head = repository.revParse("HEAD")) {
      assertThat(root.body()).isEmpty();
      assertThat(root.messageEncoding()).isEmpty();
      assertThat(head.shortId()).isEqualTo(git(workTree, "rev-parse", "--short", "HEAD"));
    }
  }

  @Test
  void decodesALatin1MessageAsUtf8WhateverItsEncodingHeaderSays() throws IOException {
    Path message = workTree.resolve(".git/LATIN1_MSG");
    Files.writeString(message, "café\n\nCrème brûlée.\n", StandardCharsets.ISO_8859_1);
    git(workTree, "-c", "i18n.commitEncoding=ISO-8859-1", "commit", "-q", "--allow-empty", "-F", message.toString());
    String replaced = "�";

    try (Repository repository = Repository.open(workTree);
        GitObject head = repository.revParse("HEAD");
        Commit commit = head.peelToCommit()) {
      assertThat(commit.messageEncoding()).contains("ISO-8859-1");
      assertThat(commit.summary()).isEqualTo("caf" + replaced);
      assertThat(commit.body()).contains("Cr" + replaced + "me br" + replaced + "l" + replaced + "e.");
      assertThat(commit.message()).isEqualTo(commit.messageRaw());
      assertThat(commit.messageRaw())
          .isEqualTo("caf" + replaced + "\n\nCr" + replaced + "me br" + replaced + "l" + replaced + "e.\n");
    }
    assertThat(git(workTree, "log", "-1", "--format=%s")).isEqualTo("café");
  }

  @Test
  void walksToParentsAndAncestorsLikeRevParse() {
    try (Repository repository = Repository.open(workTree);
        Commit head = repository.findCommit(Oid.fromString(merge));
        Commit secondParent = head.parent(1);
        Commit grandparent = head.nthGenAncestor(2);
        Commit self = head.nthGenAncestor(0)) {
      assertThat(secondParent.id().toString()).isEqualTo(git(workTree, "rev-parse", "HEAD^2"));
      assertThat(grandparent.id().toString()).isEqualTo(git(workTree, "rev-parse", "HEAD~2"));
      assertThat(self.id()).isEqualTo(head.id());
      assertThatThrownBy(() -> head.parent(2)).isInstanceOf(IndexOutOfBoundsException.class);
      assertThatThrownBy(() -> head.nthGenAncestor(3))
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.NOT_FOUND));
    }
  }

  @Test
  void findsTheChildrenOfACommitLikeRevListChildren() {
    List<String> children = new ArrayList<>();
    try (Repository repository = Repository.open(workTree);
        Revwalk walk = repository.revwalk().pushGlob("*")) {
      for (Oid id : walk) {
        try (Commit commit = repository.findCommit(id)) {
          if (commit.parentIds().contains(Oid.fromString(one))) {
            children.add(id.toString());
          }
        }
      }
    }

    List<String> fromGit =
        git(workTree, "rev-list", "--all", "--children").lines()
            .filter(line -> line.startsWith(one))
            .flatMap(line -> Arrays.stream(line.split(" ")).skip(1))
            .toList();
    assertThat(children).hasSize(3).containsExactlyInAnyOrderElementsOf(fromGit);
  }

  @Test
  void ignoresAGlobThatLeavesRefsLikeGitRevListGlob() {
    String all = git(workTree, "rev-list", "--glob=../*", "--all");

    try (Repository repository = Repository.open(workTree)) {
      try (Revwalk pushed = repository.revwalk().pushGlob("../*").pushGlob("refs/../../*")) {
        assertThat(pushed).isEmpty();
      }
      try (Revwalk hidden = repository.revwalk().pushGlob("*").hideGlob("../*").hideGlob("refs/../*")) {
        assertThat(hidden).extracting(Oid::toString).containsExactlyInAnyOrderElementsOf(all.lines().toList());
      }
    }
  }

  @Test
  void findsTheTagsABranchReachesLikeGitTagMerged() {
    List<String> reachable = new ArrayList<>();
    try (Repository repository = Repository.open(workTree);
        GitObject main = repository.revParse("refs/heads/main")) {
      for (String tag : repository.tagNames(null)) {
        try (GitObject tagged = repository.revParse("refs/tags/" + tag + "^{commit}")) {
          if (repository.graphReachableFromAny(tagged.id(), List.of(main.id()))) {
            reachable.add(tag);
          }
        }
      }
    }

    assertThat(reachable)
        .containsExactly("v-side", "v1")
        .isEqualTo(git(workTree, "tag", "--merged", "main").lines().toList());
  }

  private String commitNewFile(String fileName, String message) throws IOException {
    Files.writeString(workTree.resolve(fileName), fileName + "\n");
    git(workTree, "add", fileName);
    git(workTree, "commit", "-q", "-m", message);
    return git(workTree, "rev-parse", "HEAD");
  }
}
