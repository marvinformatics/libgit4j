package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;
import static java.lang.foreign.ValueLayout.ADDRESS;
import static java.lang.foreign.ValueLayout.JAVA_INT;

import com.marvinformatics.libgit4j.internal.ffi.Git2;
import java.lang.foreign.Arena;
import java.lang.foreign.MemoryLayout;
import java.lang.foreign.MemorySegment;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Process-wide libgit2 information and settings. libgit2 starts on first use with the build for this
 * OS and architecture, or the file {@code LIBGIT4J_LIBRARY_PATH} names. It gets the default
 * timeouts below (libgit2 would wait forever; WinHTTP on Windows uses the system's), and on Linux
 * without {@code /etc/ssl/cert.pem} or {@code SSL_CERT_FILE}, such as RHEL 8, the distribution's
 * certificate bundle.
 */
public final class Libgit4j {

  public static final Duration DEFAULT_SERVER_CONNECT_TIMEOUT = Duration.ofSeconds(30);

  /** For each read or write. */
  public static final Duration DEFAULT_SERVER_TIMEOUT = Duration.ofSeconds(60);

  static final String PATH_SEPARATOR = System.getProperty("path.separator");

  private Libgit4j() {}

  static void start(Git2 git2) {
    Native.check(git2.git_libgit2_init());
    applyTimeout(git2, git2.GIT_OPT_SET_SERVER_CONNECT_TIMEOUT(), DEFAULT_SERVER_CONNECT_TIMEOUT);
    applyTimeout(git2, git2.GIT_OPT_SET_SERVER_TIMEOUT(), DEFAULT_SERVER_TIMEOUT);
    CertificateAuthorities.bundleToAdd().ifPresent(bundle -> addCertificateAuthorities(git2, bundle));
  }

  private static void addCertificateAuthorities(Git2 git2, Path bundle) {
    try (Arena arena = Arena.ofConfined()) {
      Native.check(
          git2.git_libgit2_opts(
              git2.GIT_OPT_SET_SSL_CERT_LOCATIONS(),
              new MemoryLayout[] {ADDRESS, ADDRESS},
              arena.allocateFrom(bundle.toString()),
              MemorySegment.NULL));
    }
  }

  /** The loaded libgit2's version, for example {@code 2.0.0-rc.1}. */
  public static Version version() {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment major = arena.allocate(JAVA_INT);
      MemorySegment minor = arena.allocate(JAVA_INT);
      MemorySegment revision = arena.allocate(JAVA_INT);
      Native.check(git2().git_libgit2_version(major, minor, revision));
      String prerelease = Native.readCStringOrNull(git2().git_libgit2_prerelease());
      return new Version(
          major.get(JAVA_INT, 0),
          minor.get(JAVA_INT, 0),
          revision.get(JAVA_INT, 0),
          prerelease == null ? "" : prerelease);
    }
  }

  /** The optional features the loaded libgit2 was built with, in a new mutable set. */
  public static Set<Feature> features() {
    int mask = git2().git_libgit2_features();
    Set<Feature> features = EnumSet.noneOf(Feature.class);
    for (Feature feature : Feature.values()) {
      if ((mask & feature.mask()) != 0) {
        features.add(feature);
      }
    }
    return features;
  }

  /**
   * {@code GIT_OPT_SET_SERVER_CONNECT_TIMEOUT}, for every operation in the process, in milliseconds;
   * {@link Duration#ZERO} waits forever. A timeout fails with {@link ErrorCode#TIMEOUT}.
   *
   * @throws IllegalArgumentException if negative or over {@code Integer.MAX_VALUE} milliseconds
   */
  public static void setServerConnectTimeout(Duration timeout) {
    setTimeout(git2().GIT_OPT_SET_SERVER_CONNECT_TIMEOUT(), timeout);
  }

  /**
   * {@code GIT_OPT_SET_SERVER_TIMEOUT}: how long one read or write may block, process-wide, like
   * {@link #setServerConnectTimeout}. It also ends a stalled transfer, which a thread interrupt cannot
   * stop because libgit2 makes no progress callbacks while it waits.
   *
   * @throws IllegalArgumentException if negative or over {@code Integer.MAX_VALUE} milliseconds
   */
  public static void setServerTimeout(Duration timeout) {
    setTimeout(git2().GIT_OPT_SET_SERVER_TIMEOUT(), timeout);
  }

  /**
   * {@code GIT_OPT_SET_SEARCH_PATH}: the directories, process-wide, where repositories and configs
   * opened afterwards look for {@code level}'s config file, like git2-rs {@code
   * opts::set_search_path}. An empty list searches nowhere, so that level is ignored.
   *
   * @throws IllegalArgumentException if a directory contains the path separator ({@code :}, or
   *     {@code ;} on Windows) or {@code $PATH}, which libgit2 would read as a separator or as the
   *     current search path
   */
  public static void setConfigSearchPath(ConfigLevel level, List<Path> directories) {
    directories.forEach(directory -> requireSearchPathEntry("config search", directory));
    String joined = directories.stream().map(Path::toString).collect(Collectors.joining(PATH_SEPARATOR));
    try (Arena arena = Arena.ofConfined()) {
      setSearchPath(level, arena.allocateFrom(joined));
    }
  }

  /** Restores libgit2's default search path for {@code level}, found from the environment. */
  public static void resetConfigSearchPath(ConfigLevel level) {
    setSearchPath(level, MemorySegment.NULL);
  }

  /**
   * Like git's {@code GIT_CONFIG_NOSYSTEM}: repositories and configs opened afterwards read no system
   * config, such as the {@code core.autocrlf=true} Git for Windows installs.
   */
  public static void ignoreSystemConfig() {
    setConfigSearchPath(ConfigLevel.SYSTEM, List.of());
  }

  /**
   * Runs {@code filter} on the files whose gitattributes say {@code filter=<name>}, in every
   * repository of the process, until the returned registration is closed ({@code
   * git_filter_register} at {@code GIT_FILTER_DRIVER_PRIORITY}, pygit2 {@code filter_register},
   * LibGit2Sharp {@code GlobalSettings.RegisterFilter}). Like git's {@code filter.<name>.required},
   * a filter that throws fails the checkout or add.
   *
   * @throws IllegalArgumentException if {@code name} is empty or holds whitespace or {@code =}
   * @throws GitException {@link ErrorCode#EXISTS} if a filter of that name is registered
   */
  public static FilterRegistration registerFilter(String name, Filter filter) {
    return FilterRegistration.register(name, filter);
  }

  /**
   * Starts {@code extension} for the rest of the process, for an extension that {@code ServiceLoader}
   * cannot find, such as one loaded by another class loader. Extensions on the class path or module
   * path start without it. An extension of a class already started is ignored.
   *
   * @throws IllegalStateException naming the extension's class, with its exception as the cause, if
   *     its {@link Extension#start()} throws
   */
  public static void registerExtension(Extension extension) {
    Objects.requireNonNull(extension, "extension");
    git2();
    Extensions.start(extension);
  }

  /** {@code GIT_OPT_GET_SEARCH_PATH}: where {@code level}'s config file is searched for now. */
  public static List<Path> configSearchPath(ConfigLevel level) {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment buffer = git2().git_buf$allocate(arena);
      Native.check(
          git2().git_libgit2_opts(
              git2().GIT_OPT_GET_SEARCH_PATH(),
              new MemoryLayout[] {JAVA_INT, ADDRESS},
              level.libgit2Value(),
              buffer));
      return splitSearchPath(readAndDispose(buffer));
    }
  }

  /**
   * {@code GIT_OPT_SET_HOMEDIR}: the home directory, process-wide, whose {@code .ssh/known_hosts}
   * SSH host keys are checked against, whose {@code .ssh/id_ed25519} and {@code .ssh/id_ecdsa} are
   * the default SSH keys, and that a leading {@code ~/} in config expands to, as in {@code
   * include.path}, {@code includeIf "gitdir:~/..."} and {@code core.excludesFile} (pygit2 {@code
   * settings.homedir}). By default it is {@code HOME}; on Windows,
   * the first of the directories {@link #homeSearchPath()} lists.
   *
   * @throws IllegalArgumentException if {@code directory} contains the path separator or {@code
   *     $PATH}, like {@link #setConfigSearchPath}
   */
  public static void setHomeDirectory(Path directory) {
    requireSearchPathEntry("home", directory);
    try (Arena arena = Arena.ofConfined()) {
      setHomeDirectory(arena.allocateFrom(directory.toString()));
    }
  }

  /** Restores libgit2's default home directory, found from the environment. */
  public static void resetHomeDirectory() {
    setHomeDirectory(MemorySegment.NULL);
  }

  private static void setHomeDirectory(MemorySegment directory) {
    Native.check(git2().git_libgit2_opts(git2().GIT_OPT_SET_HOMEDIR(), new MemoryLayout[] {ADDRESS}, directory));
  }

  private static void requireSearchPathEntry(String kind, Path directory) {
    String text = directory.toString();
    if (text.contains(PATH_SEPARATOR) || text.contains("$PATH")) {
      throw new IllegalArgumentException(
          "A " + kind + " directory cannot contain '" + PATH_SEPARATOR + "' or '$PATH': " + text);
    }
  }

  /**
   * {@code GIT_OPT_GET_HOMEDIR}: the directories libgit2 looks in, in order, for files in the home
   * directory. After {@link #setHomeDirectory} it is that one directory; by default on Windows it is
   * those of {@code HOME}, {@code HOMEDRIVE}{@code HOMEPATH} and {@code USERPROFILE} that exist, in
   * that order.
   */
  public static List<Path> homeSearchPath() {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment buffer = git2().git_buf$allocate(arena);
      Native.check(git2().git_libgit2_opts(git2().GIT_OPT_GET_HOMEDIR(), new MemoryLayout[] {ADDRESS}, buffer));
      return splitSearchPath(readAndDispose(buffer));
    }
  }

  private static List<Path> splitSearchPath(String joined) {
    return joined == null || joined.isEmpty()
        ? List.of()
        : Arrays.stream(joined.split(Pattern.quote(PATH_SEPARATOR))).map(Path::of).toList();
  }

  private static String readAndDispose(MemorySegment buffer) {
    try {
      return Native.readCStringOrNull(git2().git_buf$ptr(buffer));
    } finally {
      git2().git_buf_dispose(buffer);
    }
  }

  private static void setSearchPath(ConfigLevel level, MemorySegment joinedDirectories) {
    Native.check(
        git2().git_libgit2_opts(
            git2().GIT_OPT_SET_SEARCH_PATH(),
            new MemoryLayout[] {JAVA_INT, ADDRESS},
            level.libgit2Value(),
            joinedDirectories));
  }

  private static void setTimeout(int option, Duration timeout) {
    if (timeout.isNegative() || timeout.compareTo(Duration.ofMillis(Integer.MAX_VALUE)) > 0) {
      throw new IllegalArgumentException("Timeout out of range: " + timeout);
    }
    applyTimeout(git2(), option, timeout);
  }

  private static void applyTimeout(Git2 git2, int option, Duration timeout) {
    Native.check(git2.git_libgit2_opts(option, new MemoryLayout[] {JAVA_INT}, (int) timeout.toMillis()));
  }

  /** A libgit2 version; {@code prerelease}, such as {@code rc.1}, is empty for a final release. */
  public record Version(int major, int minor, int revision, String prerelease) {
    @Override
    public String toString() {
      String base = major + "." + minor + "." + revision;
      return prerelease.isEmpty() ? base : base + "-" + prerelease;
    }
  }
}
