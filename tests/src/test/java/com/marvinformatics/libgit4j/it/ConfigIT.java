package com.marvinformatics.libgit4j.it;

import static com.marvinformatics.libgit4j.it.GitCli.git;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.marvinformatics.libgit4j.Config;
import com.marvinformatics.libgit4j.ErrorClass;
import com.marvinformatics.libgit4j.ErrorCode;
import com.marvinformatics.libgit4j.GitException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Removes keys with {@link Config#remove} and {@link Config#removeMultivar} and reads the file back
 * with git, and reads integers with {@link Config#getLong} as {@code git config --type=int} does.
 */
class ConfigIT {

  @TempDir Path scratch;

  private Path file;

  @BeforeEach
  void writeAConfigFile() throws IOException {
    file = scratch.resolve("config");
    Files.writeString(
        file,
        """
        [core]
        \tbare = false
        [remote "origin"]
        \tfetch = +refs/heads/*:refs/remotes/origin/*
        \tfetch = +refs/tags/*:refs/tags/*
        \tfetch = +refs/notes/*:refs/notes/*
        [submodule "lib"]
        \tflag
        \tmixed = yes
        \tmixed
        """);
  }

  @Test
  void removesASingleKeyLikeGitConfigUnset() {
    try (Config config = Config.open(file)) {
      config.remove("core.bare");
    }

    assertThat(list()).doesNotContain("core.bare").contains("remote.origin.fetch=+refs/heads/*:refs/remotes/origin/*");
  }

  @Test
  void removesAKeyWithoutAValue() {
    try (Config config = Config.open(file)) {
      config.remove("submodule.lib.flag");
    }

    assertThat(list()).doesNotContain("submodule.lib.flag").contains("submodule.lib.mixed=yes");
  }

  @Test
  void refusesToRemoveAMissingOrMalformedKey() {
    try (Config config = Config.open(file)) {
      assertThatThrownBy(() -> config.remove("core.missing"))
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.NOT_FOUND));
      assertThatThrownBy(() -> config.remove("no-section"))
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.INVALID_SPEC));
      assertThatThrownBy(() -> config.removeMultivar("no-section", ".*"))
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.INVALID_SPEC));
      assertThatThrownBy(() -> config.removeMultivar("core.missing", ".*"))
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.NOT_FOUND));
    }
  }

  @Test
  void removesNothingWhenTheRegularExpressionMatchesNoValue() {
    String before = list();

    try (Config config = Config.open(file)) {
      config.removeMultivar("remote.origin.fetch", "^nothing$");
    }

    assertThat(list()).isEqualTo(before);
  }

  @Test
  void refusesToRemoveOneOfSeveralValuesWithRemove() {
    try (Config config = Config.open(file)) {
      assertThatThrownBy(() -> config.remove("remote.origin.fetch"))
          .isInstanceOfSatisfying(
              GitException.class, e -> assertThat(e.errorClass()).isEqualTo(ErrorClass.CONFIG));
    }

    assertThat(git(scratch, "config", "--file", file.toString(), "--get-all", "remote.origin.fetch").lines())
        .hasSize(3);
  }

  @Test
  void removesTheValuesARegularExpressionMatchesLikeGitConfigUnsetAll() {
    try (Config config = Config.open(file)) {
      config.removeMultivar("remote.origin.fetch", "tags|notes");
    }

    assertThat(git(scratch, "config", "--file", file.toString(), "--get-all", "remote.origin.fetch"))
        .isEqualTo("+refs/heads/*:refs/remotes/origin/*");
  }

  @Test
  void refusesARegularExpressionOverAnEntryWithoutAValueInsteadOfCrashing() {
    try (Config config = Config.open(file)) {
      for (String key : new String[] {"submodule.lib.flag", "submodule.lib.mixed"}) {
        assertThatThrownBy(() -> config.removeMultivar(key, ".*"))
            .isInstanceOfSatisfying(
                GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.NOT_SUPPORTED));
      }
    }

    assertThat(list()).contains("submodule.lib.flag", "submodule.lib.mixed=yes", "submodule.lib.mixed\n");
  }

  @Test
  void readsAnIntegerWithASuffixLikeGitConfigTypeInt() {
    for (String value : new String[] {"7", "2k", "3m", "1g"}) {
      git(scratch, "config", "--file", file.toString(), "core.bigFileThreshold", value);
      String theirs = git(scratch, "config", "--file", file.toString(), "--type=int", "core.bigFileThreshold");

      try (Config config = Config.open(file)) {
        assertThat(config.getLong("core.bigFileThreshold")).hasValue(Long.parseLong(theirs));
      }
    }
    try (Config config = Config.open(file)) {
      assertThat(config.getLong("core.missing")).isEmpty();
      assertThatThrownBy(() -> config.getLong("remote.origin.fetch")).isInstanceOf(GitException.class);
    }
  }

  private String list() {
    return git(scratch, "config", "--file", file.toString(), "--list") + "\n";
  }
}
