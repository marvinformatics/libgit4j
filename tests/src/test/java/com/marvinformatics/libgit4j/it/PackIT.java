package com.marvinformatics.libgit4j.it;

import static com.marvinformatics.libgit4j.it.GitCli.git;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.marvinformatics.libgit4j.ObjectFormat;
import com.marvinformatics.libgit4j.Oid;
import com.marvinformatics.libgit4j.PackBuilder;
import com.marvinformatics.libgit4j.Repository;
import com.marvinformatics.libgit4j.Revwalk;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.Parameter;

/**
 * Packs references with {@link Repository#packRefs} and objects with {@link PackBuilder} on SHA-1 and
 * SHA-256 repositories, checking each result with {@code git pack-refs}, {@code git verify-pack},
 * {@code git index-pack} and {@code git fsck}.
 */
@BothFormats
class PackIT {

  @TempDir Path scratch;

  @Parameter ObjectFormat format;

  private Path workTree;

  @BeforeEach
  void commitOnTwoBranchesWithTags() throws IOException {
    workTree = createRepository("work");
  }

  @Test
  void packsEveryLooseReferenceLikeGitPackRefsAll() throws IOException {
    Path twin = copy(workTree, scratch.resolve("twin"));
    String references = git(workTree, "for-each-ref", "--format=%(refname) %(objectname)");

    try (Repository repository = Repository.open(workTree)) {
      repository.packRefs();
    }
    git(twin, "pack-refs", "--all");

    assertThat(looseReferences(workTree)).isEmpty();
    assertThat(git(workTree, "for-each-ref", "--format=%(refname) %(objectname)")).isEqualTo(references);
    assertThat(packedReferences(workTree)).isEqualTo(packedReferences(twin));
  }

  @Test
  void writesEveryReachableObjectIntoOnePackLikeGitRepack() {
    long reachableObjects = git(workTree, "rev-list", "--objects", "--all").lines().count();

    String name;
    try (Repository repository = Repository.open(workTree);
        PackBuilder packBuilder = repository.packBuilder();
        Revwalk everyReference = repository.revwalk().pushGlob("*")) {
      assertThat(packBuilder.name()).isEmpty();
      packBuilder.insertWalk(everyReference);
      for (String tag : List.of("v1", "v2")) {
        packBuilder.insert(Oid.fromString(git(workTree, "rev-parse", "refs/tags/" + tag)), null);
      }
      packBuilder.write();

      assertThat(packBuilder.objectCount()).isEqualTo(reachableObjects);
      assertThat(packBuilder.written()).isEqualTo(packBuilder.objectCount());
      name = packBuilder.name().orElseThrow();
    }

    String index = ".git/objects/pack/pack-" + name + ".idx";
    git(workTree, "verify-pack", index);
    git(workTree, "prune-packed");
    assertThat(git(workTree, "count-objects", "-v")).contains("count: 0\n");
    git(workTree, "fsck", "--full", "--strict");
  }

  @Test
  void refusesAWalkLimitedToPathsAndForgetsAWalkItRanLikeGitRevList() throws IOException {
    git(workTree, "switch", "-q", "-c", "p-base");
    Files.writeString(workTree.resolve("p.txt"), "0\n");
    git(workTree, "add", "p.txt");
    git(workTree, "commit", "-q", "-m", "p base");
    git(workTree, "switch", "-q", "-c", "p-side");
    Files.writeString(workTree.resolve("p.txt"), "1\n");
    git(workTree, "commit", "-q", "-am", "p on the side");
    Oid side = Oid.fromString(git(workTree, "rev-parse", "HEAD"));
    git(workTree, "switch", "-q", "p-base");
    Files.writeString(workTree.resolve("p.txt"), "1\n");
    git(workTree, "commit", "-q", "-am", "p on the main line");
    git(workTree, "merge", "-q", "--no-ff", "-m", "same p", "p-side");
    Oid merge = Oid.fromString(git(workTree, "rev-parse", "HEAD"));
    List<Oid> expected =
        git(workTree, "rev-list", merge.toString(), "--", "p.txt").lines().map(Oid::fromString).toList();

    try (Repository repository = Repository.open(workTree);
        PackBuilder packBuilder = repository.packBuilder();
        Revwalk limited = repository.revwalk().pushGlob("*").paths(List.of("a.txt"));
        Revwalk walk = repository.revwalk().push(side)) {
      assertThatThrownBy(() -> packBuilder.insertWalk(limited)).isInstanceOf(IllegalArgumentException.class);
      assertThat(packBuilder.objectCount()).isZero();

      packBuilder.insertWalk(walk);

      assertThat(packBuilder.objectCount()).isPositive();
      walk.push(merge).paths(List.of("p.txt"));
      List<Oid> shown = new ArrayList<>();
      for (Optional<Oid> next = walk.next(); next.isPresent(); next = walk.next()) {
        shown.add(next.orElseThrow());
      }
      assertThat(shown).containsExactlyInAnyOrderElementsOf(expected).doesNotContain(side);
    }
  }

  @Test
  void repacksARepositoryGitGcAlreadyPacked() throws IOException {
    git(workTree, "gc", "-q");
    long reachableObjects = git(workTree, "rev-list", "--objects", "--all").lines().count();
    Path pack = scratch.resolve("repacked.pack");

    try (Repository repository = Repository.open(workTree);
        PackBuilder packBuilder = repository.packBuilder();
        Revwalk everyReference = repository.revwalk().pushGlob("*")) {
      packBuilder.insertWalk(everyReference).insertRecursive(Oid.fromString(git(workTree, "rev-parse", "v1")), null);
      Files.write(pack, packBuilder.writeToBytes());

      assertThat(packBuilder.objectCount()).isEqualTo(reachableObjects);
    }

    git(workTree, "index-pack", objectFormatOption(), pack.toString());
    String verified = git(workTree, "verify-pack", "-v", pack.toString().replace(".pack", ".idx"));
    assertThat(verified.lines().filter(line -> line.matches("[0-9a-f]{40,64} .*")).count()).isEqualTo(reachableObjects);
  }

  @Test
  void writesACommitWithItsTreeButNotItsParents() throws IOException {
    Path packs = Files.createDirectories(scratch.resolve("packs"));
    Oid head = Oid.fromString(git(workTree, "rev-parse", "HEAD"));

    try (Repository repository = Repository.open(workTree);
        PackBuilder packBuilder = repository.packBuilder()) {
      packBuilder.insertCommit(head).write(packs);

      assertThat(packBuilder.objectCount())
          .isEqualTo(1 + git(workTree, "ls-tree", "-r", "-t", "HEAD").lines().count() + 1);
    }

    String index;
    try (Stream<Path> files = Files.list(packs)) {
      index = files.map(Path::toString).filter(file -> file.endsWith(".idx")).findFirst().orElseThrow();
    }
    assertThat(git(workTree, "verify-pack", "-v", index)).contains(head + " commit");
  }

  @Test
  void streamsAnAnnotatedTagWithItsCommitAndTreeInAPackGitCanIndex() throws IOException {
    Path pack = scratch.resolve("stream.pack");
    Oid tag = Oid.fromString(git(workTree, "rev-parse", "refs/tags/v1"));
    Oid commit = Oid.fromString(git(workTree, "rev-parse", "v1^{commit}"));

    try (Repository repository = Repository.open(workTree);
        PackBuilder packBuilder = repository.packBuilder()) {
      packBuilder.setThreads(1);
      Files.write(pack, packBuilder.insertRecursive(tag, null).writeToBytes());

      assertThat(packBuilder.objectCount())
          .isEqualTo(2 + git(workTree, "ls-tree", "-r", "-t", commit.toString()).lines().count() + 1);
    }

    git(workTree, "index-pack", objectFormatOption(), pack.toString());
    assertThat(git(workTree, "verify-pack", "-v", pack.toString().replace(".pack", ".idx")))
        .contains(tag + " tag", commit + " commit");
  }

  private Path createRepository(String name) throws IOException {
    Path repository = scratch.resolve(name);
    git(scratch, "init", "-q", objectFormatOption(), "-b", "main", repository.toString());
    for (String file : List.of("one", "two")) {
      Files.createDirectories(repository.resolve("dir"));
      Files.writeString(repository.resolve("dir").resolve(file), file + "\n");
      git(repository, "add", ".");
      git(repository, "commit", "-q", "-m", file);
    }
    git(repository, "tag", "-a", "-m", "v1", "v1", "HEAD~1");
    git(repository, "tag", "v2");
    git(repository, "branch", "side", "HEAD~1");
    return repository;
  }

  private String objectFormatOption() {
    return "--object-format=" + format.name().toLowerCase(Locale.ROOT);
  }

  private static Path copy(Path source, Path target) throws IOException {
    try (Stream<Path> paths = Files.walk(source)) {
      for (Path path : paths.toList()) {
        Files.copy(path, target.resolve(source.relativize(path).toString()));
      }
    }
    return target;
  }

  private static List<String> looseReferences(Path repository) throws IOException {
    try (Stream<Path> files = Files.walk(repository.resolve(".git/refs"))) {
      return files.filter(Files::isRegularFile).map(Path::toString).toList();
    }
  }

  private static List<String> packedReferences(Path repository) throws IOException {
    return Files.readAllLines(repository.resolve(".git/packed-refs")).stream()
        .filter(line -> !line.startsWith("#"))
        .toList();
  }
}
