package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.internal.ffi.git2_h.C_INT;
import static com.marvinformatics.libgit4j.internal.ffi.git2_h.GIT_OPT_SET_SERVER_CONNECT_TIMEOUT;
import static com.marvinformatics.libgit4j.internal.ffi.git2_h.GIT_OPT_SET_SERVER_TIMEOUT;
import static com.marvinformatics.libgit4j.internal.ffi.git2_h.git_libgit2_features;
import static com.marvinformatics.libgit4j.internal.ffi.git2_h.git_libgit2_init;
import static com.marvinformatics.libgit4j.internal.ffi.git2_h.git_libgit2_prerelease;
import static com.marvinformatics.libgit4j.internal.ffi.git2_h.git_libgit2_version;

import com.marvinformatics.libgit4j.internal.NativeLibrary;
import com.marvinformatics.libgit4j.internal.ffi.git2_h.git_libgit2_opts;
import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.time.Duration;
import java.util.EnumSet;
import java.util.Set;

/**
 * Process-wide libgit2 information and settings.
 *
 * <p>libgit2 is loaded and initialized on first use by any class in this library; nothing needs to be
 * called first. The bundled library for the current OS and architecture is used unless {@code
 * LIBGIT4J_LIBRARY_PATH} (or the {@code libgit4j.library.path} system property) names another file.
 *
 * <p>Network timeouts default to {@link #DEFAULT_SERVER_CONNECT_TIMEOUT} for connecting and {@link
 * #DEFAULT_SERVER_TIMEOUT} for each read or write, where libgit2 itself would wait forever. They apply
 * to libgit2's own socket transport (Linux, macOS); on Windows the WinHTTP transport uses the system's
 * timeouts.
 */
public final class Libgit2 {

  /** The connect timeout set at initialization: 30 seconds. */
  public static final Duration DEFAULT_SERVER_CONNECT_TIMEOUT = Duration.ofSeconds(30);

  /** The read and write timeout set at initialization: 60 seconds. */
  public static final Duration DEFAULT_SERVER_TIMEOUT = Duration.ofSeconds(60);

  private static volatile boolean initialized;

  private Libgit2() {}

  static void init() {
    if (!initialized) {
      synchronized (Libgit2.class) {
        if (!initialized) {
          NativeLibrary.load();
          if (git_libgit2_init() < 0) {
            throw Native.lastError(-1);
          }
          initialized = true;
          setServerConnectTimeout(DEFAULT_SERVER_CONNECT_TIMEOUT);
          setServerTimeout(DEFAULT_SERVER_TIMEOUT);
        }
      }
    }
  }

  /** Returns the version of the loaded libgit2, for example {@code 2.0.0-rc.1}. */
  public static Version version() {
    init();
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment major = arena.allocate(C_INT);
      MemorySegment minor = arena.allocate(C_INT);
      MemorySegment revision = arena.allocate(C_INT);
      Native.check(git_libgit2_version(major, minor, revision));
      String prerelease = Native.string(git_libgit2_prerelease());
      return new Version(
          major.get(C_INT, 0),
          minor.get(C_INT, 0),
          revision.get(C_INT, 0),
          prerelease == null ? "" : prerelease);
    }
  }

  /** Returns the optional features the loaded libgit2 was built with, such as {@link Feature#SHA256}. */
  public static Set<Feature> features() {
    init();
    int mask = git_libgit2_features();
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
   * @throws IllegalArgumentException if {@code timeout} is negative or longer than {@code
   *     Integer.MAX_VALUE} milliseconds
   */
  public static void setServerConnectTimeout(Duration timeout) {
    setTimeout(GIT_OPT_SET_SERVER_CONNECT_TIMEOUT(), timeout);
  }

  /**
   * Sets how long a single read from or write to a server may block, for every repository in the
   * process. {@link Duration#ZERO} waits forever. A timeout fails the operation with {@link
   * ErrorCode#TIMEOUT}. This also bounds a stalled transfer that a thread interrupt cannot stop,
   * because libgit2 makes no progress callbacks while it waits. Calls {@code
   * git_libgit2_opts(GIT_OPT_SET_SERVER_TIMEOUT)}.
   *
   * @throws IllegalArgumentException if {@code timeout} is negative or longer than {@code
   *     Integer.MAX_VALUE} milliseconds
   */
  public static void setServerTimeout(Duration timeout) {
    setTimeout(GIT_OPT_SET_SERVER_TIMEOUT(), timeout);
  }

  private static void setTimeout(int option, Duration timeout) {
    if (timeout.isNegative() || timeout.toMillis() > Integer.MAX_VALUE) {
      throw new IllegalArgumentException("Timeout out of range: " + timeout);
    }
    init();
    Native.check(git_libgit2_opts.makeInvoker(C_INT).apply(option, (int) timeout.toMillis()));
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
    /** Returns the version as {@code major.minor.revision[-prerelease]}. */
    @Override
    public String toString() {
      String base = major + "." + minor + "." + revision;
      return prerelease.isEmpty() ? base : base + "-" + prerelease;
    }
  }
}
