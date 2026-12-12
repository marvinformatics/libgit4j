package com.marvinformatics.libgit4j.lfs;

import com.marvinformatics.libgit4j.Blob;
import com.marvinformatics.libgit4j.Config;
import com.marvinformatics.libgit4j.Delta;
import com.marvinformatics.libgit4j.Diff;
import com.marvinformatics.libgit4j.DiffDelta;
import com.marvinformatics.libgit4j.DiffOptions;
import com.marvinformatics.libgit4j.ErrorCode;
import com.marvinformatics.libgit4j.GitException;
import com.marvinformatics.libgit4j.GitObject;
import com.marvinformatics.libgit4j.Oid;
import com.marvinformatics.libgit4j.Repository;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Where a repository's Git LFS server is, found like git-lfs finds it: {@code lfs.url}, then {@code
 * remote.<name>.lfsurl}, in git config and then in {@code .lfsconfig}, from the work tree or else
 * from the index or {@code HEAD}, else derived
 * from the remote's URL as {@code <url>.git/info/lfs}.
 */
final class Endpoint {

  static final String DEFAULT_REMOTE = "origin";

  private static final String LFS_CONFIG = ".lfsconfig";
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
      configured = configuredInLfsConfig(repository, remoteName);
    }
    return configured.isPresent() ? trimSlash(configured.get()) : derive(remoteUrl);
  }

  private static Optional<String> configuredInLfsConfig(Repository repository, Optional<String> remoteName)
      throws IOException {
    Optional<Path> inWorkTree = repository.workTree().map(workTree -> workTree.resolve(LFS_CONFIG));
    if (inWorkTree.isPresent() && Files.isRegularFile(inWorkTree.get())) {
      return configuredIn(inWorkTree.get(), remoteName);
    }
    Optional<Oid> committed = committedLfsConfig(repository);
    if (committed.isEmpty()) {
      return Optional.empty();
    }
    Path copy = Files.createTempFile("libgit4j-lfs", ".lfsconfig");
    try {
      try (Blob blob = repository.findBlob(committed.get())) {
        Files.write(copy, blob.content());
      }
      return configuredIn(copy, remoteName);
    } finally {
      Files.delete(copy);
    }
  }

  /** The {@code .lfsconfig} blob staged in the index, else the one in {@code HEAD}, as git-lfs reads it. */
  private static Optional<Oid> committedLfsConfig(Repository repository) {
    Optional<Oid> headTree = idOf(repository, "HEAD^{tree}");
    try (Diff staged = repository.diffTreeToIndex(headTree.orElse(null), new DiffOptions().pathspecs(List.of(LFS_CONFIG)))) {
      for (DiffDelta delta : staged.deltas()) {
        if (delta.status() != Delta.DELETED && delta.newFile().path().equals(LFS_CONFIG)) {
          return Optional.of(delta.newFile().id());
        }
      }
    }
    return headTree.isPresent() ? idOf(repository, "HEAD:" + LFS_CONFIG) : Optional.empty();
  }

  private static Optional<Oid> idOf(Repository repository, String revision) {
    try (GitObject object = repository.revParse(revision)) {
      return Optional.of(object.id());
    } catch (GitException e) {
      if (e.code() == ErrorCode.NOT_FOUND || e.code() == ErrorCode.UNBORN_BRANCH) {
        return Optional.empty();
      }
      throw e;
    }
  }

  private static Optional<String> configuredIn(Path lfsConfig, Optional<String> remoteName) {
    try (Config config = Config.open(lfsConfig)) {
      return configured(config, remoteName);
    }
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
