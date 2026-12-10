package com.marvinformatics.libgit4j.internal.ffi;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

final class NativeLibrary {

  static final String LIBRARY_PATH_ENV = "LIBGIT4J_LIBRARY_PATH";
  static final String LIBRARY_PATH_PROPERTY = "libgit4j.library.path";

  private static final String RESOURCE_ROOT = "/com/marvinformatics/libgit4j/native/";

  private static volatile Path loaded;

  private NativeLibrary() {}

  static Path load() {
    Path path = loaded;
    if (path == null) {
      synchronized (NativeLibrary.class) {
        path = loaded;
        if (path == null) {
          path = override();
          if (path == null) {
            path = extract(platform());
          }
          System.load(path.toAbsolutePath().toString());
          loaded = path;
        }
      }
    }
    return path;
  }

  static String platform() {
    return os() + "-" + arch(System.getProperty("os.arch"));
  }

  static String os() {
    return os(System.getProperty("os.name"));
  }

  static String os(String osName) {
    String name = osName.toLowerCase(Locale.ROOT);
    if (name.startsWith("linux")) {
      return "linux";
    }
    if (name.startsWith("mac") || name.startsWith("darwin")) {
      return "macos";
    }
    if (name.startsWith("windows")) {
      return "windows";
    }
    throw new UnsupportedOperationException("libgit4j has no native library for OS " + osName);
  }

  static String arch(String osArch) {
    return switch (osArch.toLowerCase(Locale.ROOT)) {
      case "amd64", "x86_64", "x64" -> "x86_64";
      case "aarch64", "arm64" -> "aarch64";
      default ->
          throw new UnsupportedOperationException(
              "libgit4j has no native library for architecture " + osArch);
    };
  }

  private static Path override() {
    String configured = System.getProperty(LIBRARY_PATH_PROPERTY, System.getenv(LIBRARY_PATH_ENV));
    return configured == null || configured.isBlank() ? null : Path.of(configured);
  }

  private static Path extract(String platform) {
    String fileName = System.mapLibraryName("git2");
    String resource = RESOURCE_ROOT + platform + "/" + fileName;
    try (InputStream in = NativeLibrary.class.getResourceAsStream(resource)) {
      if (in == null) {
        throw new UnsupportedOperationException(
            "libgit4j-libgit2 has no " + resource + "; set " + LIBRARY_PATH_ENV
                + " to a libgit2 built for " + platform);
      }
      Path dir = Files.createTempDirectory("libgit4j-");
      Path target = dir.resolve(fileName);
      Files.copy(in, target);
      target.toFile().deleteOnExit();
      dir.toFile().deleteOnExit();
      return target;
    } catch (IOException e) {
      throw new UncheckedIOException("Cannot extract " + resource, e);
    }
  }
}
