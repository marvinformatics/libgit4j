package com.marvinformatics.libgit4j.it;

import static com.marvinformatics.libgit4j.it.GitCli.git;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.marvinformatics.libgit4j.ErrorCode;
import com.marvinformatics.libgit4j.FileMode;
import com.marvinformatics.libgit4j.GitException;
import com.marvinformatics.libgit4j.GitObject;
import com.marvinformatics.libgit4j.InitOptions;
import com.marvinformatics.libgit4j.ObjectFormat;
import com.marvinformatics.libgit4j.ObjectType;
import com.marvinformatics.libgit4j.Oid;
import com.marvinformatics.libgit4j.Reference;
import com.marvinformatics.libgit4j.Repository;
import com.marvinformatics.libgit4j.Signature;
import com.marvinformatics.libgit4j.Tag;
import com.marvinformatics.libgit4j.TreeBuilder;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.Parameter;

/**
 * Lists, reads, creates and deletes annotated and lightweight tags through the public API on SHA-1
 * and SHA-256 repositories, checking each result against the git CLI.
 */
@BothFormats
class TagsIT {

  private static final Signature TAGGER =
      new Signature("Tagger", "tagger@example.invalid", OffsetDateTime.parse("2026-01-02T03:04:05-03:00"));

  @TempDir Path directory;

  @Parameter ObjectFormat format;

  private Oid a;
  private Oid b;
  private Oid annotated;
  private Oid tagOfTag;

  @BeforeEach
  void createAnnotatedLightweightAndNestedTags() {
    try (Repository repository = init()) {
      a = commit(repository, "a", List.of());
      b = commit(repository, "b", List.of(a));
      annotated = repository.tag("v1.0", a, TAGGER, "First release\n", false);
      repository.tagLightweight("v1.1", b, false);
      tagOfTag = repository.tag("signed-v1.0", annotated, TAGGER, "Tags the tag\n", false);
    }
  }

  @Test
  void listsTagNamesLikeGitTagList() {
    try (Repository repository = Repository.open(directory)) {
      assertThat(repository.tagNames(null))
          .containsExactlyInAnyOrder("signed-v1.0", "v1.0", "v1.1")
          .containsExactlyInAnyOrderElementsOf(git(directory, "tag", "--list").lines().toList());
      assertThat(repository.tagNames("v1.*"))
          .containsExactlyInAnyOrderElementsOf(git(directory, "tag", "--list", "v1.*").lines().toList())
          .containsExactlyInAnyOrder("v1.0", "v1.1");
    }
  }

  @Test
  void readsAnAnnotatedTagLikeCatFile() {
    try (Repository repository = Repository.open(directory);
        Reference reference = repository.findReference("refs/tags/v1.0");
        Tag tag = repository.findTag(reference.target().orElseThrow());
        GitObject target = tag.target()) {
      assertThat(tag.id()).isEqualTo(annotated);
      assertThat(tag.name()).isEqualTo("v1.0");
      assertThat(tag.message()).contains("First release\n");
      assertThat(tag.tagger()).contains(TAGGER);
      assertThat(tag.targetId()).isEqualTo(a);
      assertThat(tag.targetType()).isEqualTo(ObjectType.COMMIT);
      assertThat(target.id()).isEqualTo(a);
      String fields = "--format=%(objectname) %(object) %(taggername) %(contents)";
      assertThat(git(directory, "for-each-ref", fields, "refs/tags/v1.0"))
          .isEqualTo(annotated + " " + a + " Tagger First release");
    }
  }

  @Test
  void peelsATagOfATagToTheCommit() {
    try (Repository repository = Repository.open(directory);
        Tag outer = repository.findTag(tagOfTag);
        GitObject peeled = outer.peel()) {
      assertThat(outer.targetType()).isEqualTo(ObjectType.TAG);
      assertThat(outer.targetId()).isEqualTo(annotated);
      assertThat(peeled.id()).isEqualTo(a).hasToString(git(directory, "rev-parse", "signed-v1.0^{}"));
    }
  }

  @Test
  void writesATagObjectWithoutAReference() {
    try (Repository repository = Repository.open(directory)) {
      Oid id = repository.tagAnnotationCreate("v2.0", b, TAGGER, "Unreferenced\n");

      assertThat(git(directory, "cat-file", "-t", id.toString())).isEqualTo("tag");
      assertThat(repository.tagNames(null)).doesNotContain("v2.0");
      try (Tag tag = repository.findTag(id)) {
        assertThat(tag.name()).isEqualTo("v2.0");
        assertThat(tag.targetId()).isEqualTo(b);
      }
    }
  }

  @Test
  void readsATagWithoutTaggerOrMessageAsEmpty(@TempDir Path scratch) throws IOException {
    Path object = Files.writeString(scratch.resolve("tag"), "object " + a + "\ntype commit\ntag bare\n");
    Oid id = Oid.fromString(git(directory, "hash-object", "-t", "tag", "--literally", "-w", object.toString()));

    try (Repository repository = Repository.open(directory);
        Tag tag = repository.findTag(id)) {
      assertThat(tag.name()).isEqualTo("bare");
      assertThat(tag.tagger()).isEmpty();
      assertThat(tag.message()).isEmpty();
    }
  }

  @Test
  void deletesATagLikeGitTagDelete() {
    try (Repository repository = Repository.open(directory)) {
      repository.tagDelete("v1.1");

      assertThat(git(directory, "tag", "--list").lines()).containsExactlyInAnyOrder("signed-v1.0", "v1.0");
      assertThatThrownBy(() -> repository.tagDelete("v1.1"))
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.NOT_FOUND));
    }
  }

  @Test
  void findTagFailsForACommitId() {
    try (Repository repository = Repository.open(directory)) {
      assertThatThrownBy(() -> repository.findTag(a))
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.NOT_FOUND));
    }
  }

  @Test
  void validatesTagNames() {
    assertThat(Tag.nameIsValid("v1.0")).isTrue();
    assertThat(Tag.nameIsValid("a..b")).isFalse();
    assertThat(Tag.nameIsValid("-v1")).isFalse();
  }

  private Repository init() {
    return Repository.init(directory, new InitOptions().bare(true).objectFormat(format).initialBranch("main"));
  }

  private static Oid commit(Repository repository, String name, List<Oid> parents) {
    try (TreeBuilder tree = repository.treeBuilder()) {
      tree.insert(name, repository.blob(name.getBytes(StandardCharsets.UTF_8)), FileMode.BLOB);
      return repository.commit("refs/heads/main", TAGGER, TAGGER, name, tree.write(), parents);
    }
  }
}
