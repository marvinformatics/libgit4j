package com.marvinformatics.libgit4j.lfs;

import com.marvinformatics.libgit4j.Config;
import com.marvinformatics.libgit4j.Repository;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Where a repository's Git LFS server is, found like git-lfs finds it: {@code lfs.url}, then {@code
 * remote.<name>.lfsurl}, in git config and then in the work tree's {@code .lfsconfig}, else derived
 * from the remote's URL as {@code <url>.git/info/lfs}.
 */
final class Endpoint {

  static final String DEFAULT_REMOTE = "origin";

  private static final Pattern HTTP = Pattern.compile("https?://.+", Pattern.CASE_INSENSITIVE);
  private static final Pattern USER_INFO = Pattern.compile("^(https?://)[^@/]+@", Pattern.CASE_INSENSITIVE);
  private static final Pattern SSH = Pattern.compile("ssh://(?:[^@/]+@)?([^:/]+)(?::\\d+)?/(.+)");
  private static final Pattern WINDOWS_DRIVE = Pattern.compile("[A-Za-z]:[\\\\/].*");
  private static final Pattern SCP_LIKE = Pattern.compile("(?:[^@/]+@)?([^:/]+):(?!//)(.+)");

  private Endpoint() {}

  /**
   * The endpoint for {@code remoteName}'s server, or for {@code remoteUrl} when the remote has no
   * name.
   *
   * @throws IOException if nothing is configured and the URL is not HTTP(S) or SSH
   */
  static String resolve(Repository repository, Optional<String> remoteName, String remoteUrl)
      throws IOException {
    Optional<String> configured;
    try (Config config = repository.config()) {
      configured = configured(config, remoteName);
    }
    if (configured.isEmpty()) {
      Optional<Path> lfsConfig = repository.workTree().map(workTree -> workTree.resolve(".lfsconfig"));
      if (lfsConfig.isPresent() && Files.isRegularFile(lfsConfig.get())) {
        try (Config config = Config.open(lfsConfig.get())) {
          configured = configured(config, remoteName);
        }
      }
    }
    return configured.isPresent() ? trimSlash(configured.get()) : derive(remoteUrl);
  }

  static Optional<String> remoteUrl(Repository repository, String remoteName) {
    try (Config config = repository.config()) {
      return config.get("remote." + remoteName + ".url");
    }
  }

  private static Optional<String> configured(Config config, Optional<String> remoteName) {
    return config.get("lfs.url").or(() -> remoteName.flatMap(name -> config.get("remote." + name + ".lfsurl")));
  }

  static String derive(String remoteUrl) throws IOException {
    if (remoteUrl == null) {
      throw new IOException("no Git LFS endpoint: set lfs.url or the remote's URL");
    }
    if (HTTP.matcher(remoteUrl).matches()) {
      return withInfoLfs(trimSlash(USER_INFO.matcher(remoteUrl).replaceFirst("$1")));
    }
    Matcher ssh = SSH.matcher(remoteUrl);
    if (ssh.matches()) {
      return withInfoLfs("https://" + ssh.group(1) + "/" + trimSlash(ssh.group(2)));
    }
    Matcher scpLike = SCP_LIKE.matcher(remoteUrl);
    if (scpLike.matches() && !remoteUrl.contains("://") && !WINDOWS_DRIVE.matcher(remoteUrl).matches()) {
      return withInfoLfs("https://" + scpLike.group(1) + "/" + trimSlash(scpLike.group(2)));
    }
    throw new IOException(
        "no Git LFS endpoint for a remote URL that is neither HTTP(S) nor SSH: set lfs.url to the"
            + " server's HTTP(S) URL");
  }

  private static String withInfoLfs(String url) {
    return url.endsWith(".git") ? url + "/info/lfs" : url + ".git/info/lfs";
  }

  private static String trimSlash(String url) {
    return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
  }
}
