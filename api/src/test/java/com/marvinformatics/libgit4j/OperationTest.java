package com.marvinformatics.libgit4j;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Checks that an {@link Operation} prints as the equivalent git command with the URL redacted. */
class OperationTest {

  @ParameterizedTest
  @CsvSource(
      delimiter = '|',
      value = {
        "https://user:secret@host/repo.git | https://user:***@host/repo.git",
        "https://ghp_secret@host/repo.git | https://***@host/repo.git",
        "https://user:se@cret@host/repo.git | https://user:***@host/repo.git",
        "https://user:se cret^@host/repo.git | https://user:***@host/repo.git",
        "https://user:se/cret@host/repo.git | https://user:***@host/repo.git",
        "https://user:se?cret@host/repo.git | https://user:***@host/repo.git",
        "https://user:dummy%5Esecret@host:8443/repo.git | https://user:***@host:8443/repo.git",
        "http://x-access-token:secret@127.0.0.1:8080/ | http://x-access-token:***@127.0.0.1:8080/",
        "https://host/repo.git | https://host/repo.git",
        "https://host:8443/repo.git | https://host:8443/repo.git",
        "git@github.com:org/repo.git | git@github.com:org/repo.git",
        "/srv/git/repo.git | /srv/git/repo.git"
      })
  void redactsUserInfo(String url, String redacted) {
    assertThat(new Operation.Fetch(url, List.of(), 0).redactedUrl()).isEqualTo(redacted);
  }

  @Test
  void printsTheEquivalentGitCommandWithTheUrlRedacted() {
    String url = "https://x-access-token:secret@host/repo.git";

    assertThat(new Operation.Clone(url, "v1", 1))
        .hasToString("git clone --revision v1 --depth 1 https://x-access-token:***@host/repo.git");
    assertThat(new Operation.Fetch(url, List.of("main", "v1"), 0))
        .hasToString("git fetch https://x-access-token:***@host/repo.git main v1");
    assertThat(new Operation.SubmoduleUpdate("lib", url, null, 2))
        .hasToString("git submodule update --init --depth 2 -- lib");
    assertThat(new Operation.Push(url, List.of("+refs/heads/main:refs/heads/main")))
        .hasToString("git push https://x-access-token:***@host/repo.git +refs/heads/main:refs/heads/main");
    assertThat(new Operation.SubmoduleAdd(url, "lib", 1))
        .hasToString("git submodule add --depth 1 https://x-access-token:***@host/repo.git lib");
  }
}
