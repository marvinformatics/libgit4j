package com.marvinformatics.libgit4j.it;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.marvinformatics.libgit4j.ErrorClass;
import com.marvinformatics.libgit4j.ErrorCode;
import com.marvinformatics.libgit4j.GitException;
import com.marvinformatics.libgit4j.Repository;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Checks that opening where there is no repository, of either format, is {@link ErrorCode#NOT_FOUND}. */
class MissingRepositoryTest {

  @TempDir Path directory;

  @Test
  void openingAMissingPathIsNotFound() {
    assertThatThrownBy(() -> Repository.open(directory.resolve("missing")))
        .isInstanceOfSatisfying(
            GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.NOT_FOUND));
  }

  @Test
  void reportsLibgit2sErrorWhenOpeningADirectoryWithoutRepository() throws IOException {
    Path notARepository = Files.createDirectory(directory.resolve("missing"));

    assertThatThrownBy(() -> Repository.open(notARepository))
        .isInstanceOfSatisfying(
            GitException.class,
            e -> {
              assertThat(e.code()).isEqualTo(ErrorCode.NOT_FOUND);
              assertThat(e.errorClass()).isEqualTo(ErrorClass.REPOSITORY);
            })
        .hasMessageStartingWith("could not find repository at '")
        .hasMessageEndingWith("missing' [NOT_FOUND/REPOSITORY]");
  }
}
