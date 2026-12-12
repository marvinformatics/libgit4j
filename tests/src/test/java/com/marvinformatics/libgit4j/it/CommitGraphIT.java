package com.marvinformatics.libgit4j.it;

import static com.marvinformatics.libgit4j.it.GitCli.git;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.marvinformatics.libgit4j.CommitGraphWriter;
import com.marvinformatics.libgit4j.ErrorCode;
import com.marvinformatics.libgit4j.GitException;
import com.marvinformatics.libgit4j.Repository;
import com.marvinformatics.libgit4j.Revwalk;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Writes {@code objects/info/commit-graph} through the public API and checks it with {@code git
 * commit-graph verify}. libgit2 marks every commit-graph it writes as SHA-1, so SHA-256 repositories
 * are refused, and only SHA-1 ones are written.
 */
class CommitGraphIT {

  @TempDir Path workTree;

  @Test
  void writesTheCommitsOfAWalkLikeGitCommitGraphWriteReachable() throws IOException {
    commitThreeTimes("sha1");
    Path commitGraph = workTree.resolve(".git/objects/info/commit-graph");

    try (Repository repository = Repository.open(workTree);
        CommitGraphWriter writer = repository.commitGraphWriter();
        Revwalk everyReference = repository.revwalk().pushGlob("*")) {
      writer.addRevwalk(everyReference);
      byte[] dumped = writer.dump();
      writer.write();

      assertThat(Files.readAllBytes(commitGraph)).isEqualTo(dumped);
    }
    git(workTree, "commit-graph", "verify");
    assertThat(git(workTree, "-c", "core.commitGraph=true", "rev-list", "--all", "--count")).isEqualTo("3");
  }

  @Test
  void writesTheCommitsOfAPackLikeGitCommitGraphWriteStdinPacks() throws IOException {
    commitThreeTimes("sha1");
    git(workTree, "repack", "-q", "-a", "-d");
    Path index;
    try (Stream<Path> packs = Files.list(workTree.resolve(".git/objects/pack"))) {
      index = packs.filter(path -> path.toString().endsWith(".idx")).findFirst().orElseThrow();
    }

    try (Repository repository = Repository.open(workTree);
        CommitGraphWriter writer = repository.commitGraphWriter()) {
      writer.addIndexFile(index).write();
    }
    git(workTree, "commit-graph", "verify");
  }

  @Test
  void refusesAWalkOfAnotherRepository() throws IOException {
    commitThreeTimes("sha1");
    Path other = workTree.resolve("other");
    git(workTree, "init", "-q", "-b", "main", other.toString());

    try (Repository repository = Repository.open(workTree);
        Repository otherRepository = Repository.open(other);
        CommitGraphWriter writer = repository.commitGraphWriter();
        Revwalk otherWalk = otherRepository.revwalk()) {
      assertThatThrownBy(() -> writer.addRevwalk(otherWalk))
          .isInstanceOf(IllegalArgumentException.class)
          .hasMessageContaining("another repository");
    }
  }

  @Test
  void refusesASha256RepositoryBeforeWritingAnything() throws IOException {
    commitThreeTimes("sha256");

    try (Repository repository = Repository.open(workTree)) {
      assertThatThrownBy(repository::commitGraphWriter)
          .hasMessageContaining("SHA-256")
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.NOT_SUPPORTED));
    }
    assertThat(workTree.resolve(".git/objects/info/commit-graph")).doesNotExist();
  }

  private void commitThreeTimes(String objectFormat) throws IOException {
    git(workTree, "init", "-q", "--object-format=" + objectFormat, "-b", "main");
    for (String fileName : new String[] {"one", "two", "three"}) {
      Files.writeString(workTree.resolve(fileName), fileName + "\n");
      git(workTree, "add", fileName);
      git(workTree, "commit", "-q", "-m", fileName);
    }
  }
}
