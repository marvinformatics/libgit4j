package com.marvinformatics.libgit4j;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.lang.foreign.MemorySegment;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Checks that a failure inside the squash callback comes out as it was thrown and leaves the rebase usable. */
class RebaseSquashTest {

  private static final Signature JANE =
      new Signature("Jane Doe", "jane@example.com", OffsetDateTime.parse("2026-01-02T03:04:05Z"));

  @TempDir Path directory;

  @Test
  void throwsTheCallbackFailureAndKeepsTheRebaseUsable() {
    IllegalStateException failure = new IllegalStateException("failed inside the callback");
    try (Repository repository = Repository.init(directory)) {
      Oid base = commit(repository, Map.of("a", "a\n"), List.of());
      Oid main = commit(repository, Map.of("a", "A\n"), List.of(base));
      Oid first = commit(repository, Map.of("a", "a\n", "b", "b\n"), List.of(base));
      Oid second = commit(repository, Map.of("a", "a\n", "b", "b2\n"), List.of(first));
      RebaseSquash failingOnce =
          new RebaseSquash(repository) {
            private boolean failed;

            @Override
            int createSquashed(MemorySegment out, MemorySegment committer, MemorySegment tree, MemorySegment parents) {
              if (!failed) {
                failed = true;
                throw failure;
              }
              return super.createSquashed(out, committer, tree, parents);
            }
          };

      try (AnnotatedCommit branch = repository.findAnnotatedCommit(second);
          AnnotatedCommit upstream = repository.findAnnotatedCommit(main);
          Rebase rebase = repository.rebase(branch, upstream, null, new RebaseOptions().inMemory(true), failingOnce)) {
        rebase.next();
        rebase.commit(null, JANE, null);
        rebase.next();

        assertThatThrownBy(() -> rebase.squash(JANE, "Squashed\n")).isSameAs(failure);
        Oid squashed = rebase.squash(JANE, "Squashed\n");

        try (Commit commit = repository.findCommit(squashed)) {
          assertThat(commit.parentIds()).containsExactly(main);
          assertThat(commit.message()).isEqualTo("Squashed\n");
        }
        assertThat(rebase.next()).isEmpty();
      }
    }
  }

  private static Oid commit(Repository repository, Map<String, String> files, List<Oid> parents) {
    try (TreeBuilder tree = repository.treeBuilder()) {
      files.forEach((name, content) ->
          tree.insert(name, repository.blob(content.getBytes(StandardCharsets.UTF_8)), FileMode.BLOB));
      return repository.commit(null, JANE, JANE, "commit\n", tree.write(), parents);
    }
  }
}
