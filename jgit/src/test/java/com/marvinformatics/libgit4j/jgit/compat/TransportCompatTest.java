package com.marvinformatics.libgit4j.jgit.compat;

import static com.marvinformatics.libgit4j.jgit.compat.Compat.assertSameResult;

import com.marvinformatics.libgit4j.jgit.compat.scenario.SubmoduleScenarios;
import com.marvinformatics.libgit4j.jgit.compat.scenario.TransportScenarios;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class TransportCompatTest {

  @ParameterizedTest
  @NullAndEmptySource
  @ValueSource(
      strings = {
        "git@github.com:foo/bar.git",
        "git@github.com:foo/bar",
        "git@gitlab.example.com:group/sub/proj.git",
        "git@github.com:/foo/bar.git",
        "git@bitbucket.org:team/project.git",
        "git@github.com:foo/bar.baz.git",
        "myuser@github.com:foo/bar.git",
        "git@",
        "git@github.com",
        "git@:foo/bar.git",
        "git@github.com:",
        "  ",
        "not-a-url",
        "https://github.com/foo/bar.git",
        "https://x-access-token:secret@github.com:8443/foo/bar.git",
        "https://github.com/foo/a%20b.git",
        "ssh://git@github.com/foo/bar.git",
        "ssh://git@[::1]:2222/~user/repo.git",
        "file:///path/to/repo",
        "file:/path/to/repo",
        "file://C:/path/repo",
        "../sibling-repo",
        "/abs/path",
        "C:/windows/path",
        "host:~user/repo.git",
      })
  void givenUri_whenParsed_thenMatchesJGit(String input) {
    assertSameResult(TransportScenarios.class, "uri", input);
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "0123456789012345678901234567890123456789",
        "+main:main",
        "refs/heads/*:refs/remotes/origin/*",
        "+refs/heads/*:refs/remotes/origin/*",
        ":",
        ":refs/heads/gone",
        "refs/heads/*:refs/remotes/origin/main",
        "^refs/heads/skip",
        "+^refs/heads/skip",
        "refs//heads",
        "refs/heads/",
        "HEAD",
      })
  void givenRefSpec_whenParsed_thenMatchesJGit(String input) {
    assertSameResult(TransportScenarios.class, "refSpec", input);
  }

  @Test
  void givenTagOpt_whenEnumerated_thenMatchesJGit() {
    assertSameResult(TransportScenarios.class, "tagOpt");
  }

  @Test
  void givenUsernamePasswordProvider_whenAsked_thenAnswersLikeJGit() {
    assertSameResult(TransportScenarios.class, "usernamePassword");
  }

  @Test
  void givenSubmoduleStatus_whenRead_thenMatchesJGit() {
    assertSameResult(
        SubmoduleScenarios.class,
        "status",
        "0123456789012345678901234567890123456789",
        "abc1234567890123456789012345678901234567");
  }
}
