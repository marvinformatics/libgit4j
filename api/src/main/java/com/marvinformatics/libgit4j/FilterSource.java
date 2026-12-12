package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;

import java.lang.foreign.MemorySegment;
import java.net.PasswordAuthentication;
import java.nio.file.Path;
import java.util.Optional;

/**
 * The file a {@link Filter} runs on ({@code git_filter_source}, pygit2 {@code FilterSource}).
 *
 * @param path the path in the repository, with {@code /} separators, such as {@code docs/a.txt}
 * @param id the blob being checked out; empty when cleaning a file from the work tree
 * @param gitDir the repository's {@code .git} directory, or the repository itself if bare; a linked
 *     worktree's own directory under {@code .git/worktrees}
 * @param commonDir the directory every worktree of the repository shares, as {@link
 *     Repository#commonDir()}; the same as {@code gitDir} outside a linked worktree
 * @param workTree the repository's work tree; empty if bare
 */
public record FilterSource(
    String path, Optional<Oid> id, Path gitDir, Path commonDir, Optional<Path> workTree) {

  /**
   * The {@link FetchOptions#credentials} of the clone, fetch, pull, push or submodule update this
   * filter runs in, if it has any and {@code url} has the same origin (scheme, host and port) as the
   * URL they are for, the rule libgit4j applies to its own requests; empty outside such an
   * operation, such as in {@link Repository#checkoutHead}.
   */
  public Optional<PasswordAuthentication> credentialsFor(String url) {
    return OperationCredentials.forUrl(url);
  }

  static FilterSource fromNative(MemorySegment source) {
    MemorySegment repository = git2().git_filter_source_repo(source);
    return new FilterSource(
        Native.readCStringOrNull(git2().git_filter_source_path(source)),
        Optional.ofNullable(Native.toOidOrNull(git2().git_filter_source_id(source))),
        Path.of(Native.readCStringOrNull(git2().git_repository_path(repository))),
        Path.of(Native.readCStringOrNull(git2().git_repository_commondir(repository))),
        Optional.ofNullable(Native.readCStringOrNull(git2().git_repository_workdir(repository))).map(Path::of));
  }
}
