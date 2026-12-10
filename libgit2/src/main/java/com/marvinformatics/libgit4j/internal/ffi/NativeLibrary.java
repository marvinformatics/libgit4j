package com.marvinformatics.libgit4j.internal.ffi;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.lang.System.Logger.Level;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/** Loads libgit2 from {@code LIBGIT4J_LIBRARY_PATH}, else the user cache, else a temporary directory. */
final class NativeLibrary {

  static final String LIBRARY_PATH_ENV = "LIBGIT4J_LIBRARY_PATH";

  private static final String RESOURCE_ROOT = "/com/marvinformatics/libgit4j/native/";
  private static final String JDK_UNKNOWN_HOME = "?";

  private static volatile Path loaded;
  private static boolean warnedThatTheCacheIsNotWritable;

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
          systemLoad(path);
          loaded = path;
        }
      }
    }
    return path;
  }

  static void systemLoad(Path library) {
    try {
      System.load(library.toAbsolutePath().toString());
    } catch (UnsatisfiedLinkError e) {
      UnsatisfiedLinkError explained =
          new UnsatisfiedLinkError(
              "Cannot load libgit2 from " + library.toAbsolutePath() + "; set " + LIBRARY_PATH_ENV
                  + " to a libgit2 built for this platform");
      explained.initCause(e);
      throw explained;
    }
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
    String configured = System.getenv(LIBRARY_PATH_ENV);
    return configured == null || configured.isBlank() ? null : Path.of(configured);
  }

  private static Path extract(String platform) {
    String fileName = System.mapLibraryName("git2");
    String resource = RESOURCE_ROOT + platform + "/" + fileName;
    byte[] library;
    try (InputStream in = NativeLibrary.class.getResourceAsStream(resource)) {
      if (in == null) {
        throw new UnsupportedOperationException(
            "libgit4j-libgit2 has no " + resource + "; set " + LIBRARY_PATH_ENV
                + " to a libgit2 built for " + platform);
      }
      library = in.readAllBytes();
    } catch (IOException e) {
      throw new UncheckedIOException("Cannot read " + resource, e);
    }
    return extractToCacheOrTemporaryDirectory(
        library, cacheDirectory(), platform + "-" + sha256(library), fileName, os().equals("windows"));
  }

  static Path extractToCacheOrTemporaryDirectory(
      byte[] library,
      Optional<Path> cacheDirectory,
      String versionDirectory,
      String fileName,
      boolean temporaryDirectoryIsPerUser) {
    UncheckedIOException cacheFailure = null;
    if (cacheDirectory.isPresent()) {
      try {
        return extract(library, cacheDirectory.get().resolve(versionDirectory), fileName);
      } catch (UncheckedIOException unwritableCache) {
        warnOnceThatTheCacheIsNotWritable(unwritableCache);
        cacheFailure = unwritableCache;
      }
    }
    return temporaryDirectoryIsPerUser
        ? extractToPerUserTemporaryDirectory(library, versionDirectory, fileName, cacheFailure)
        : extractToPrivateTemporaryDirectory(library, fileName, cacheFailure);
  }

  static synchronized boolean warnOnceThatTheCacheIsNotWritable(UncheckedIOException failure) {
    if (warnedThatTheCacheIsNotWritable) {
      return false;
    }
    warnedThatTheCacheIsNotWritable = true;
    System.getLogger("com.marvinformatics.libgit4j")
        .log(Level.WARNING, "Cannot use the libgit2 cache; extracting to a temporary directory", failure);
    return true;
  }

  private static Path extractToPerUserTemporaryDirectory(
      byte[] library, String versionDirectory, String fileName, UncheckedIOException cacheFailure) {
    try {
      return extract(library, temporaryDirectory().resolve("libgit4j").resolve(versionDirectory), fileName);
    } catch (UncheckedIOException failure) {
      if (cacheFailure != null) {
        failure.addSuppressed(cacheFailure);
      }
      throw failure;
    }
  }

  static Path temporaryDirectory() {
    return Path.of(System.getProperty("java.io.tmpdir")).toAbsolutePath();
  }

  private static Path extractToPrivateTemporaryDirectory(
      byte[] library, String fileName, UncheckedIOException cacheFailure) {
    try {
      Path directory = Files.createTempDirectory("libgit4j-");
      directory.toFile().deleteOnExit();
      Path target = Files.write(directory.resolve(fileName), library, StandardOpenOption.CREATE_NEW);
      target.toFile().deleteOnExit();
      return target;
    } catch (IOException e) {
      UncheckedIOException failure = new UncheckedIOException("Cannot extract libgit2 to a temporary directory", e);
      if (cacheFailure != null) {
        failure.addSuppressed(cacheFailure);
      }
      throw failure;
    }
  }

  static Path extract(byte[] library, Path directory, String fileName) {
    Path target = directory.resolve(fileName);
    try {
      if (holds(target, library)) {
        return target;
      }
      Files.createDirectories(directory);
      Path partial = Files.createTempFile(directory, fileName, ".partial");
      try {
        Files.write(partial, library);
        moveIntoPlace(partial, target, library);
      } finally {
        Files.deleteIfExists(partial);
      }
      return target;
    } catch (IOException e) {
      throw new UncheckedIOException("Cannot extract libgit2 to " + target, e);
    }
  }

  static void moveIntoPlace(Path partial, Path target, byte[] library) throws IOException {
    try {
      Files.move(partial, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    } catch (IOException e) {
      if (!holds(target, library)) {
        throw e;
      }
    }
  }

  private static boolean holds(Path target, byte[] library) throws IOException {
    return Files.isRegularFile(target) && Arrays.equals(Files.readAllBytes(target), library);
  }

  static Optional<Path> cacheDirectory() {
    return cacheDirectory(os(), System.getenv(), knownHome(System.getProperty("user.home")));
  }

  static Optional<Path> knownHome(String userHome) {
    return Optional.ofNullable(userHome)
        .filter(home -> !home.isBlank() && !home.equals(JDK_UNKNOWN_HOME))
        .flatMap(NativeLibrary::pathOf)
        .filter(Path::isAbsolute);
  }

  static Optional<Path> cacheDirectory(String os, Map<String, String> env, Optional<Path> home) {
    Optional<Path> homeCache = home.map(h -> h.resolve(cacheDirectoryUnderHome(os)));
    Optional<Path> root =
        switch (os) {
          case "windows" -> environmentPath(env, "LOCALAPPDATA").or(() -> homeCache);
          case "macos" -> homeCache;
          default -> environmentPath(env, "XDG_CACHE_HOME").or(() -> homeCache);
        };
    return root.map(r -> r.resolve("libgit4j"));
  }

  private static String cacheDirectoryUnderHome(String os) {
    return switch (os) {
      case "windows" -> "AppData/Local";
      case "macos" -> "Library/Caches";
      default -> ".cache";
    };
  }

  private static Optional<Path> environmentPath(Map<String, String> env, String name) {
    return Optional.ofNullable(env.get(name))
        .filter(value -> !value.isBlank())
        .flatMap(NativeLibrary::pathOf)
        .filter(Path::isAbsolute);
  }

  private static Optional<Path> pathOf(String path) {
    try {
      return Optional.of(Path.of(path));
    } catch (InvalidPathException e) {
      return Optional.empty();
    }
  }

  static String sha256(byte[] bytes) {
    try {
      return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }
}
