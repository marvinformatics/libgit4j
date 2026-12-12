package com.marvinformatics.libgit4j.it;

import static com.marvinformatics.libgit4j.it.GitCli.git;
import static org.assertj.core.api.Assertions.assertThat;

import com.marvinformatics.libgit4j.ConfigLevel;
import com.marvinformatics.libgit4j.Libgit4j;
import com.marvinformatics.libgit4j.Repository;
import java.io.IOException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.parallel.Isolated;

/**
 * The Examples page's examples that change process-wide settings. They run alone, so no concurrent
 * test sees the settings they set, and {@link RestoresProcessWideSettings} puts them back.
 */
@Isolated
@ExtendWith(RestoresProcessWideSettings.class)
class ProcessWideExamplesIT {

  private static final String REPOSITORY = "origin.git";

  @TempDir Path directory;
  @TempDir Path home;
  @TempDir Path served;
  @TempDir Path work;

  private GitHttpBackend server;
  private String url;

  @BeforeEach
  void serveARepositoryOverHttp() throws IOException {
    git(work, "init", "-q", "-b", "main");
    git(work, "commit", "-q", "--allow-empty", "-m", "one");
    git(served, "clone", "-q", "--bare", work.toString(), REPOSITORY);
    server = new GitHttpBackend(served, served.resolve("http-backend.log"));
    url = server.url(REPOSITORY);
  }

  @AfterEach
  void stopTheServer() {
    server.close();
  }

  @Test
  void setServerTimeouts() {
    Libgit4j.setServerConnectTimeout(Duration.ofSeconds(10));
    Libgit4j.setServerTimeout(Duration.ofMinutes(2));

    Repository.clone(url, directory).close();
  }

  @Test
  void ignoreTheSystemAndUserGitConfig() {
    Libgit4j.ignoreSystemConfig();
    Libgit4j.setConfigSearchPath(ConfigLevel.GLOBAL, List.of(home));
    Libgit4j.setConfigSearchPath(ConfigLevel.XDG, List.of());

    assertThat(Libgit4j.configSearchPath(ConfigLevel.SYSTEM)).isEmpty();
  }
}
