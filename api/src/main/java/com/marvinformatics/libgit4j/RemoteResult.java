package com.marvinformatics.libgit4j;

import java.util.List;
import java.util.stream.Collectors;

/**
 * What {@code git remote} listed, added, removed, renamed or changed.
 *
 * @param command such as {@code git remote add upstream https://example.com/repo.git}
 * @param remotes every remote after the command, sorted by name, with credentials in their URLs
 *     redacted
 * @param keptRefspecs after a rename, the fetch refspecs that are not the default and were left as
 *     they were, which git warns about; empty otherwise
 * @param listed whether the command was the listing, the only one git prints anything for
 */
public record RemoteResult(String command, List<Entry> remotes, List<String> keptRefspecs, boolean listed)
    implements GitResult {

  /**
   * One remote.
   *
   * @param name such as {@code origin}
   * @param url where it fetches from
   * @param pushUrl where it pushes to: {@code remote.<name>.pushurl}, else {@link #url}
   */
  public record Entry(String name, String url, String pushUrl) {}

  /** Copies the lists. */
  public RemoteResult {
    remotes = List.copyOf(remotes);
    keptRefspecs = List.copyOf(keptRefspecs);
  }

  /** After a listing, the remotes as {@code git remote -v} prints them, a fetch and a push line each. */
  @Override
  public String output() {
    if (!listed) {
      return "";
    }
    return remotes.stream()
        .map(remote -> remote.name() + "\t" + remote.url() + " (fetch)\n" + remote.name() + "\t" + remote.pushUrl()
            + " (push)")
        .collect(Collectors.joining("\n"));
  }

  @Override
  public String toString() {
    return GitCommandLine.describe(this);
  }
}
