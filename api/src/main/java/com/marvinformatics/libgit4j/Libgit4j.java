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
 * Process-wide libgit2 information and settings.
 *
 * <p>libgit2 starts the first time any class in this library uses it. You do not need to call
 * anything first. The library uses the libgit2 built for your OS and architecture. It only uses
 * another file if the environment variable {@code LIBGIT4J_LIBRARY_PATH} names one.
 *
 * <p>Network timeouts are {@link #DEFAULT_SERVER_CONNECT_TIMEOUT} for connecting and {@link
 * #DEFAULT_SERVER_TIMEOUT} for each read or write. Without them, libgit2 would wait forever. They
 * apply to libgit2's own socket transport on Linux and macOS. On Windows, the WinHTTP transport uses
 * the system's own timeouts.
 *
 * <p>On Linux, when {@code /etc/ssl/cert.pem} is missing and {@code SSL_CERT_FILE} is not set, the
 * distribution's certificate bundle, such as {@code /etc/pki/tls/certs/ca-bundle.crt}, is added to
 * the trusted certificate authorities, so HTTPS works on RHEL 8 and its rebuilds without
 * configuration.
 */
public final class Libgit4j {

  /** The connect timeout set at initialization: 30 seconds. */
  public static final Duration DEFAULT_SERVER_CONNECT_TIMEOUT = Duration.ofSeconds(30);

  /** The read and write timeout set at initialization: 60 seconds. */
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

  /**
   * Returns the version of the loaded libgit2.
   *
   * @return the libgit2 version, for example {@code 2.0.0-rc.1}
   */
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

  /**
   * Returns the optional features the loaded libgit2 was built with.
   *
   * @return the features, such as {@link Feature#SHA256}; a new mutable set
   */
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
   * Sets how long to wait for a connection to a server, for every operation in the process; there is
   * no per-operation timeout. {@link Duration#ZERO} waits forever. A timeout fails the operation with
   * {@link ErrorCode#TIMEOUT}. Calls {@code git_libgit2_opts(GIT_OPT_SET_SERVER_CONNECT_TIMEOUT)}.
   *
   * @param timeout the connect timeout, at millisecond precision
   * @throws IllegalArgumentException if {@code timeout} is negative or longer than {@code
   *     Integer.MAX_VALUE} milliseconds
   */
  public static void setServerConnectTimeout(Duration timeout) {
    setTimeout(git2().GIT_OPT_SET_SERVER_CONNECT_TIMEOUT(), timeout);
  }

  /**
   * Sets how long a single read from or write to a server may block, for every repository in the
   * process. {@link Duration#ZERO} waits forever. A timeout fails the operation with {@link
   * ErrorCode#TIMEOUT}. This also bounds a stalled transfer that a thread interrupt cannot stop,
   * because libgit2 makes no progress callbacks while it waits. Calls {@code
   * git_libgit2_opts(GIT_OPT_SET_SERVER_TIMEOUT)}.
   *
   * @param timeout the read and write timeout, at millisecond precision
   * @throws IllegalArgumentException if {@code timeout} is negative or longer than {@code
   *     Integer.MAX_VALUE} milliseconds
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

  /**
   * A libgit2 version. {@code prerelease} is empty for a final release.
   *
   * @param major the major version
   * @param minor the minor version
   * @param revision the patch version
   * @param prerelease the pre-release tag, such as {@code rc.1}, or empty
   */
  public record Version(int major, int minor, int revision, String prerelease) {
    @Override
    public String toString() {
      String base = major + "." + minor + "." + revision;
      return prerelease.isEmpty() ? base : base + "-" + prerelease;
    }
  }
}
