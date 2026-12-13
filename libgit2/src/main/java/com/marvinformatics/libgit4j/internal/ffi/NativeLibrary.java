package com.marvinformatics.libgit4j.internal.ffi;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.UserPrincipal;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

/** Loads libgit2 from {@code LIBGIT4J_LIBRARY_PATH}, else the user cache, else a temporary directory. */
final class NativeLibrary {

  static final String LIBRARY_PATH_ENV = "LIBGIT4J_LIBRARY_PATH";

  private static final String RESOURCE_ROOT = "/com/marvinformatics/libgit4j/native/";
  private static final String JDK_UNKNOWN_HOME = "?";
  private static final Path PROCESS_MAPPINGS = Path.of("/proc/self/maps");

  private static final Logger LOG = System.getLogger("com.marvinformatics.libgit4j");

  private static final OnceWarning CACHE_NOT_WRITABLE =
      new OnceWarning(LOG, "Cannot use the libgit2 cache; extracting to a temporary directory");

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
    String os = os();
    boolean musl = os.equals("linux") && isMusl(PROCESS_MAPPINGS);
    return platform(os, musl, System.getProperty("os.arch"));
  }

  static String platform(String os, boolean musl, String osArch) {
    return os + (musl ? "-musl-" : "-") + arch(osArch);
  }

  static boolean isMusl(Path processMappings) {
    try (Stream<String> mappings = Files.lines(processMappings)) {
      return mappings.anyMatch(line -> line.contains("/ld-musl-") || line.contains("/libc.musl-"));
    } catch (IOException | UncheckedIOException unreadable) {
      return false;
    }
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
      boolean reuseKeyedTemporaryDirectory) {
    UncheckedIOException cacheFailure = null;
    if (cacheDirectory.isPresent()) {
      try {
        return extract(library, cacheDirectory.get().resolve(versionDirectory), fileName);
      } catch (UncheckedIOException unwritableCache) {
        CACHE_NOT_WRITABLE.warn(unwritableCache);
        cacheFailure = unwritableCache;
      }
    }
    if (reuseKeyedTemporaryDirectory) {
      Optional<Path> reused = extractToKeyedTemporaryDirectoryWeOwn(library, versionDirectory, fileName);
      if (reused.isPresent()) {
        return reused.get();
      }
    }
    return extractToPrivateTemporaryDirectory(library, fileName, cacheFailure);
  }

  private static Optional<Path> extractToKeyedTemporaryDirectoryWeOwn(
      byte[] library, String versionDirectory, String fileName) {
    Path directory = temporaryDirectory().resolve("libgit4j").resolve(versionDirectory);
    try {
      Files.createDirectories(directory);
      return ownedBy(processOwner(), List.of(directory.getParent(), directory), directory.resolve(fileName))
          ? Optional.of(extract(library, directory, fileName))
          : Optional.empty();
    } catch (IOException | UncheckedIOException keyedDirectoryUnusable) {
      return Optional.empty();
    }
  }

  static boolean ownedBy(UserPrincipal user, List<Path> directories, Path library) throws IOException {
    for (Path directory : directories) {
      if (!Files.isDirectory(directory, LinkOption.NOFOLLOW_LINKS)
          || !Files.getOwner(directory, LinkOption.NOFOLLOW_LINKS).equals(user)) {
        return false;
      }
    }
    return !Files.exists(library, LinkOption.NOFOLLOW_LINKS)
        || Files.getOwner(library, LinkOption.NOFOLLOW_LINKS).equals(user);
  }

  private static UserPrincipal processOwner() throws IOException {
    Path probe = Files.createTempFile("libgit4j-owner", null);
    try {
      return Files.getOwner(probe);
    } finally {
      Files.delete(probe);
    }
  }

  static Path temporaryDirectory() {
    return Path.of(System.getProperty("java.io.tmpdir")).toAbsolutePath();
  }

  private static Path extractToPrivateTemporaryDirectory(
      byte[] library, String fileName, UncheckedIOException cacheFailure) {
    try {
      Path directory = Files.createTempDirectory("libgit4j-");
      Path target = directory.resolve(fileName);
      deleteOnShutdown(target, directory);
      return Files.write(target, library, StandardOpenOption.CREATE_NEW);
    } catch (IOException e) {
      UncheckedIOException failure = new UncheckedIOException("Cannot extract libgit2 to a temporary directory", e);
      if (cacheFailure != null) {
        failure.addSuppressed(cacheFailure);
      }
      throw failure;
    }
  }

  private static void deleteOnShutdown(Path target, Path directory) {
    try {
      Runtime.getRuntime().addShutdownHook(Thread.ofPlatform().unstarted(() -> deleteQuietly(target, directory)));
    } catch (IllegalStateException e) {
      LOG.log(Level.DEBUG, () -> "The JVM is shutting down; leaving " + directory + " behind: " + e.getMessage());
    }
  }

  static void deleteQuietly(Path target, Path directory) {
    for (Path path : List.of(target, directory)) {
      try {
        Files.deleteIfExists(path);
      } catch (IOException e) {
        LOG.log(Level.DEBUG, () -> "Cannot delete " + path + " on exit: " + e.getMessage());
      }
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

  /** Logs its warning the first time only, so a retried load does not repeat it. */
  static final class OnceWarning {

    private final Logger logger;
    private final String message;
    private boolean warned;

    OnceWarning(Logger logger, String message) {
      this.logger = logger;
      this.message = message;
    }

    synchronized void warn(Throwable cause) {
      if (!warned) {
        warned = true;
        logger.log(Level.WARNING, message, cause);
      }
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
