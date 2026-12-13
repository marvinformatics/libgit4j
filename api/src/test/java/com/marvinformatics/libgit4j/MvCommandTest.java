package com.marvinformatics.libgit4j;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.marvinformatics.libgit4j.MvCommand.Replaced;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Checks how {@link MvCommand} puts back the files a forced move set aside. */
class MvCommandTest {

  @Test
  void restoresEverySetAsideFileItCanAndNamesTheOnesItCannot(@TempDir Path scratch) throws IOException {
    Path occupied = Files.writeString(scratch.resolve("occupied.txt"), "moved here\n");
    Path occupiedAside = Files.writeString(scratch.resolve(".libgit4j-mv-1"), "occupied\n");
    Path free = scratch.resolve("free.txt");
    Path freeAside = Files.writeString(scratch.resolve(".libgit4j-mv-2"), "free\n");

    assertThatThrownBy(
            () -> MvCommand.restore(List.of(new Replaced(free, freeAside), new Replaced(occupied, occupiedAside))))
        .isInstanceOf(IllegalStateException.class)
        .hasMessage("Cannot restore " + occupied + " is still at " + occupiedAside)
        .satisfies(failure -> assertThat(failure.getSuppressed()).hasSize(1));
    assertThat(free).hasContent("free");
    assertThat(occupiedAside).hasContent("occupied");
  }
}
