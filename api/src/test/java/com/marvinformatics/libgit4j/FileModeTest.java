package com.marvinformatics.libgit4j;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class FileModeTest {

  @Test
  void readsEveryModeAndTheLegacyGroupWritableBlob() {
    for (FileMode mode : FileMode.values()) {
      assertThat(FileMode.fromLibgit2(mode.libgit2Value())).isEqualTo(mode);
    }
    assertThat(FileMode.fromLibgit2(0100664)).isEqualTo(FileMode.BLOB);
    assertThatThrownBy(() -> FileMode.fromLibgit2(0100600))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessage("unknown git_filemode_t 0100600");
  }

  @Test
  void aTreeEntryCannotBeUnreadable(@TempDir Path directory) {
    try (Repository repository = Repository.init(directory, new InitOptions().bare(true));
        TreeBuilder tree = repository.treeBuilder()) {
      Oid blob = repository.blob(new byte[] {'x'});

      assertThatThrownBy(() -> tree.insert("file", blob, FileMode.UNREADABLE))
          .isInstanceOf(IllegalArgumentException.class)
          .hasMessageContaining("UNREADABLE");
    }
  }
}
