package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;
import static java.lang.foreign.ValueLayout.ADDRESS;
import static java.lang.foreign.ValueLayout.JAVA_INT;

import java.lang.foreign.Arena;
import java.lang.foreign.MemoryLayout;
import java.lang.foreign.MemorySegment;
import java.nio.file.Path;
import java.time.Duration;
import java.util.EnumSet;
import java.util.Set;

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

  private static volatile boolean initialized;

  private Libgit4j() {}

  static void init() {
    if (!initialized) {
      synchronized (Libgit4j.class) {
        if (!initialized) {
          Native.check(git2().git_libgit2_init());
          applyTimeout(git2().GIT_OPT_SET_SERVER_CONNECT_TIMEOUT(), DEFAULT_SERVER_CONNECT_TIMEOUT);
          applyTimeout(git2().GIT_OPT_SET_SERVER_TIMEOUT(), DEFAULT_SERVER_TIMEOUT);
          CertificateAuthorities.bundleToAdd().ifPresent(Libgit4j::addCertificateAuthorities);
          initialized = true;
        }
      }
    }
  }

  private static void addCertificateAuthorities(Path bundle) {
    try (Arena arena = Arena.ofConfined()) {
      Native.check(
          git2().git_libgit2_opts(
              git2().GIT_OPT_SET_SSL_CERT_LOCATIONS(),
              new MemoryLayout[] {ADDRESS, ADDRESS},
              arena.allocateFrom(bundle.toString()),
              MemorySegment.NULL));
    }
  }

  /** The loaded libgit2's version, for example {@code 2.0.0-rc.1}. */
  public static Version version() {
    init();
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
    init();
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

  private static void setTimeout(int option, Duration timeout) {
    if (timeout.isNegative() || timeout.compareTo(Duration.ofMillis(Integer.MAX_VALUE)) > 0) {
      throw new IllegalArgumentException("Timeout out of range: " + timeout);
    }
    init();
    applyTimeout(option, timeout);
  }

  private static void applyTimeout(int option, Duration timeout) {
    Native.check(
        git2().git_libgit2_opts(option, new MemoryLayout[] {JAVA_INT}, (int) timeout.toMillis()));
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
