package com.marvinformatics.libgit4j.lfs;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Names a Git LFS server in errors by its origin only, never its user info, path or query. */
class LfsClientTest {

  @ParameterizedTest
  @CsvSource({
    "https://user:token@host.example/org/repo.git/info/lfs?sig=secret#x, https://host.example",
    "http://127.0.0.1:8080/lfs, http://127.0.0.1:8080",
    "https://[::1]:443/lfs, https://[::1]:443",
  })
  void anOriginIsTheSchemeHostAndPort(String url, String origin) {
    assertThat(LfsClient.origin(url)).contains(origin);
  }

  @Test
  void aUrlWithoutAHostHasNoOrigin() {
    assertThat(LfsClient.origin("/srv/lfs")).isEmpty();
    assertThat(LfsClient.origin("not a url")).isEmpty();
  }
}
