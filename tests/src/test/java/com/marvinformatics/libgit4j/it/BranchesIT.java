package com.marvinformatics.libgit4j.it;

import static com.marvinformatics.libgit4j.it.GitCli.git;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.marvinformatics.libgit4j.AheadBehind;
import com.marvinformatics.libgit4j.Branch;
import com.marvinformatics.libgit4j.BranchType;
import com.marvinformatics.libgit4j.ErrorCode;
import com.marvinformatics.libgit4j.FileMode;
import com.marvinformatics.libgit4j.GitException;
import com.marvinformatics.libgit4j.InitOptions;
import com.marvinformatics.libgit4j.ObjectFormat;
import com.marvinformatics.libgit4j.Oid;
import com.marvinformatics.libgit4j.Reference;
import com.marvinformatics.libgit4j.ReferenceType;
import com.marvinformatics.libgit4j.Repository;
import com.marvinformatics.libgit4j.Signature;
import com.marvinformatics.libgit4j.TreeBuilder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.Parameter;

/**
 * Lists, looks up, renames, deletes and tracks branches and references through the public API on
 * SHA-1 and SHA-256 repositories, checking each result against the git CLI.
 */
@BothFormats
class BranchesIT {

  @TempDir Path directory;

  @Parameter ObjectFormat format;

  private Oid a;
  private Oid b;
  private Oid c;
  private Oid d;

  @BeforeEach
  void createDivergedMainAndOriginMain() {
    try (Repository repository = init()) {
      repository.addRemote("origin", "https://example.invalid/r.git").close();
      a = commit(repository, "refs/heads/main", "a", List.of());
      b = commit(repository, "refs/remotes/origin/main", "b", List.of(a));
      c = commit(repository, "refs/heads/main", "c", List.of(a));
      d = commit(repository, "refs/heads/main", "d", List.of(c));
      repository.branch("feature", a, false).close();
      repository.tagLightweight("v1", a, false);
    }
  }

  @Test
  void listsLocalAndRemoteTrackingBranchesLikeGitBranch() {
    try (Repository repository = Repository.open(directory)) {
      assertThat(names(repository.branches(BranchType.LOCAL)))
          .containsExactlyInAnyOrder("feature", "main")
          .containsExactlyInAnyOrderElementsOf(git(directory, "branch", "--format=%(refname:short)").lines().toList());
      assertThat(names(repository.branches(BranchType.REMOTE))).containsExactly("origin/main");
      assertThat(names(repository.branches(null))).containsExactlyInAnyOrder("feature", "main", "origin/main");
    }
  }

  @Test
  void findsABranchAndTellsWhetherHeadPointsAtIt() {
    try (Repository repository = Repository.open(directory);
        Branch main = repository.findBranch("main", BranchType.LOCAL);
        Branch feature = repository.findBranch("feature", BranchType.LOCAL)) {
      assertThat(main.reference().name()).isEqualTo("refs/heads/main");
      assertThat(main.reference().target()).contains(d);
      assertThat(main.isHead()).isTrue();
      assertThat(main.isCheckedOut()).isFalse();
      assertThat(feature.isHead()).isFalse();
      assertThatThrownBy(() -> repository.findBranch("origin/main", BranchType.LOCAL))
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.NOT_FOUND));
    }
  }

  @Test
  void renamesAndDeletesABranch() {
    try (Repository repository = Repository.open(directory);
        Branch feature = repository.findBranch("feature", BranchType.LOCAL);
        Branch renamed = feature.rename("topic", false)) {
      assertThat(renamed.name()).isEqualTo("topic");
      assertThat(git(directory, "branch", "--format=%(refname:short)").lines()).containsExactly("main", "topic");
      assertThatThrownBy(() -> renamed.rename("main", false))
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.EXISTS));

      renamed.delete();

      assertThat(git(directory, "branch", "--format=%(refname:short)")).isEqualTo("main");
    }
  }

  @Test
  void validatesBranchNamesLikeCheckRefFormat() {
    assertThat(Branch.nameIsValid("feature/x")).isTrue();
    assertThat(Branch.nameIsValid("a..b")).isFalse();
    assertThat(Branch.nameIsValid("HEAD")).isFalse();
  }

  @Test
  void setsReadsAndUnsetsTheUpstream() {
    try (Repository repository = Repository.open(directory);
        Branch main = repository.findBranch("main", BranchType.LOCAL)) {
      assertThat(main.upstream()).isEmpty();

      main.setUpstream("origin/main");

      assertThat(git(directory, "rev-parse", "--abbrev-ref", "main@{upstream}")).isEqualTo("origin/main");
      try (Branch upstream = main.upstream().orElseThrow()) {
        assertThat(upstream.name()).isEqualTo("origin/main");
      }
      assertThat(repository.branchUpstreamName("refs/heads/main")).isEqualTo("refs/remotes/origin/main");
      assertThat(repository.branchUpstreamRemote("refs/heads/main")).isEqualTo("origin");
      assertThat(repository.branchUpstreamMerge("refs/heads/main")).isEqualTo("refs/heads/main");
      assertThat(repository.branchRemoteName("refs/remotes/origin/main")).isEqualTo("origin");

      main.setUpstream(null);

      assertThat(main.upstream()).isEmpty();
      assertThatThrownBy(() -> repository.branchUpstreamName("refs/heads/main"))
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.NOT_FOUND));
    }
  }

  @Test
  void countsAheadAndBehindLikeRevList() {
    try (Repository repository = Repository.open(directory)) {
      assertThat(repository.graphAheadBehind(d, b)).isEqualTo(new AheadBehind(2, 1));
      assertThat(git(directory, "rev-list", "--left-right", "--count", "main...origin/main")).isEqualTo("2\t1");
      assertThat(repository.graphDescendantOf(d, a)).isTrue();
      assertThat(repository.graphDescendantOf(d, b)).isFalse();
      assertThat(repository.graphDescendantOf(d, d)).isFalse();
      assertThat(repository.graphReachableFromAny(a, List.of(b, d))).isTrue();
      assertThat(repository.graphReachableFromAny(d, List.of(d))).isTrue();
      assertThat(repository.graphReachableFromAny(c, List.of(b))).isFalse();
    }
  }

  @Test
  void looksUpReferencesByFullAndShortName() {
    try (Repository repository = Repository.open(directory);
        Reference tag = repository.findReference("refs/tags/v1");
        Reference remote = repository.resolveReferenceFromShortName("origin/main")) {
      assertThat(tag.isTag()).isTrue();
      assertThat(tag.shorthand()).isEqualTo("v1");
      assertThat(tag.kind()).isEqualTo(ReferenceType.DIRECT);
      assertThat(remote.name()).isEqualTo("refs/remotes/origin/main");
      assertThat(remote.isRemote()).isTrue();
      assertThat(remote.isBranch()).isFalse();
      assertThat(repository.referenceNameToId("HEAD")).isEqualTo(d);
      assertThat(repository.referenceNames(null))
          .containsExactlyInAnyOrderElementsOf(git(directory, "for-each-ref", "--format=%(refname)").lines().toList());
      assertThat(repository.referenceNames("refs/heads/*"))
          .containsExactlyInAnyOrder("refs/heads/feature", "refs/heads/main");
      assertThatThrownBy(() -> repository.findReference("refs/heads/missing"))
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.NOT_FOUND));
    }
  }

  @Test
  void createsResolvesMovesRenamesAndDeletesReferences() {
    try (Repository repository = Repository.open(directory);
        Reference symbolic =
            repository.referenceSymbolic("refs/remotes/origin/HEAD", "refs/remotes/origin/main", false, null);
        Reference resolved = symbolic.resolve();
        Reference feature = repository.findReference("refs/heads/feature");
        Reference moved = feature.setTarget(c, "move feature");
        Reference renamed = moved.rename("refs/heads/topic", false, null)) {
      assertThat(symbolic.kind()).isEqualTo(ReferenceType.SYMBOLIC);
      assertThat(symbolic.symbolicTarget()).contains("refs/remotes/origin/main");
      assertThat(symbolic.target()).isEmpty();
      assertThat(resolved.target()).contains(b);
      assertThat(git(directory, "symbolic-ref", "refs/remotes/origin/HEAD")).isEqualTo("refs/remotes/origin/main");
      assertThat(git(directory, "rev-parse", "refs/heads/topic")).isEqualTo(c.toString());

      renamed.delete();

      assertThat(repository.referenceNames("refs/heads/*")).containsExactly("refs/heads/main");
    }
  }

  @Test
  void pointsHeadAtAnotherBranch() {
    try (Repository repository = Repository.open(directory)) {
      repository.setHead("refs/heads/feature");

      assertThat(git(directory, "symbolic-ref", "HEAD")).isEqualTo("refs/heads/feature");
      try (Branch feature = repository.findBranch("feature", BranchType.LOCAL)) {
        assertThat(feature.isHead()).isTrue();
      }
    }
  }

  private Repository init() {
    return Repository.init(directory, new InitOptions().bare(true).objectFormat(format).initialBranch("main"));
  }

  private static List<String> names(List<Branch> branches) {
    try {
      return branches.stream().map(Branch::name).toList();
    } finally {
      branches.forEach(Branch::close);
    }
  }

  private static Oid commit(Repository repository, String branch, String name, List<Oid> parents) {
    try (TreeBuilder tree = repository.treeBuilder()) {
      tree.insert(name, repository.blob(name.getBytes(StandardCharsets.UTF_8)), FileMode.BLOB);
      Signature signature =
          new Signature("Author", "author@example.invalid", OffsetDateTime.parse("2026-01-01T00:00:00-03:00"));
      return repository.commit(branch, signature, signature, name, tree.write(), parents);
    }
  }
}
