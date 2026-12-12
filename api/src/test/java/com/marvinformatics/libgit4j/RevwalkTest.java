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
    Path root;
    try (Repository repository = Repository.init(directory);
        TreeBuilder builder = repository.treeBuilder()) {
      Oid tree = builder.write();
      Oid rootCommit = repository.commit(null, JANE, JANE, "root\n", tree, List.of());
      Oid middle = repository.commit(null, JANE, JANE, "middle\n", tree, List.of(rootCommit));
      tip = repository.commit(null, JANE, JANE, "tip\n", tree, List.of(middle));
      String rootId = rootCommit.toString();
      root = directory.resolve(".git/objects").resolve(rootId.substring(0, 2)).resolve(rootId.substring(2));
    }
    if (!root.getFileSystem().supportedFileAttributeViews().contains("posix")) {
      Files.setAttribute(root, "dos:readonly", false);
    }
    Files.delete(root);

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
