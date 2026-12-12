package com.marvinformatics.libgit4j;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.attribute.DosFileAttributeView;
import java.nio.file.attribute.PosixFileAttributeView;
import java.util.stream.Stream;

/** Guards and cleans the directories a network operation writes to. */
final class Directories {

  private Directories() {}

  static boolean isAbsentOrEmpty(Path path) {
    if (!Files.exists(path, LinkOption.NOFOLLOW_LINKS)) {
      return true;
    }
    if (!Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS)) {
      return false;
    }
    try (Stream<Path> entries = Files.list(path)) {
      return entries.findAny().isEmpty();
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  static void requireAbsentOrEmpty(Path path) {
    if (isAbsentOrEmpty(path)) {
      return;
    }
    throw new GitException(
        ErrorCode.EXISTS, ErrorClass.INVALID, "'" + path + "' exists and is not an empty directory", false);
  }

  static void removeWhatWasCreated(Path directory, boolean existedBefore) {
    deleteContents(directory);
    if (!existedBefore) {
      try {
        Files.deleteIfExists(directory);
      } catch (IOException e) {
        throw new UncheckedIOException("Cannot remove " + directory, e);
      }
    }
  }

  static void cleanUpAfter(Throwable failure, Runnable cleanup) {
    try {
      cleanup.run();
    } catch (RuntimeException cleanupFailure) {
      if (cleanupFailure != failure) {
        failure.addSuppressed(cleanupFailure);
      }
    }
  }

  static void deleteContents(Path directory) {
    if (!Files.isDirectory(directory, LinkOption.NOFOLLOW_LINKS)) {
      return;
    }
    try {
      Files.walkFileTree(
          directory,
          new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attributes)
                throws IOException {
              if (Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) {
                clearDosReadOnly(file);
              }
              Files.delete(file);
              return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult postVisitDirectory(Path dir, IOException failure)
                throws IOException {
              if (failure != null) {
                throw failure;
              }
              if (!dir.equals(directory)) {
                Files.delete(dir);
              }
              return FileVisitResult.CONTINUE;
            }
          });
    } catch (IOException e) {
      throw new UncheckedIOException("Cannot clean " + directory, e);
    }
  }

  private static void clearDosReadOnly(Path file) throws IOException {
    if (Files.getFileAttributeView(file, PosixFileAttributeView.class, LinkOption.NOFOLLOW_LINKS) != null) {
      return;
    }
    DosFileAttributeView dos = Files.getFileAttributeView(file, DosFileAttributeView.class, LinkOption.NOFOLLOW_LINKS);
    if (dos != null) {
      dos.setReadOnly(false);
    }
  }
}
