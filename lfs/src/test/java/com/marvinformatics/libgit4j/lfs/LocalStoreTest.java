package com.marvinformatics.libgit4j.lfs;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Keeps objects where git-lfs does, and names no path for anything but a SHA-256 object id. */
class LocalStoreTest {

  private final LocalStore store = new LocalStore(Path.of("repo", ".git"));

  @Test
  void keepsAnObjectUnderItsOidsFirstTwoByteDirectories() {
    String oid = "4d7a214614ab2935c943f9e0ff69d22eadbb8f32b1258daaa5e2ca24d17e2393";

    assertThat(store.path(oid)).isEqualTo(Path.of("repo", ".git", "lfs", "objects", "4d", "7a", oid));
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "/etc/passwd",
        "../../../../etc/passwd",
        "4D7A214614AB2935C943F9E0FF69D22EADBB8F32B1258DAAA5E2CA24D17E2393",
        "4d7a214614ab2935c943f9e0ff69d22eadbb8f32b1258daaa5e2ca24d17e239",
        "4d7a214614ab2935c943f9e0ff69d22eadbb8f32b1258daaa5e2ca24d17e2393/..",
      })
  void refusesAnythingButASha256ObjectId(String oid) {
    assertThatThrownBy(() -> store.path(oid))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageStartingWith("not a Git LFS SHA-256 object id");
  }
}
