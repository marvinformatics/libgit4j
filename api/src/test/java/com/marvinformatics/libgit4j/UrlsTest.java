package com.marvinformatics.libgit4j;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Checks that {@link Urls} reads an origin only when it is unambiguous, so credentials fail closed. */
class UrlsTest {

  @ParameterizedTest
  @CsvSource(
      delimiter = '|',
      nullValues = "none",
      value = {
        "https://host/repo.git | https://host:443",
        "HTTPS://Host:443/repo.git | https://host:443",
        "http://u:p@127.0.0.1:8080/repo.git | http://127.0.0.1:8080",
        "http://token@host | http://host:80",
        "https://[::1]:8443/repo.git | https://[::1]:8443",
        "https://[::1]/repo.git | https://[::1]:443",
        "https://u:p@ss@host/repo.git | none",
        "https://a@good.example/@evil.example/x@good.example/y | none",
        "https://good.example/@evil.example/repo.git | none",
        "https://host/repo@v1 | none",
        "https://host:http/repo.git | none",
        "ssh://host/repo.git | ssh://host:22",
        "ssh://host:22/repo.git | ssh://host:22",
        "git@host:repo.git | none",
        "/srv/repo.git | none"
      })
  void readsTheOriginOnlyWhenItIsUnambiguous(String url, String origin) {
    assertThat(Urls.origin(url)).isEqualTo(origin);
  }

  @ParameterizedTest
  @CsvSource(
      delimiter = '|',
      nullValues = "none",
      value = {
        "http://u:p@127.0.0.1:8080/repo.git | true",
        "http://u:@host/repo.git | true",
        "http://token@host:8080/repo.git | false",
        "https://host:443/repo@v1:x | false",
        "https://host/repo.git | false",
        "/srv/u:p@repo.git | false",
        "none | false"
      })
  void tellsWhetherTheUrlCarriesAPassword(String url, boolean password) {
    assertThat(Urls.hasPassword(url)).isEqualTo(password);
  }

  @ParameterizedTest
  @CsvSource(
      delimiter = '|',
      nullValues = "none",
      value = {
        "https://host/a.git | https://user:secret@HOST:443/b.git | true",
        "http://127.0.0.1:8080/a.git | http://127.0.0.1:8081/a.git | false",
        "https://host/a.git | http://host/a.git | false",
        "https://good.example/a.git | https://good.example/@evil.example/a.git | false",
        "none | https://host/a.git | false",
        "https://host/a.git | none | false"
      })
  void comparesOrigins(String expected, String actual, boolean same) {
    assertThat(Urls.sameOrigin(expected, actual)).isEqualTo(same);
  }

  @ParameterizedTest
  @CsvSource(
      delimiter = '|',
      value = {
        "/srv/repo.git | true",
        "repo.git | true",
        "./sub/repo.git | true",
        "file:///srv/repo.git | true",
        "FILE:///srv/repo.git | true",
        "C:\\repos\\repo.git | true",
        "C:/repos/repo.git | true",
        "https://host/repo.git | false",
        "ssh://host/repo.git | false",
        "git@host:repo.git | false",
        "host:path/repo.git | false"
      })
  void tellsLocalPathsAndFileUrlsFromRemotes(String url, boolean local) {
    assertThat(Urls.isLocal(url)).isEqualTo(local);
  }

  @ParameterizedTest
  @CsvSource(
      delimiter = '|',
      value = {
        "/srv/repo.git | true",
        "C:\\repos\\repo.git | true",
        "file:///srv/repo.git | false",
        "FILE:///srv/repo.git | false",
        "https://host/repo.git | false",
        "git@host:repo.git | false"
      })
  void tellsPlainLocalPathsFromFileUrls(String url, boolean localPath) {
    assertThat(Urls.isLocalPath(url)).isEqualTo(localPath);
  }

  @ParameterizedTest
  @CsvSource(
      delimiter = '|',
      value = {
        "https://x-access-token:s3cret@host/repo.git | https://host/repo.git",
        "https://token@host:8443/repo.git?a=b@c | https://host:8443/repo.git?a=b@c",
        "https://u:p@ss@host/repo.git | https://host/repo.git",
        "https://host/repo@v1 | https://host/repo@v1",
        "git@host:repo.git | host:repo.git",
        "/srv/user@host:repo.git | /srv/user@host:repo.git",
        "file:///srv/repo.git | file:///srv/repo.git"
      })
  void dropsTheUserAndPasswordLikeGitAnonymizesAUrl(String url, String anonymous) {
    assertThat(Urls.anonymize(url)).isEqualTo(anonymous);
  }
}
