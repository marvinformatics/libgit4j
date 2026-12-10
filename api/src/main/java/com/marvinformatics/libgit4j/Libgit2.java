package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.check;
import static com.marvinformatics.libgit4j.Native.git2;
import static java.lang.foreign.ValueLayout.JAVA_INT;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.util.EnumSet;
import java.util.Set;

public final class Libgit2 {

  private static volatile boolean initialized;

  private Libgit2() {}

  public static void init() {
    if (!initialized) {
      synchronized (Libgit2.class) {
        if (!initialized) {
          check(git2().git_libgit2_init());
          initialized = true;
        }
      }
    }
  }

  public static Version version() {
    init();
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment major = arena.allocate(JAVA_INT);
      MemorySegment minor = arena.allocate(JAVA_INT);
      MemorySegment rev = arena.allocate(JAVA_INT);
      check(git2().git_libgit2_version(major, minor, rev));
      MemorySegment prerelease = git2().git_libgit2_prerelease();
      return new Version(
          major.get(JAVA_INT, 0),
          minor.get(JAVA_INT, 0),
          rev.get(JAVA_INT, 0),
          prerelease.equals(MemorySegment.NULL)
              ? ""
              : prerelease.reinterpret(Long.MAX_VALUE).getString(0));
    }
  }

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

  public record Version(int major, int minor, int revision, String prerelease) {
    @Override
    public String toString() {
      String base = major + "." + minor + "." + revision;
      return prerelease.isEmpty() ? base : base + "-" + prerelease;
    }
  }
}
