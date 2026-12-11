package com.marvinformatics.libgit4j.it;

import static com.marvinformatics.libgit4j.it.GitCli.git;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.marvinformatics.libgit4j.DescribeOptions;
import com.marvinformatics.libgit4j.ErrorClass;
import com.marvinformatics.libgit4j.GitException;
import com.marvinformatics.libgit4j.Index;
import com.marvinformatics.libgit4j.InitOptions;
import com.marvinformatics.libgit4j.ObjectFormat;
import com.marvinformatics.libgit4j.Oid;
import com.marvinformatics.libgit4j.Repository;
import com.marvinformatics.libgit4j.Signature;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.Parameter;

/** Checks {@link Repository#describe} and {@link Repository#describeWorkTree} against {@code git describe}. */
@BothFormats
class DescribeIT {

  private static final Signature AUTHOR =
      new Signature("libgit4j", "libgit4j@example.invalid", OffsetDateTime.parse("2026-01-02T03:04:05-03:00"));

  @TempDir Path workTree;

  @Parameter ObjectFormat format;

  private Oid one;
  private Oid two;
  private Oid three;

  @BeforeEach
  void tagTheFirstCommitAnnotatedAndTheSecondLightweight() throws IOException {
    List<Oid> commits = new ArrayList<>();
    try (Repository repository =
            Repository.init(workTree, new InitOptions().objectFormat(format).initialBranch("main"));
        Index index = repository.index()) {
      for (String name : List.of("one", "two", "three")) {
        Files.writeString(workTree.resolve("file.txt"), name + "\n");
        index.addAll();
        index.write();
        List<Oid> parents = commits.isEmpty() ? List.of() : List.of(commits.getLast());
        commits.add(repository.commit("HEAD", AUTHOR, AUTHOR, name, index.writeTree(), parents));
      }
      one = commits.get(0);
      two = commits.get(1);
      three = commits.get(2);
      repository.tag("v1.0", one, AUTHOR, "Release 1.0\n", false);
      repository.tagLightweight("light", two, false);
    }
  }

  @Test
  void describesLikeGitDescribe() {
    try (Repository repository = Repository.open(workTree)) {
      assertThat(repository.describe(three, new DescribeOptions())).isEqualTo(git(workTree, "describe", three.toString()));
      assertThat(repository.describe(three, new DescribeOptions().tags(true)))
          .isEqualTo(git(workTree, "describe", "--tags", three.toString()))
          .startsWith("light-1-g");
      assertThat(repository.describe(three, new DescribeOptions().abbreviatedSize(0))).isEqualTo("v1.0");
      assertThat(repository.describe(one, new DescribeOptions())).isEqualTo("v1.0");
      assertThat(repository.describe(one, new DescribeOptions().alwaysUseLongFormat(true)))
          .isEqualTo(git(workTree, "describe", "--long", one.toString()));
      assertThat(repository.describe(three, new DescribeOptions().all(true))).isEqualTo("heads/main");
    }
  }

  @Test
  void failsWithoutAMatchingTagUnlessFallingBackToTheId() {
    try (Repository repository = Repository.open(workTree)) {
      assertThatThrownBy(() -> repository.describe(three, new DescribeOptions().pattern("x*")))
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.errorClass()).isEqualTo(ErrorClass.DESCRIBE))
          .hasMessageContaining("cannot describe");
      assertThat(repository.describe(three, new DescribeOptions().pattern("x*").showCommitIdAsFallback(true)))
          .isEqualTo(three.toString().substring(0, 7));
      assertThat(repository.describe(three, new DescribeOptions().pattern("v*")))
          .isEqualTo(git(workTree, "describe", "--match", "v*", three.toString()));
    }
  }

  @Test
  void describesTheWorkTreeWithADirtySuffix() throws IOException {
    try (Repository repository = Repository.open(workTree)) {
      DescribeOptions options = new DescribeOptions().tags(true).dirtySuffix("-dirty");
      String clean = repository.describeWorkTree(options);
      Files.writeString(workTree.resolve("file.txt"), "changed\n");

      assertThat(repository.describeWorkTree(options))
          .isEqualTo(clean + "-dirty")
          .isEqualTo(git(workTree, "describe", "--tags", "--dirty"));
    }
  }
}
