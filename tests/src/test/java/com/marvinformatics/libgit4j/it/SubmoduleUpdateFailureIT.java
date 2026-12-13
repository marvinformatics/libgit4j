package com.marvinformatics.libgit4j.it;

import static com.marvinformatics.libgit4j.it.GitCli.git;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.marvinformatics.libgit4j.FetchOptions;
import com.marvinformatics.libgit4j.GitException;
import com.marvinformatics.libgit4j.Repository;
import com.marvinformatics.libgit4j.Submodule;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** A submodule update whose first clone fails only cleans up inside the superproject. */
class SubmoduleUpdateFailureIT {

  @TempDir Path scratch;

  @ParameterizedTest
  @CsvSource({"0, ''", "0, /a/b", "1, ''", "1, /a/b"})
  void onlyCleansUpInsideTheSuperprojectWhenTheFirstCloneFails(int depth, String nested) throws IOException {
    String top = "target/libgit4j-outside-" + UUID.randomUUID();
    String path = top + nested;
    Path lib = scratch.resolve("lib");
    git(scratch, "init", "-q", "-b", "main", lib.toString());
    git(lib, "commit", "-q", "--allow-empty", "-m", "lib");
    Path superproject = scratch.resolve("superproject");
    git(scratch, "init", "-q", "-b", "main", superproject.toString());
    git(superproject, "-c", "protocol.file.allow=always", "submodule", "add", "-q", lib.toString(), path);
    git(superproject, "commit", "-q", "-m", "add lib");
    Path clone = scratch.resolve("clone");
    git(scratch, "clone", "-q", superproject.toString(), clone.toString());
    Files.move(lib, scratch.resolve("moved-away"));
    Path outside = Files.createDirectories(Path.of("").toAbsolutePath().resolve(path));
    Path precious = Files.writeString(outside.resolve("precious.txt"), "keep me\n");

    try (Repository repository = Repository.open(clone)) {
      Submodule submodule = repository.submodules().getFirst();
      assertThatThrownBy(() -> submodule.update(new FetchOptions().allowFileProtocol(true).depth(depth)))
          .isInstanceOf(GitException.class);

      assertThat(precious).hasContent("keep me");
      assertThat(clone.resolve(path)).isEmptyDirectory();
    } finally {
      deleteRecursively(Path.of(top).toAbsolutePath());
    }
  }

  private static void deleteRecursively(Path directory) throws IOException {
    if (Files.notExists(directory)) {
      return;
    }
    try (Stream<Path> files = Files.walk(directory)) {
      for (Path file : files.sorted(Comparator.reverseOrder()).toList()) {
        Files.deleteIfExists(file);
      }
    }
  }
}
