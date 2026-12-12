package com.marvinformatics.libgit4j.it;

import static com.marvinformatics.libgit4j.it.GitCli.git;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.marvinformatics.libgit4j.ErrorCode;
import com.marvinformatics.libgit4j.FetchOptions;
import com.marvinformatics.libgit4j.GitException;
import com.marvinformatics.libgit4j.ObjectFormat;
import com.marvinformatics.libgit4j.Repository;
import com.marvinformatics.libgit4j.Submodule;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.Parameter;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Runs {@link Submodule#deinit} and {@link Submodule#sync} on SHA-1 and SHA-256 superprojects and
 * compares each result with what {@code git submodule deinit} and {@code git submodule sync} leave in
 * a twin superproject.
 */
@BothFormats
class SubmoduleMaintenanceIT {

  @TempDir Path scratch;

  @Parameter ObjectFormat format;

  private Path lib;
  private Path parent;
  private Path twin;

  @BeforeEach
  void createTwoSuperprojects() throws IOException {
    lib = scratch.resolve("lib");
    git(scratch, "init", "-q", "--object-format=" + objectFormatName(), "-b", "main", lib.toString());
    Files.writeString(lib.resolve("lib.txt"), "lib\n");
    git(lib, "add", "lib.txt");
    git(lib, "commit", "-q", "-m", "lib");
    parent = superproject("parent");
    twin = superproject("twin");
  }

  @Test
  void deinitEmptiesTheWorkTreeAndUnregistersLikeGitSubmoduleDeinit() throws IOException {
    Files.writeString(parent.resolve(".git/modules/lib/info/exclude"), "*.log\n");
    Files.writeString(parent.resolve("lib/build.log"), "ignored\n");
    git(parent, "config", "submodule.lib.branch", "main");
    git(twin, "config", "submodule.lib.branch", "main");

    try (Repository repository = Repository.open(parent)) {
      repository.submodules().getFirst().deinit(false);
    }
    git(twin, "submodule", "deinit", "-q", "lib");

    assertThat(parent.resolve("lib")).isEmptyDirectory();
    assertThat(localConfig(parent)).isEqualTo(localConfig(twin)).doesNotContain("submodule.");
    assertThat(git(parent, "config", "--file", ".git/modules/lib/config", "--list"))
        .isEqualTo(git(twin, "config", "--file", ".git/modules/lib/config", "--list"))
        .doesNotContain("core.worktree");
    assertThat(git(parent, "submodule", "status")).startsWith("-");

    git(parent, "-c", "protocol.file.allow=always", "submodule", "update", "-q", "--init");
    assertThat(parent.resolve("lib/lib.txt")).hasContent("lib");
  }

  @Test
  void deinitRemovesKeysWithoutAValueLikeGit() throws IOException {
    for (Path superproject : List.of(parent, twin)) {
      Files.writeString(
          superproject.resolve(".git/config"), "[submodule \"lib\"]\n\tflag\n", StandardOpenOption.APPEND);
    }

    try (Repository repository = Repository.open(parent)) {
      repository.submodules().getFirst().deinit(false);
    }
    git(twin, "submodule", "deinit", "-q", "lib");

    assertThat(localConfig(parent)).isEqualTo(localConfig(twin)).doesNotContain("submodule.");
  }

  @Test
  void deinitRefusesAKeyWithSeveralEntriesOneWithoutAValueBeforeChangingAnything() throws IOException {
    Files.writeString(
        parent.resolve(".git/config"), "[submodule \"lib\"]\n\tflag = yes\n\tflag\n", StandardOpenOption.APPEND);
    String configBefore = localConfig(parent);

    try (Repository repository = Repository.open(parent)) {
      Submodule submodule = repository.submodules().getFirst();
      assertThatThrownBy(() -> submodule.deinit(true))
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.NOT_SUPPORTED));
    }

    assertThat(parent.resolve("lib/lib.txt")).exists();
    assertThat(localConfig(parent)).isEqualTo(configBefore);
  }

  @Test
  void deinitRefusesAWorkTreeThatResolvesOutsideTheParent() throws IOException {
    Path outside = Files.createDirectories(scratch.resolve("outside"));
    Files.writeString(outside.resolve("keep.txt"), "keep\n");
    delete(parent.resolve("lib"));
    Files.createSymbolicLink(parent.resolve("lib"), outside);

    try (Repository repository = Repository.open(parent)) {
      Submodule submodule = repository.submodules().getFirst();
      assertThatThrownBy(() -> submodule.deinit(true))
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.INVALID));
    }

    assertThat(outside.resolve("keep.txt")).hasContent("keep");
  }

  @Test
  void deinitTwiceDoesNothingTheSecondTime() {
    try (Repository repository = Repository.open(parent)) {
      Submodule submodule = repository.submodules().getFirst();
      submodule.deinit(false);
      submodule.deinit(false);
    }

    assertThat(parent.resolve("lib")).isEmptyDirectory();
    assertThat(localConfig(parent)).doesNotContain("submodule.");
  }

  @Test
  void updateChecksOutADeinitializedSubmoduleAgainAtTheCommitThatIsNowRecorded() throws IOException {
    try (Repository repository = Repository.open(parent)) {
      repository.submodules().getFirst().deinit(false);
    }
    Files.writeString(lib.resolve("lib.txt"), "lib v2\n");
    git(lib, "commit", "-q", "-a", "-m", "v2");
    String recorded = git(lib, "rev-parse", "HEAD");
    git(parent, "update-index", "--cacheinfo", "160000," + recorded + ",lib");
    git(parent, "commit", "-q", "-m", "lib v2");

    try (Repository repository = Repository.open(parent)) {
      repository.submodules().getFirst().update(new FetchOptions().allowFileProtocol(true));
    }

    assertThat(parent.resolve("lib/lib.txt")).hasContent("lib v2");
    assertThat(git(parent, "submodule", "status")).startsWith(" " + recorded + " lib ");
    assertThat(git(parent, "status", "--porcelain")).isEmpty();
  }

  @Test
  void aFailedUpdateLeavesTheSubmoduleDeinitialized() {
    try (Repository repository = Repository.open(parent)) {
      repository.submodules().getFirst().deinit(false);
    }
    String missing = "1".repeat(format == ObjectFormat.SHA1 ? 40 : 64);
    git(parent, "update-index", "--cacheinfo", "160000," + missing + ",lib");
    git(parent, "commit", "-q", "-m", "record a commit lib does not have");
    git(parent, "config", "submodule.lib.branch", "main");
    String deinitializedConfig = localConfig(parent);
    String moduleConfig = git(parent, "config", "--file", ".git/modules/lib/config", "--list");

    try (Repository repository = Repository.open(parent)) {
      Submodule submodule = repository.submodules().getFirst();
      assertThatThrownBy(() -> submodule.update(new FetchOptions().allowFileProtocol(true)))
          .isInstanceOf(GitException.class);
    }

    assertThat(parent.resolve("lib")).isEmptyDirectory();
    assertThat(localConfig(parent))
        .isEqualTo(deinitializedConfig)
        .contains("submodule.lib.branch=main")
        .doesNotContain("submodule.lib.url");
    assertThat(git(parent, "config", "--file", ".git/modules/lib/config", "--list")).isEqualTo(moduleConfig);
  }

  @ParameterizedTest
  @ValueSource(strings = {"untracked", "modified", "staged", "committed", "without .git"})
  void deinitRefusesLocalChangesLikeGitUnlessForced(String change) throws IOException {
    Consumer<Path> makeChange =
        superproject -> {
          Path workTree = superproject.resolve("lib");
          switch (change) {
            case "untracked" -> write(workTree.resolve("new.txt"));
            case "modified" -> write(workTree.resolve("lib.txt"));
            case "staged" -> {
              write(workTree.resolve("lib.txt"));
              git(workTree, "add", "lib.txt");
            }
            case "without .git" -> delete(workTree.resolve(".git"));
            default -> git(workTree, "commit", "-q", "--allow-empty", "-m", "local");
          }
        };
    makeChange.accept(parent);
    makeChange.accept(twin);
    String configBefore = localConfig(parent);

    assertThatThrownBy(() -> git(twin, "submodule", "deinit", "-q", "lib"))
        .hasMessageContaining("contains local modifications");
    try (Repository repository = Repository.open(parent)) {
      Submodule submodule = repository.submodules().getFirst();
      assertThatThrownBy(() -> submodule.deinit(false))
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.MODIFIED))
          .hasMessageContaining("contains local modifications");
      assertThat(parent.resolve("lib/lib.txt")).exists();
      assertThat(localConfig(parent)).isEqualTo(configBefore);

      submodule.deinit(true);
    }
    git(twin, "submodule", "deinit", "-q", "--force", "lib");

    assertThat(parent.resolve("lib")).isEmptyDirectory();
    assertThat(localConfig(parent)).isEqualTo(localConfig(twin));
  }

  @Test
  void deinitRefusesAWorkTreeWithItsOwnGitDirectory() throws IOException {
    Path workTree = parent.resolve("lib");
    try (Stream<Path> entries = Files.list(workTree)) {
      entries.forEach(SubmoduleMaintenanceIT::delete);
    }
    git(scratch, "clone", "-q", lib.toString(), workTree.toString());
    String configBefore = localConfig(parent);

    try (Repository repository = Repository.open(parent)) {
      Submodule submodule = repository.submodules().getFirst();
      assertThatThrownBy(() -> submodule.deinit(true))
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.NOT_SUPPORTED))
          .hasMessageContaining(".git directory");
    }

    assertThat(workTree.resolve("lib.txt")).exists();
    assertThat(workTree.resolve(".git")).isDirectory();
    assertThat(localConfig(parent)).isEqualTo(configBefore);
  }

  @ParameterizedTest
  @ValueSource(booleans = {false, true})
  void syncCopiesTheGitmodulesUrlLikeGitSubmoduleSync(boolean relative) throws IOException {
    Path moved = scratch.resolve("moved");
    git(scratch, "clone", "-q", "--bare", lib.toString(), moved.toString());
    String url = relative ? "../moved" : moved.toString();
    git(parent, "config", "--file", ".gitmodules", "submodule.lib.url", url);
    git(twin, "config", "--file", ".gitmodules", "submodule.lib.url", url);

    try (Repository repository = Repository.open(parent)) {
      repository.submodules().getFirst().sync();
    }
    git(twin, "submodule", "sync", "-q");

    assertThat(withForwardSlashes(git(parent, "config", "submodule.lib.url")))
        .isEqualTo(withForwardSlashes(git(twin, "config", "submodule.lib.url")))
        .endsWith("moved");
    assertThat(withForwardSlashes(git(parent.resolve("lib"), "remote", "get-url", "origin")))
        .isEqualTo(withForwardSlashes(git(twin.resolve("lib"), "remote", "get-url", "origin")))
        .endsWith("moved");
  }

  private static String withForwardSlashes(String url) {
    return url.replace('\\', '/');
  }

  @Test
  void syncLeavesADeinitializedSubmoduleUnregisteredLikeGit() {
    git(parent, "submodule", "deinit", "-q", "lib");
    git(parent, "config", "--file", ".gitmodules", "submodule.lib.url", scratch.resolve("moved").toString());

    try (Repository repository = Repository.open(parent)) {
      repository.submodules().getFirst().sync();
    }

    assertThat(localConfig(parent)).doesNotContain("submodule.");
  }

  private Path superproject(String name) throws IOException {
    Path superproject = scratch.resolve(name);
    git(scratch, "init", "-q", "--object-format=" + objectFormatName(), "-b", "main", superproject.toString());
    git(superproject, "-c", "protocol.file.allow=always", "submodule", "add", "-q", lib.toString(), "lib");
    git(superproject, "commit", "-q", "-m", "add lib");
    return superproject;
  }

  private String objectFormatName() {
    return format.name().toLowerCase(Locale.ROOT);
  }

  private static String localConfig(Path superproject) {
    return git(superproject, "config", "--local", "--list");
  }

  private static void write(Path file) {
    try {
      Files.writeString(file, "changed\n");
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private static void delete(Path path) {
    try {
      if (Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS)) {
        try (Stream<Path> children = Files.list(path)) {
          children.forEach(SubmoduleMaintenanceIT::delete);
        }
      }
      Files.delete(path);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }
}
