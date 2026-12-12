package com.marvinformatics.libgit4j.it;

import static com.marvinformatics.libgit4j.it.GitCli.git;
import static org.assertj.core.api.Assertions.assertThat;

import com.marvinformatics.libgit4j.FetchOptions;
import com.marvinformatics.libgit4j.Index;
import com.marvinformatics.libgit4j.InitOptions;
import com.marvinformatics.libgit4j.ObjectFormat;
import com.marvinformatics.libgit4j.Remote;
import com.marvinformatics.libgit4j.Repository;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.parallel.Isolated;
import org.junit.jupiter.params.Parameter;

/**
 * Git LFS through the user's XDG attributes file, which every repository in this JVM reads. It runs
 * alone, so no concurrent test stages a {@code *.bin} file while the file sends it through LFS.
 */
@BothFormats
@Isolated
class LfsXdgAttributesIT {

  private static final String REPOSITORY = "lfs.git";

  @TempDir Path directory;

  @Parameter ObjectFormat format;

  @Test
  void aPushUploadsWhenOnlyTheUsersXdgAttributesFileMentionsLfs() throws IOException {
    directory = directory.toRealPath();
    Path served = Files.createDirectories(directory.resolve("served"));
    Path bare = served.resolve(REPOSITORY);
    Repository.init(bare, new InitOptions().objectFormat(format).bare(true).initialBranch("main")).close();
    Path plain = directory.resolve("plain");
    Repository.init(plain, new InitOptions().objectFormat(format).initialBranch("main")).close();
    byte[] content = new byte[300 * 1024];
    new Random(42).nextBytes(content);
    Files.write(plain.resolve("data.bin"), content);
    Path attributes =
        Files.createDirectories(IsolatedGitConfig.HOME.resolve(".config").resolve("git")).resolve("attributes");
    Files.writeString(attributes, "*.bin filter=lfs diff=lfs merge=lfs -text\n");
    try (LfsServer lfs = new LfsServer();
        GitHttpBackend gitServer = new GitHttpBackend(served, directory.resolve("http-backend.log"))) {
      gitServer.serveLfs(REPOSITORY, lfs);
      try (Repository repository = Repository.open(plain);
          Index index = repository.index()) {
        index.addPath("data.bin");
        index.write();
      }
      git(plain, "commit", "-q", "-m", "data under the user's attributes");
      git(plain, "config", "lfs.url", gitServer.url(REPOSITORY) + "/info/lfs");

      try (Repository repository = Repository.open(plain);
          Remote remote = repository.remoteAnonymous(bare.toString())) {
        remote.push(List.of("refs/heads/main:refs/heads/main"), new FetchOptions());
      }

      String oid = LfsIT.sha256(content);
      assertThat(git(plain, "cat-file", "-p", "HEAD:data.bin"))
          .isEqualTo("version https://git-lfs.github.com/spec/v1\noid sha256:" + oid + "\nsize " + content.length);
      assertThat(lfs.objects()).containsOnlyKeys(oid);
    } finally {
      Files.delete(attributes);
    }
  }
}
