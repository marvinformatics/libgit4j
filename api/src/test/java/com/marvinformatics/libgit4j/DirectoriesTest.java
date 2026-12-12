package com.marvinformatics.libgit4j;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.DosFileAttributeView;
import java.nio.file.attribute.PosixFileAttributeView;
import java.nio.file.attribute.PosixFilePermissions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Checks that cleaning a directory removes read-only files, as git leaves its packs read-only. */
class DirectoriesTest {

  @TempDir Path directory;

  @Test
  void deletesFilesWithoutWritePermissionOrDosReadOnlyAndSubdirectoriesButKeepsTheDirectory()
      throws IOException {
    Path pack = Files.writeString(Files.createDirectories(directory.resolve("objects/pack")).resolve("pack-1.pack"), "pack");
    makeReadOnly(pack);

    Directories.deleteContents(directory);

    assertThat(directory).isEmptyDirectory();
  }

  private static void makeReadOnly(Path file) throws IOException {
    PosixFileAttributeView posix = Files.getFileAttributeView(file, PosixFileAttributeView.class);
    if (posix != null) {
      posix.setPermissions(PosixFilePermissions.fromString("r--r--r--"));
    } else {
      Files.getFileAttributeView(file, DosFileAttributeView.class).setReadOnly(true);
    }
  }
}
