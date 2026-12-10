package com.marvinformatics.libgit4j.internal.ffi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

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
}
