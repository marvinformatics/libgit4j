package com.marvinformatics.libgit4j.it;

import static com.marvinformatics.libgit4j.it.GitCli.git;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.marvinformatics.libgit4j.Config;
import com.marvinformatics.libgit4j.ErrorCode;
import com.marvinformatics.libgit4j.GitException;
import com.marvinformatics.libgit4j.GitObject;
import com.marvinformatics.libgit4j.InitOptions;
import com.marvinformatics.libgit4j.ObjectFormat;
import com.marvinformatics.libgit4j.Oid;
import com.marvinformatics.libgit4j.Remote;
import com.marvinformatics.libgit4j.Repository;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.Parameter;

/** Checks that {@link Repository} init and open agree with the git CLI on local repositories. */
@BothFormats
class RepositoryTest {

  @Parameter ObjectFormat format;
  @TempDir Path directory;

  @Test
  void initCreatesTheRequestedFormat() {
    try (Repository repository = Repository.init(directory, new InitOptions().objectFormat(format))) {
      assertThat(repository.objectFormat()).isEqualTo(format);
      assertThat(repository.isBare()).isFalse();
      assertThat(repository.workTree()).isPresent();
    }

    assertThat(git(directory, "rev-parse", "--show-object-format")).isEqualTo(format.toString());
    git(directory, "fsck", "--strict");
  }

  @Test
  void initBareHasNoWorkTree() {
    try (Repository repository =
        Repository.init(directory, new InitOptions().objectFormat(format).bare(true))) {
      assertThat(repository.isBare()).isTrue();
      assertThat(repository.workTree()).isEmpty();
    }

    assertThat(git(directory, "rev-parse", "--is-bare-repository")).isEqualTo("true");
  }

  @Test
  void initUsesTheInitialBranch() {
    try (Repository repository =
        Repository.init(directory, new InitOptions().objectFormat(format).initialBranch("trunk"))) {
      assertThatThrownBy(repository::head)
          .isInstanceOfSatisfying(
              GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.UNBORN_BRANCH));
    }

    assertThat(git(directory, "symbolic-ref", "HEAD")).isEqualTo("refs/heads/trunk");
  }

  @Test
  void opensARepositoryWrittenByGitFromItsWorkTreeAndItsGitDir() throws IOException {
    git(directory, "init", "-q", "--object-format=" + format, "-b", "main", ".");
    Files.writeString(directory.resolve("file.txt"), "content\n");
    git(directory, "add", "file.txt");
    git(directory, "commit", "-q", "-m", "first");
    Oid head = Oid.fromString(git(directory, "rev-parse", "HEAD"));

    for (Path path : new Path[] {directory, directory.resolve(".git")}) {
      try (Repository repository = Repository.open(path);
          GitObject object = repository.revParse("HEAD")) {
        assertThat(repository.objectFormat()).isEqualTo(format);
        assertThat(object.id()).isEqualTo(head);
        assertThat(object.id().objectFormat()).isEqualTo(format);
      }
    }
  }

  @Test
  void openingAMissingPathIsNotFound() {
    assertThatThrownBy(() -> Repository.open(directory.resolve("missing")))
        .isInstanceOfSatisfying(
            GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.NOT_FOUND));
  }

  @Test
  void closingTheRepositoryClosesItsHandles() {
    Repository repository = Repository.init(directory, new InitOptions().objectFormat(format));
    Remote remote = repository.addRemote("origin", "https://example.invalid/repo.git");
    Config config = repository.config();

    repository.close();

    assertThatThrownBy(remote::url).isInstanceOf(IllegalStateException.class);
    assertThatThrownBy(() -> config.get("core.bare")).isInstanceOf(IllegalStateException.class);
  }
}
