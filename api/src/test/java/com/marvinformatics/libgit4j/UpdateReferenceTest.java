package com.marvinformatics.libgit4j;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Checks that {@link Repository#updateReference}, which commit and pull use to move the branch,
 * refuses a branch that moved since it was read, as git's {@code update-ref <new> <old>} does.
 */
class UpdateReferenceTest {

  private static final Signature JANE =
      new Signature("Jane Doe", "jane@example.com", OffsetDateTime.parse("2026-01-02T03:04:05Z"));

  @TempDir Path directory;

  @Test
  void movesTheBranchOnlyFromWhereItWasRead() {
    try (Repository repository = Repository.init(directory);
        TreeBuilder builder = repository.treeBuilder()) {
      Oid tree = builder.write();
      Oid first = repository.commit(null, JANE, JANE, "first\n", tree, List.of());
      Oid second = repository.commit(null, JANE, JANE, "second\n", tree, List.of(first));
      Oid third = repository.commit(null, JANE, JANE, "third\n", tree, List.of(second));

      repository.updateReference("refs/heads/main", first, Optional.empty(), "create");
      assertThatThrownBy(() -> repository.updateReference("refs/heads/main", second, Optional.empty(), "again"))
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.EXISTS));
      repository.updateReference("refs/heads/main", second, Optional.of(first), "move");

      assertThatThrownBy(() -> repository.updateReference("refs/heads/main", third, Optional.of(first), "stale"))
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.MODIFIED));
      assertThat(repository.referenceNameToId("refs/heads/main")).isEqualTo(second);
    }
  }
}
