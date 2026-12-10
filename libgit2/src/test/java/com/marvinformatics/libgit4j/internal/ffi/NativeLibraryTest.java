package com.marvinformatics.libgit4j.internal.ffi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class NativeLibraryTest {

  @ParameterizedTest
  @CsvSource({
    "Linux, linux",
    "Mac OS X, macos",
    "Windows 11, windows",
    "Windows Server 2025, windows"
  })
  void mapsOsName(String osName, String expected) {
    assertThat(NativeLibrary.os(osName)).isEqualTo(expected);
  }

  @ParameterizedTest
  @CsvSource({"amd64, x86_64", "x86_64, x86_64", "aarch64, aarch64", "arm64, aarch64"})
  void mapsArch(String osArch, String expected) {
    assertThat(NativeLibrary.arch(osArch)).isEqualTo(expected);
  }

  @ParameterizedTest
  @CsvSource({"x86", "arm", "ppc64le", "s390x", "riscv64"})
  void rejectsUnsupportedArch(String osArch) {
    assertThatThrownBy(() -> NativeLibrary.arch(osArch))
        .isInstanceOf(UnsupportedOperationException.class)
        .hasMessageContaining(osArch);
  }

  @Test
  void reusesTheExtractedLibraryAcrossRuns(@TempDir Path cache) throws IOException {
    byte[] library = {1, 2, 3};

    Path first = NativeLibrary.extract(library, cache.resolve("linux-x86_64-abc"), "libgit2.so");
    FileTime written = Files.getLastModifiedTime(first);
    Path second = NativeLibrary.extract(library, cache.resolve("linux-x86_64-abc"), "libgit2.so");

    assertThat(second).isEqualTo(first).hasBinaryContent(library);
    assertThat(Files.getLastModifiedTime(second)).isEqualTo(written);
    try (Stream<Path> files = Files.list(first.getParent())) {
      assertThat(files).containsExactly(first);
    }
  }

  @Test
  void replacesATamperedLibrary(@TempDir Path cache) throws IOException {
    Path target = cache.resolve("linux-x86_64-abc").resolve("libgit2.so");
    Files.createDirectories(target.getParent());
    Files.write(target, new byte[] {9});

    NativeLibrary.extract(new byte[] {1, 2, 3}, target.getParent(), "libgit2.so");

    assertThat(target).hasBinaryContent(new byte[] {1, 2, 3});
  }

  @Test
  void reusesTheLibraryAnotherProcessExtractedWhenTheMoveFails(@TempDir Path cache) throws IOException {
    Path target = Files.write(cache.resolve("git2.dll"), new byte[] {1, 2, 3});
    Path unmovable = cache.resolve("missing.partial");

    NativeLibrary.moveIntoPlace(unmovable, target, new byte[] {1, 2, 3});

    assertThat(target).hasBinaryContent(new byte[] {1, 2, 3});
  }

  @Test
  void rethrowsTheFailedMoveWhenTheTargetDiffers(@TempDir Path cache) throws IOException {
    Path target = Files.write(cache.resolve("git2.dll"), new byte[] {9});
    Path unmovable = cache.resolve("missing.partial");

    assertThatThrownBy(() -> NativeLibrary.moveIntoPlace(unmovable, target, new byte[] {1, 2, 3}))
        .isInstanceOf(NoSuchFileException.class);
    assertThat(target).hasBinaryContent(new byte[] {9});
  }

  @Test
  void keysTheCacheByContent() {
    assertThat(NativeLibrary.sha256(new byte[] {1})).isNotEqualTo(NativeLibrary.sha256(new byte[] {2})).hasSize(64);
  }

  @ParameterizedTest
  @CsvSource({
    "linux, '', /home/u/.cache/libgit4j",
    "linux, /xdg, /xdg/libgit4j",
    "linux, relative/dir, /home/u/.cache/libgit4j",
    "macos, '', /home/u/Library/Caches/libgit4j",
    "windows, /appdata, /appdata/libgit4j",
    "windows, relative/dir, /home/u/AppData/Local/libgit4j"
  })
  void cachesInTheUserCacheDirectoryIgnoringARelativeOverride(String os, String override, String expected) {
    String overridePath = override.startsWith("/") ? absolute(override).toString() : override;
    Map<String, String> env =
        override.isEmpty() ? Map.of() : Map.of(os.equals("windows") ? "LOCALAPPDATA" : "XDG_CACHE_HOME", overridePath);

    assertThat(NativeLibrary.cacheDirectory(os, env, Optional.of(absolute("/home/u")))).contains(absolute(expected));
  }

  @Test
  void ignoresAnOverrideThatIsNotAPath() {
    Map<String, String> env = Map.of("XDG_CACHE_HOME", "bad\u0000path");

    assertThat(NativeLibrary.cacheDirectory("linux", env, Optional.of(absolute("/home/u"))))
        .contains(absolute("/home/u/.cache/libgit4j"));
  }

  @ParameterizedTest
  @CsvSource({"linux, ''", "linux, '  '", "linux, relative/dir", "macos, ''", "windows, ''"})
  void hasNoCacheDirectoryWithoutAHomeOrAnAbsoluteOverride(String os, String override) {
    Map<String, String> env = Map.of("XDG_CACHE_HOME", override, "LOCALAPPDATA", override);

    assertThat(NativeLibrary.cacheDirectory(os, env, Optional.empty())).isEmpty();
  }

  @ParameterizedTest
  @NullSource
  @ValueSource(strings = {"?", "", "  ", "relative/home"})
  void knowsNoHomeWhenTheJdkCannotFindItOrItIsRelative(String userHome) {
    assertThat(NativeLibrary.knownHome(userHome)).isEmpty();
  }

  @Test
  void knowsAnAbsoluteHome() {
    assertThat(NativeLibrary.knownHome(absolute("/home/u").toString())).contains(absolute("/home/u"));
  }

  @Test
  void extractsToAFreshPrivateTemporaryDirectoryWhenTheCacheIsNotWritable(@TempDir Path root)
      throws IOException {
    Path unwritableCache = Files.writeString(root.resolve("a-file"), "").resolve("libgit4j");
    byte[] library = {1, 2, 3};

    Path first =
        NativeLibrary.extractToCacheOrTemporaryDirectory(
            library, Optional.of(unwritableCache), "linux-x86_64-abc", "libgit2.so", false);
    Path second =
        NativeLibrary.extractToCacheOrTemporaryDirectory(
            library, Optional.empty(), "linux-x86_64-abc", "libgit2.so", false);

    assertThat(first).hasBinaryContent(library).hasFileName("libgit2.so");
    assertThat(second).hasBinaryContent(library);
    assertThat(first.getParent()).isNotEqualTo(second.getParent());
    assertThat(first.getParent().getParent()).isEqualTo(NativeLibrary.temporaryDirectory());
    if (FileSystems.getDefault().supportedFileAttributeViews().contains("posix")) {
      assertThat(Files.getPosixFilePermissions(first.getParent()))
          .isEqualTo(PosixFilePermissions.fromString("rwx------"));
    }
  }

  @Test
  void reusesOneContentKeyedDirectoryInAPerUserTemporaryDirectory() throws IOException {
    byte[] library = {1, 2, 3};
    String versionDirectory = "windows-x86_64-" + UUID.randomUUID();
    Path keyed = NativeLibrary.temporaryDirectory().resolve("libgit4j").resolve(versionDirectory);
    try {
      Path first =
          NativeLibrary.extractToCacheOrTemporaryDirectory(library, Optional.empty(), versionDirectory, "git2.dll", true);
      Path second =
          NativeLibrary.extractToCacheOrTemporaryDirectory(library, Optional.empty(), versionDirectory, "git2.dll", true);

      assertThat(first).isEqualTo(keyed.resolve("git2.dll")).hasBinaryContent(library);
      assertThat(second).isEqualTo(first);
    } finally {
      Files.deleteIfExists(keyed.resolve("git2.dll"));
      Files.deleteIfExists(keyed);
    }
  }

  @Test
  void warnsOnlyOnceThatTheCacheIsNotWritable() {
    UncheckedIOException failure = new UncheckedIOException(new IOException("read-only"));

    NativeLibrary.warnOnceThatTheCacheIsNotWritable(failure);

    assertThat(NativeLibrary.warnOnceThatTheCacheIsNotWritable(failure)).isFalse();
  }

  @Test
  void namesTheLibraryAndTheOverrideWhenItCannotBeLoaded(@TempDir Path root) throws IOException {
    Path notALibrary = Files.write(root.resolve(System.mapLibraryName("git2")), new byte[] {1, 2, 3});

    assertThatThrownBy(() -> NativeLibrary.systemLoad(notALibrary))
        .isInstanceOf(UnsatisfiedLinkError.class)
        .hasMessageContaining(notALibrary.toAbsolutePath().toString())
        .hasMessageContaining(NativeLibrary.LIBRARY_PATH_ENV)
        .cause()
        .isInstanceOf(UnsatisfiedLinkError.class);
  }

  private static Path absolute(String rootedPath) {
    return NativeLibrary.temporaryDirectory().resolve(rootedPath.substring(1));
  }
}
