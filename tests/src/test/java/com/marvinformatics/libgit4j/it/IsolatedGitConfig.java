package com.marvinformatics.libgit4j.it;

import com.marvinformatics.libgit4j.ConfigLevel;
import com.marvinformatics.libgit4j.Libgit4j;
import java.nio.file.Path;
import java.util.List;
import org.junit.platform.launcher.LauncherSession;
import org.junit.platform.launcher.LauncherSessionListener;

/**
 * Before any test runs, points libgit2's home directory and its global and xdg config at {@code
 * target/home} and makes it ignore the system config, so neither the developer's nor the machine's
 * git config, SSH keys or known hosts reach the tests on any OS.
 */
public class IsolatedGitConfig implements LauncherSessionListener {

  static final Path HOME = Path.of("target", "home").toAbsolutePath();

  @Override
  public void launcherSessionOpened(LauncherSession session) {
    isolate();
  }

  static void isolate() {
    Libgit4j.setHomeDirectory(HOME);
    Libgit4j.ignoreSystemConfig();
    Libgit4j.setConfigSearchPath(ConfigLevel.GLOBAL, List.of(HOME));
    Libgit4j.setConfigSearchPath(ConfigLevel.XDG, List.of(HOME.resolve(".config").resolve("git")));
  }
}
