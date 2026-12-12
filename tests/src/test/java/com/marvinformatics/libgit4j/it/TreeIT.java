package com.marvinformatics.libgit4j.it;

import static com.marvinformatics.libgit4j.it.GitCli.git;
import static com.marvinformatics.libgit4j.it.GitCli.gitWithInput;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import com.marvinformatics.libgit4j.Blob;
import com.marvinformatics.libgit4j.Commit;
import com.marvinformatics.libgit4j.ErrorCode;
import com.marvinformatics.libgit4j.FileMode;
import com.marvinformatics.libgit4j.GitException;
import com.marvinformatics.libgit4j.GitObject;
import com.marvinformatics.libgit4j.InitOptions;
import com.marvinformatics.libgit4j.ObjectFormat;
import com.marvinformatics.libgit4j.ObjectHeader;
import com.marvinformatics.libgit4j.ObjectType;
import com.marvinformatics.libgit4j.Odb;
import com.marvinformatics.libgit4j.Oid;
import com.marvinformatics.libgit4j.Repository;
import com.marvinformatics.libgit4j.Tree;
import com.marvinformatics.libgit4j.TreeEntry;
import com.marvinformatics.libgit4j.TreeWalkMode;
import com.marvinformatics.libgit4j.TreeWalkResult;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.Parameter;

/**
 * Reads trees, their entries and file modes, walks them, and reads files at a commit through the
 * public API on SHA-1 and SHA-256 repositories, checking each result against {@code git ls-tree}
 * and {@code git cat-file}.
 */
@BothFormats
class TreeIT {

  private static final byte[] BINARY = {0, 1, 2, (byte) 0xff, 'x', '\n'};

  @TempDir Path workTree;

  @Parameter ObjectFormat format;

  private Oid first;

  @BeforeEach
  void commitFilesOfEveryMode() throws IOException {
    Repository.init(workTree, new InitOptions().objectFormat(format).initialBranch("main")).close();
    Files.writeString(workTree.resolve("a.txt"), "first\n");
    git(workTree, "add", "a.txt");
    git(workTree, "commit", "-q", "-m", "first");
    first = oid("HEAD");

    Files.writeString(workTree.resolve("a.txt"), "second\n");
    Files.createDirectories(workTree.resolve("dir/sub"));
    Files.writeString(workTree.resolve("dir/sub/deep.txt"), "deep\n");
    Files.writeString(workTree.resolve("dir/b.txt"), "b\n");
    Files.write(workTree.resolve("binary.bin"), BINARY);
    Files.write(workTree.resolve("empty"), new byte[0]);
    git(workTree, "add", "a.txt", "dir", "binary.bin", "empty");
    cacheInfo("100755", "#!/bin/sh\n", "run.sh");
    cacheInfo("120000", "a.txt", "link");
    git(workTree, "update-index", "--add", "--cacheinfo", "160000," + first + ",module");
    git(workTree, "commit", "-q", "-m", "second");
  }

  @Test
  void listsEntriesWithTheirModesLikeGitLsTree() {
    try (Repository repository = Repository.open(workTree);
        Commit head = repository.findCommit(oid("HEAD"));
        Tree tree = head.tree()) {
      assertThat(tree.id()).isEqualTo(oid("HEAD^{tree}"));
      assertThat(tree.size()).isEqualTo(7);
      assertThat(tree.entries()).containsExactlyElementsOf(lsTree("HEAD"));
      assertThat(tree.entries())
          .extracting(TreeEntry::name, TreeEntry::mode)
          .contains(
              tuple("run.sh", FileMode.BLOB_EXECUTABLE),
              tuple("link", FileMode.LINK),
              tuple("module", FileMode.COMMIT),
              tuple("dir", FileMode.TREE));
    }
  }

  @Test
  void looksUpEntriesByNamePathAndId() {
    try (Repository repository = Repository.open(workTree);
        Tree tree = repository.findTree(oid("HEAD^{tree}"))) {
      assertThat(tree.get("a.txt").orElseThrow().id()).isEqualTo(oid("HEAD:a.txt"));
      assertThat(tree.get("missing")).isEmpty();
      assertThat(tree.get("dir/b.txt")).isEmpty();

      TreeEntry deep = tree.getPath("dir/sub/deep.txt");
      assertThat(deep).isEqualTo(lsTree("HEAD", "dir/sub/deep.txt").getFirst());
      assertThat(tree.getPath("dir/sub").type()).isEqualTo(ObjectType.TREE);
      assertThatThrownBy(() -> tree.getPath("dir/missing.txt"))
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.NOT_FOUND));

      assertThat(tree.getId(oid("HEAD:run.sh")).orElseThrow().name()).isEqualTo("run.sh");
      assertThat(tree.getId(oid("HEAD:dir/b.txt"))).isEmpty();
    }
  }

  @Test
  void walksEveryEntryLikeGitLsTreeRecursive() {
    try (Repository repository = Repository.open(workTree);
        Tree tree = repository.findTree(oid("HEAD^{tree}"))) {
      List<String> preOrder = new ArrayList<>();
      tree.walk(TreeWalkMode.PRE_ORDER, (root, entry) -> {
        preOrder.add(root + entry.name());
        return TreeWalkResult.OK;
      });
      List<String> postOrder = new ArrayList<>();
      tree.walk(TreeWalkMode.POST_ORDER, (root, entry) -> {
        postOrder.add(root + entry.name());
        return TreeWalkResult.OK;
      });

      assertThat(preOrder)
          .containsExactlyElementsOf(git(workTree, "ls-tree", "-r", "-t", "--name-only", "HEAD").lines().toList());
      assertThat(postOrder).containsExactlyInAnyOrderElementsOf(preOrder);
      assertThat(postOrder.indexOf("dir")).isGreaterThan(postOrder.indexOf("dir/sub/deep.txt"));
      assertThat(postOrder.indexOf("dir/sub")).isGreaterThan(postOrder.indexOf("dir/sub/deep.txt"));
    }
  }

  @Test
  void skipsADirectoryAndStopsWhenTheVisitorSaysSo() {
    try (Repository repository = Repository.open(workTree);
        Tree tree = repository.findTree(oid("HEAD^{tree}"))) {
      List<String> skipped = new ArrayList<>();
      tree.walk(TreeWalkMode.PRE_ORDER, (root, entry) -> {
        skipped.add(root + entry.name());
        return entry.name().equals("dir") ? TreeWalkResult.SKIP : TreeWalkResult.OK;
      });
      List<String> aborted = new ArrayList<>();
      tree.walk(TreeWalkMode.PRE_ORDER, (root, entry) -> {
        aborted.add(root + entry.name());
        return aborted.size() == 2 ? TreeWalkResult.ABORT : TreeWalkResult.OK;
      });

      assertThat(skipped).contains("dir").noneMatch(path -> path.startsWith("dir/"));
      assertThat(skipped).hasSize(7);
      assertThat(aborted).containsExactly("a.txt", "binary.bin");
    }
  }

  @Test
  void reportsAVisitorsExceptionAsTheCause() {
    IllegalStateException thrown = new IllegalStateException("visitor failed");

    try (Repository repository = Repository.open(workTree);
        Tree tree = repository.findTree(oid("HEAD^{tree}"))) {
      assertThatThrownBy(() -> tree.walk(TreeWalkMode.PRE_ORDER, (root, entry) -> {
            throw thrown;
          }))
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.USER))
          .hasCause(thrown);
    }
  }

  @Test
  void readsFilesAtACommitLikeGitCatFile() throws IOException {
    try (Repository repository = Repository.open(workTree);
        Tree tree = repository.findTree(oid("HEAD^{tree}"));
        Blob text = repository.findBlob(tree.getPath("dir/sub/deep.txt").id());
        Blob binary = repository.findBlob(tree.get("binary.bin").orElseThrow().id());
        Blob empty = repository.findBlob(tree.get("empty").orElseThrow().id());
        GitObject old = repository.revParse(first + ":a.txt");
        Blob oldText = old.peelToBlob()) {
      assertThat(text.id()).isEqualTo(oid("HEAD:dir/sub/deep.txt"));
      assertThat(new String(text.content(), StandardCharsets.UTF_8))
          .isEqualTo(git(workTree, "cat-file", "blob", "HEAD:dir/sub/deep.txt") + "\n");
      assertThat(text.size()).isEqualTo(Long.parseLong(git(workTree, "cat-file", "-s", "HEAD:dir/sub/deep.txt")));
      assertThat(text.isBinary()).isFalse();

      assertThat(binary.content()).isEqualTo(Files.readAllBytes(workTree.resolve("binary.bin")));
      assertThat(binary.isBinary()).isTrue();

      assertThat(empty.content()).isEmpty();
      assertThat(empty.size()).isZero();

      assertThat(new String(oldText.content(), StandardCharsets.UTF_8)).isEqualTo("first\n");
    }
  }

  @Test
  void peelsCommitsAndTagsToTreesAndBlobs() {
    git(workTree, "tag", "-a", "-m", "release", "v1", "HEAD");
    git(workTree, "tag", "-a", "-m", "a file", "file-tag", oid("HEAD:a.txt").toString());

    try (Repository repository = Repository.open(workTree);
        GitObject release = repository.revParse("v1");
        Tree releaseTree = release.peelToTree();
        GitObject fileTag = repository.revParse("file-tag");
        Blob taggedFile = fileTag.peelToBlob();
        GitObject file = repository.revParse("HEAD:a.txt")) {
      assertThat(releaseTree.id()).isEqualTo(oid("v1^{tree}"));
      assertThat(new String(taggedFile.content(), StandardCharsets.UTF_8)).isEqualTo("second\n");
      assertThatThrownBy(file::peelToTree)
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.INVALID_SPEC));
      assertThatThrownBy(file::peelToCommit)
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.INVALID_SPEC));
      assertThatThrownBy(fileTag::peelToTree)
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.PEEL));
      assertThatThrownBy(release::peelToBlob)
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.PEEL));
      assertThatThrownBy(() -> repository.findTree(oid("HEAD:a.txt")))
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.NOT_FOUND));
      assertThatThrownBy(() -> repository.findBlob(oid("HEAD^{tree}")))
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.NOT_FOUND));
    }
  }

  @Test
  void readsAnObjectsSizeAndTypeLikeGitCatFile() {
    try (Repository repository = Repository.open(workTree);
        Odb odb = repository.odb()) {
      for (String revision : List.of("HEAD", "HEAD^{tree}", "HEAD:dir", "HEAD:a.txt", "HEAD:binary.bin", "HEAD:empty")) {
        assertThat(odb.readHeader(oid(revision)))
            .isEqualTo(
                new ObjectHeader(
                    Long.parseLong(git(workTree, "cat-file", "-s", revision)),
                    ObjectType.valueOf(git(workTree, "cat-file", "-t", revision).toUpperCase(Locale.ROOT))));
      }
      Oid missing = Oid.fromString("1".repeat(oid("HEAD").toString().length()));
      assertThatThrownBy(() -> odb.readHeader(missing))
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.NOT_FOUND));
    }
  }

  private void cacheInfo(String mode, String content, String path) {
    String id = gitWithInput(workTree, content, "hash-object", "-w", "--stdin");
    git(workTree, "update-index", "--add", "--cacheinfo", mode + "," + id + "," + path);
  }

  private List<TreeEntry> lsTree(String treeish, String... paths) {
    List<String> args = new ArrayList<>(List.of("ls-tree", treeish));
    args.addAll(List.of(paths));
    return git(workTree, args.toArray(String[]::new))
        .lines()
        .map(line -> {
          String[] fields = line.split("[ \t]", 4);
          return new TreeEntry(
              fields[3].substring(fields[3].lastIndexOf('/') + 1),
              Oid.fromString(fields[2]),
              ObjectType.valueOf(fields[1].toUpperCase(Locale.ROOT)),
              mode(fields[0]));
        })
        .toList();
  }

  private static FileMode mode(String octal) {
    return switch (octal) {
      case "040000" -> FileMode.TREE;
      case "100644" -> FileMode.BLOB;
      case "100755" -> FileMode.BLOB_EXECUTABLE;
      case "120000" -> FileMode.LINK;
      case "160000" -> FileMode.COMMIT;
      default -> throw new IllegalArgumentException(octal);
    };
  }

  private Oid oid(String revision) {
    return Oid.fromString(git(workTree, "rev-parse", revision));
  }
}
