package com.marvinformatics.libgit4j.it;

import static com.marvinformatics.libgit4j.it.GitCli.git;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.marvinformatics.libgit4j.Config;
import com.marvinformatics.libgit4j.ErrorCode;
import com.marvinformatics.libgit4j.FetchOptions;
import com.marvinformatics.libgit4j.FileMode;
import com.marvinformatics.libgit4j.GitException;
import com.marvinformatics.libgit4j.GitObject;
import com.marvinformatics.libgit4j.Index;
import com.marvinformatics.libgit4j.InitOptions;
import com.marvinformatics.libgit4j.ObjectFormat;
import com.marvinformatics.libgit4j.ObjectType;
import com.marvinformatics.libgit4j.Oid;
import com.marvinformatics.libgit4j.Reference;
import com.marvinformatics.libgit4j.Remote;
import com.marvinformatics.libgit4j.Repository;
import com.marvinformatics.libgit4j.Signature;
import com.marvinformatics.libgit4j.Submodule;
import com.marvinformatics.libgit4j.TreeBuilder;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.Parameter;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Exercises the write side of the public API, {@link Index}, {@link Signature}, {@link
 * Repository#commit}, branches, tags, {@link TreeBuilder}, submodule add and push, on SHA-1 and
 * SHA-256 repositories, checking each result with the git CLI.
 */
@BothFormats
class WriteIT {

  private static final Signature AUTHOR =
      new Signature("libgit4j", "libgit4j@example.invalid", OffsetDateTime.parse("2026-01-02T03:04:05-03:00"));

  @TempDir Path scratch;

  @Parameter ObjectFormat format;

  @Test
  void commitsTheWholeWorkTreeLikeGitAddAllAndCommit() throws IOException {
    Path workTree = scratch.resolve("work");
    try (Repository repository = init(workTree)) {
      Files.writeString(workTree.resolve("gone.txt"), "gone\n");
      Files.createDirectories(workTree.resolve("dir"));
      Files.writeString(workTree.resolve("dir").resolve("kept.txt"), "kept\n");
      Oid first = commitWorkTree(repository, "first", List.of());
      Files.delete(workTree.resolve("gone.txt"));
      Oid second = commitWorkTree(repository, "second", List.of(first));

      try (Reference head = repository.head()) {
        assertThat(head.name()).isEqualTo("refs/heads/main");
        assertThat(head.target()).contains(second);
      }
      assertThat(second.objectFormat()).isEqualTo(format);
    }
    assertThat(git(workTree, "status", "--porcelain")).isEmpty();
    assertThat(git(workTree, "ls-tree", "-r", "--name-only", "HEAD")).isEqualTo("dir/kept.txt");
    assertThat(git(workTree, "log", "--format=%an <%ae> %ad %cn <%ce> %cd %s", "--date=iso-strict"))
        .isEqualTo(
            """
            libgit4j <libgit4j@example.invalid> 2026-01-02T03:04:05-03:00 libgit4j <libgit4j@example.invalid> \
            2026-01-02T03:04:05-03:00 second
            libgit4j <libgit4j@example.invalid> 2026-01-02T03:04:05-03:00 libgit4j <libgit4j@example.invalid> \
            2026-01-02T03:04:05-03:00 first""");
  }

  @Test
  void stagesOnlyWhatThePathspecsMatch() throws IOException {
    Path workTree = scratch.resolve("work");
    try (Repository repository = init(workTree);
        Index index = repository.index()) {
      Files.createDirectories(workTree.resolve("dir"));
      Files.writeString(workTree.resolve("dir").resolve("staged.txt"), "staged\n");
      Files.writeString(workTree.resolve("left.txt"), "left\n");

      index.addAll(List.of("dir"));
      index.write();
    }
    assertThat(git(workTree, "status", "--porcelain")).isEqualTo("A  dir/staged.txt\n?? left.txt");
  }

  @Test
  void theSameFilesSignatureAndMessageGiveTheSameCommitId() throws IOException {
    Path one = scratch.resolve("one");
    Path two = scratch.resolve("two");
    try (Repository first = init(one);
        Repository second = init(two)) {
      Files.writeString(one.resolve("file"), "same\n");
      Files.writeString(two.resolve("file"), "same\n");

      assertThat(commitWorkTree(first, "same", List.of())).isEqualTo(commitWorkTree(second, "same", List.of()));
    }
  }

  @Test
  void stagesSymbolicLinksAsLinksWithoutFollowingThem() throws IOException {
    Path workTree = scratch.resolve("work");
    try (Repository repository = init(workTree)) {
      enableSymlinks(repository);
      Files.createDirectories(workTree.resolve("lib"));
      Files.createSymbolicLink(workTree.resolve("lnk"), Path.of(".."));
      Files.createSymbolicLink(workTree.resolve("lib").resolve("build"), Path.of("..", "..", "outside"));
      commitWorkTree(repository, "links", List.of());
    }
    assertThat(git(workTree, "ls-tree", "-r", "--format=%(objectmode) %(path)", "HEAD"))
        .isEqualTo("120000 lib/build\n120000 lnk");
    assertThat(git(workTree, "cat-file", "-p", "HEAD:lnk")).isEqualTo("..");
  }

  @Test
  void theIndexRefusesASymlinkedGitmodulesThatATreeBuilderWritesAndACloneRefuses(@TempDir Path target)
      throws IOException {
    Path workTree = scratch.resolve("work");
    try (Repository repository = init(workTree);
        Index index = repository.index();
        TreeBuilder tree = repository.treeBuilder()) {
      enableSymlinks(repository);
      Files.createSymbolicLink(workTree.resolve(".gitmodules"), Path.of("..", "outside"));
      assertThatThrownBy(() -> index.addPath(".gitmodules"))
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.GENERIC))
          .hasMessageContaining("invalid path: '.gitmodules'");

      Oid link = repository.blob("../outside".getBytes(StandardCharsets.UTF_8));
      Oid tracked = repository.blob("tracked\n".getBytes(StandardCharsets.UTF_8));
      tree.insert(".gitmodules", link, FileMode.LINK).insert("tracked", tracked, FileMode.BLOB);
      repository.commit("HEAD", AUTHOR, AUTHOR, "symlinked .gitmodules", tree.write(), List.of());
    }
    assertThat(git(workTree, "ls-tree", "--format=%(objectmode) %(path)", "HEAD"))
        .isEqualTo("120000 .gitmodules\n100644 tracked");

    assertThatThrownBy(() -> Repository.clone(workTree.toString(), target))
        .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.GENERIC))
        .hasMessageContaining("invalid path '.gitmodules'");
  }

  @Test
  void createsBranchesLightweightTagsAndAnnotatedTags() throws IOException {
    Path workTree = scratch.resolve("work");
    try (Repository repository = init(workTree)) {
      Files.writeString(workTree.resolve("file"), "file\n");
      Oid commit = commitWorkTree(repository, "tagged", List.of());

      try (Reference feature = repository.branch("feature", commit, false)) {
        assertThat(feature.name()).isEqualTo("refs/heads/feature");
        assertThat(feature.target()).contains(commit);
      }
      assertThatThrownBy(() -> repository.branch("feature", commit, false))
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.EXISTS));
      assertThat(repository.tagLightweight("lightweight", commit, false)).isEqualTo(commit);
      Oid annotated = repository.tag("annotated", commit, AUTHOR, "release\n", false);

      try (GitObject lightweight = repository.revParse("refs/tags/lightweight");
          GitObject tag = repository.revParse("refs/tags/annotated");
          GitObject tagged = repository.revParse("annotated^{commit}")) {
        assertThat(lightweight.id()).isEqualTo(commit);
        assertThat(tag.id()).isEqualTo(annotated);
        assertThat(tag.type()).isEqualTo(ObjectType.TAG);
        assertThat(tagged.id()).isEqualTo(commit);
      }
    }
    assertThat(git(workTree, "cat-file", "-p", "annotated"))
        .contains("tag annotated\ntagger libgit4j <libgit4j@example.invalid> 1767333845 -0300\n\nrelease");
  }

  @ParameterizedTest(name = "relative URL: {0}")
  @ValueSource(booleans = {false, true})
  void addsASubmoduleFromALocalPathAndCommitsIt(boolean relative) throws IOException {
    Path lib = scratch.resolve("lib");
    Path parentWorkTree = scratch.resolve("parent");
    Oid libCommit;
    try (Repository libRepository = init(lib)) {
      Files.writeString(lib.resolve("lib.txt"), "lib\n");
      libCommit = commitWorkTree(libRepository, "lib", List.of());
    }
    String url = relative ? "../lib" : lib.toString();

    try (Repository parent = init(parentWorkTree)) {
      Submodule submodule = parent.addSubmodule(url, "lib", new FetchOptions().allowFileProtocol(true));
      commitWorkTree(parent, "add lib", List.of());

      assertThat(submodule.name()).isEqualTo("lib");
      assertThat(submodule.headId()).contains(libCommit);
      assertThat(submodule.workTreeId()).contains(libCommit);
      assertThat(parent.gitDir().resolve("modules").resolve("lib")).isDirectory();
    }
    assertThat(git(parentWorkTree, "ls-files", "--stage", "lib")).isEqualTo("160000 " + libCommit + " 0\tlib");
    assertThat(git(parentWorkTree, "config", "--file", ".gitmodules", "submodule.lib.url")).isEqualTo(url);
    assertThat(git(parentWorkTree, "status", "--porcelain")).isEmpty();
    assertThat(parentWorkTree.resolve("lib").resolve("lib.txt")).hasContent("lib");
  }

  @Test
  void refusesALocalSubmoduleUrlUnlessTheFileProtocolIsAllowed() throws IOException {
    Path lib = scratch.resolve("lib");
    Path parentWorkTree = scratch.resolve("parent");
    try (Repository libRepository = init(lib)) {
      Files.writeString(lib.resolve("lib.txt"), "lib\n");
      commitWorkTree(libRepository, "lib", List.of());
    }

    try (Repository parent = init(parentWorkTree)) {
      assertThatThrownBy(() -> parent.addSubmodule(lib.toString(), "lib"))
          .isInstanceOfSatisfying(
              GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.NOT_SUPPORTED))
          .hasMessageContaining("allowFileProtocol");
    }
    assertThat(parentWorkTree.resolve(".gitmodules")).doesNotExist();
  }

  @Test
  void pushesToALocalBareOriginAndForcesAnUnrelatedHistoryOverIt() throws IOException {
    Path origin = scratch.resolve("origin.git");
    Path one = scratch.resolve("one");
    Path two = scratch.resolve("two");
    Repository.init(origin, new InitOptions().bare(true).objectFormat(format).initialBranch("main")).close();
    Oid first;
    Oid unrelated;
    try (Repository repository = init(one);
        Remote remote = repository.remoteAnonymous(origin.toString())) {
      Files.writeString(one.resolve("file"), "one\n");
      first = commitWorkTree(repository, "one", List.of());
      remote.push(List.of("refs/heads/main:refs/heads/main"));
    }
    assertThat(mainOf(origin)).isEqualTo(first);

    try (Repository repository = init(two);
        Remote remote = repository.remoteAnonymous(origin.toUri().toString())) {
      Files.writeString(two.resolve("file"), "two\n");
      unrelated = commitWorkTree(repository, "two", List.of());

      assertThatThrownBy(() -> remote.push(List.of("refs/heads/main:refs/heads/main")))
          .isInstanceOfSatisfying(
              GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.NOT_FAST_FORWARD));
      assertThat(mainOf(origin)).isEqualTo(first);
      remote.push(List.of("+refs/heads/main:refs/heads/main"));
    }
    assertThat(mainOf(origin)).isEqualTo(unrelated);
  }

  @ParameterizedTest
  @ValueSource(booleans = {false, true})
  void pushesToALocalPushUrlRatherThanTheUrl(boolean configuredRefspecs) throws IOException {
    Path fetchedFrom = scratch.resolve("fetched-from.git");
    Path pushedTo = scratch.resolve("pushed-to.git");
    Path workTree = scratch.resolve("work");
    for (Path bare : List.of(fetchedFrom, pushedTo)) {
      Repository.init(bare, new InitOptions().bare(true).objectFormat(format).initialBranch("main")).close();
    }
    Oid commit;
    try (Repository repository = init(workTree)) {
      git(workTree, "remote", "add", "origin", fetchedFrom.toString());
      git(workTree, "remote", "set-url", "--push", "origin", pushedTo.toString());
      git(workTree, "config", "remote.origin.push", "refs/heads/main:refs/heads/main");
      Files.writeString(workTree.resolve("file"), "pushed\n");
      commit = commitWorkTree(repository, "pushed", List.of());

      try (Remote remote = repository.findRemote("origin")) {
        assertThat(remote.pushUrl()).isEqualTo(pushedTo.toString());
        assertThat(remote.pushRefspecs()).containsExactly("refs/heads/main:refs/heads/main");
        remote.push(configuredRefspecs ? List.of() : List.of("refs/heads/main:refs/heads/main"));
      }
    }
    assertThat(mainOf(pushedTo)).isEqualTo(commit);
    assertThat(git(workTree, "rev-parse", "refs/remotes/origin/main")).isEqualTo(commit.toString());
    assertThat(git(fetchedFrom, "for-each-ref")).isEmpty();
  }

  @Test
  void pushesThroughARemoteThatHasOnlyAPushUrl() throws IOException {
    Path pushedTo = scratch.resolve("pushed-to.git");
    Path workTree = scratch.resolve("work");
    Repository.init(pushedTo, new InitOptions().bare(true).objectFormat(format).initialBranch("main")).close();
    Oid commit;
    try (Repository repository = init(workTree)) {
      git(workTree, "config", "remote.backup.pushurl", pushedTo.toString());
      Files.writeString(workTree.resolve("file"), "pushed\n");
      commit = commitWorkTree(repository, "pushed", List.of());

      try (Remote remote = repository.findRemote("backup")) {
        assertThat(remote.url()).isNull();
        assertThat(remote).hasToString("backup " + pushedTo);
        remote.push(List.of("refs/heads/main:refs/heads/main"));
      }
    }
    assertThat(mainOf(pushedTo)).isEqualTo(commit);
  }

  @Test
  void aReferenceTheRemoteRejectsFailsThePushNamingIt() throws IOException {
    Path origin = scratch.resolve("origin.git");
    Path workTree = scratch.resolve("work");
    Repository.init(origin, new InitOptions().bare(true).objectFormat(format).initialBranch("main")).close();
    Files.createFile(origin.resolve("refs").resolve("heads").resolve("locked.lock"));
    try (Repository repository = init(workTree);
        Remote remote = repository.remoteAnonymous(origin.toString())) {
      Files.writeString(workTree.resolve("file"), "file\n");
      Oid commit = commitWorkTree(repository, "file", List.of());

      assertThatThrownBy(() -> remote.push(List.of("refs/heads/main:refs/heads/main", "refs/heads/main:refs/heads/locked")))
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.GENERIC))
          .hasMessageStartingWith("the remote rejected refs/heads/locked (failed to lock file");
      assertThat(mainOf(origin)).isEqualTo(commit);
    }
  }

  @Test
  void writesACommitIntoABareRepositoryWithoutAnIndexOrWorkTree() {
    Path bare = scratch.resolve("bare.git");
    try (Repository repository =
            Repository.init(bare, new InitOptions().bare(true).objectFormat(format).initialBranch("main"));
        TreeBuilder docs = repository.treeBuilder();
        TreeBuilder root = repository.treeBuilder()) {
      docs.insert("guide.md", repository.blob("# Guide\n".getBytes(StandardCharsets.UTF_8)), FileMode.BLOB);
      root.insert("docs", docs.write(), FileMode.TREE)
          .insert("run.sh", repository.blob("#!/bin/sh\n".getBytes(StandardCharsets.UTF_8)), FileMode.BLOB_EXECUTABLE);
      Oid commit = repository.commit(null, AUTHOR, AUTHOR, "fixture", root.write(), List.of());
      repository.reference("refs/heads/main", commit, false, "fixture").close();

      try (Reference head = repository.head()) {
        assertThat(head.target()).contains(commit);
      }
    }
    assertThat(git(bare, "ls-tree", "-r", "--format=%(objectmode) %(path)", "main"))
        .isEqualTo("100644 docs/guide.md\n100755 run.sh");
  }

  private Repository init(Path workTree) {
    return Repository.init(workTree, new InitOptions().objectFormat(format).initialBranch("main"));
  }

  private static Oid commitWorkTree(Repository repository, String message, List<Oid> parents) {
    try (Index index = repository.index()) {
      index.addAll();
      index.write();
      return repository.commit("HEAD", AUTHOR, AUTHOR, message, index.writeTree(), parents);
    }
  }

  private static void enableSymlinks(Repository repository) {
    try (Config config = repository.config()) {
      config.set("core.symlinks", "true");
    }
  }

  private static Oid mainOf(Path repositoryPath) {
    try (Repository repository = Repository.open(repositoryPath);
        GitObject main = repository.revParse("refs/heads/main")) {
      return main.id();
    }
  }
}
