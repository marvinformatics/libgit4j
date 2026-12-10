package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.internal.ffi.git2_h.C_INT;
import static com.marvinformatics.libgit4j.internal.ffi.git2_h.git_libgit2_features;
import static com.marvinformatics.libgit4j.internal.ffi.git2_h.git_libgit2_init;
import static com.marvinformatics.libgit4j.internal.ffi.git2_h.git_libgit2_prerelease;
import static com.marvinformatics.libgit4j.internal.ffi.git2_h.git_libgit2_version;

import com.marvinformatics.libgit4j.internal.NativeLibrary;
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
          NativeLibrary.load();
          if (git_libgit2_init() < 0) {
            throw new IllegalStateException("git_libgit2_init failed");
          }
          initialized = true;
        }
      }
    }
  }

  public static Version version() {
    init();
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment major = arena.allocate(C_INT);
      MemorySegment minor = arena.allocate(C_INT);
      MemorySegment rev = arena.allocate(C_INT);
      git_libgit2_version(major, minor, rev);
      MemorySegment prerelease = git_libgit2_prerelease();
      return new Version(
          major.get(C_INT, 0),
          minor.get(C_INT, 0),
          rev.get(C_INT, 0),
          prerelease.equals(MemorySegment.NULL)
              ? ""
              : prerelease.reinterpret(Long.MAX_VALUE).getString(0));
    }
  }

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

  public record Version(int major, int minor, int revision, String prerelease) {
    @Override
    public String toString() {
      String base = major + "." + minor + "." + revision;
      return prerelease.isEmpty() ? base : base + "-" + prerelease;
    }
  }
}
