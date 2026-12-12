package com.marvinformatics.libgit4j;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Checks that a {@link Revwalk} without paths resets itself when a step of the walk fails. */
class RevwalkTest {

  private static final Signature JANE =
      new Signature("Jane Doe", "jane@example.com", OffsetDateTime.parse("2026-01-02T03:04:05Z"));

  @TempDir Path directory;

  @Test
  void resetsTheWalkWhenAParentIsMissing() throws IOException {
    Oid tip;
    String missing;
    try (Repository repository = Repository.init(directory);
        TreeBuilder builder = repository.treeBuilder()) {
      Oid tree = builder.write();
      Oid root = repository.commit(null, JANE, JANE, "root\n", tree, List.of());
      Oid middle = repository.commit(null, JANE, JANE, "middle\n", tree, List.of(root));
      tip = repository.commit(null, JANE, JANE, "tip\n", tree, List.of(middle));
      missing = root.toString();
    }
    Files.delete(directory.resolve(".git/objects").resolve(missing.substring(0, 2)).resolve(missing.substring(2)));

    try (Repository repository = Repository.open(directory);
        Revwalk walk = repository.revwalk()) {
      walk.push(tip);
      assertThat(walk.next()).contains(tip);
      assertThatThrownBy(walk::next)
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.NOT_FOUND));

      walk.push(tip);

      assertThat(walk.next()).contains(tip);
    }
  }
}
