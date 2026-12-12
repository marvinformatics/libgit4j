package com.marvinformatics.libgit4j.lfs;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** Derives the LFS endpoint from a remote URL as git-lfs does, and refuses to guess one for local paths. */
class EndpointTest {

  @ParameterizedTest
  @CsvSource({
    "https://example.com/org/repo, https://example.com/org/repo.git/info/lfs",
    "https://example.com/org/repo.git, https://example.com/org/repo.git/info/lfs",
    "https://example.com/org/repo.git/, https://example.com/org/repo.git/info/lfs",
    "https://user:token@example.com:8443/repo, https://example.com:8443/repo.git/info/lfs",
    "http://127.0.0.1:8080/repo.git, http://127.0.0.1:8080/repo.git/info/lfs",
    "ssh://git@example.com:2222/org/repo.git, https://example.com/org/repo.git/info/lfs",
    "git@example.com:org/repo, https://example.com/org/repo.git/info/lfs",
  })
  void derivesTheEndpointFromTheRemoteUrlLikeGitLfs(String remoteUrl, String endpoint) throws IOException {
    assertThat(Endpoint.derive(remoteUrl)).isEqualTo(endpoint);
  }

  @ParameterizedTest
  @ValueSource(strings = {"/srv/git/repo.git", "file:///srv/git/repo.git", "C:\\repo", "C:/repo", "d:/git/repo.git"})
  void refusesToGuessAnEndpointForLocalRemotes(String remoteUrl) {
    assertThatThrownBy(() -> Endpoint.derive(remoteUrl))
        .isInstanceOf(IOException.class)
        .hasMessageContaining("set lfs.url");
  }
}
