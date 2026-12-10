package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;

/**
 * A config file level whose search path {@link Libgit4j#setConfigSearchPath} sets, named like git's
 * config scopes ({@code git_config_level_t}, git2-rs {@code ConfigLevel}). libgit2 2.0 no longer reads
 * Windows' ProgramData config, so there is no such level.
 */
public enum ConfigLevel {
  /** {@code git config --system}, such as {@code /etc/gitconfig}. */
  SYSTEM,
  /** {@code $XDG_CONFIG_HOME/git/config}. */
  XDG,
  /** {@code git config --global}, {@code ~/.gitconfig}. */
  GLOBAL;

  int libgit2Value() {
    return switch (this) {
      case SYSTEM -> git2().GIT_CONFIG_LEVEL_SYSTEM();
      case XDG -> git2().GIT_CONFIG_LEVEL_XDG();
      case GLOBAL -> git2().GIT_CONFIG_LEVEL_GLOBAL();
    };
  }
}
