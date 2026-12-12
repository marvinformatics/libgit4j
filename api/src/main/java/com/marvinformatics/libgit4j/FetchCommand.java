package com.marvinformatics.libgit4j;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * {@link Git#fetch()}: the remote the current branch tracks, else {@code origin}, with its
 * configured refspecs.
 */
final class FetchCommand {

  private final Git git;

  FetchCommand(Git git) {
    this.git = git;
  }

  FetchResult call() {
    return call(git.upstreamRemoteOrOrigin());
  }

  FetchResult call(String remoteName) {
    Repository repository = git.repo();
    String tracking = "refs/remotes/" + remoteName + "/";
    Map<String, Oid> before = tips(repository, tracking);
    String url;
    try (Remote fetched = repository.findRemote(remoteName)) {
      fetched.fetch(List.of(), git.fetchOptions());
      url = fetched.url();
    }
    List<FetchResult.Update> updates = new ArrayList<>();
    tips(repository, tracking).forEach((name, id) -> {
      Optional<Oid> old = Optional.ofNullable(before.get(name));
      if (!old.equals(Optional.of(id))) {
        updates.add(new FetchResult.Update(name, old, id));
      }
    });
    return new FetchResult(GitCommandLine.git(List.of("fetch")), GitCommandLine.url(url), updates);
  }

  private static Map<String, Oid> tips(Repository repository, String prefix) {
    Map<String, Oid> tips = new LinkedHashMap<>();
    for (String name : repository.referenceNames(prefix + "*")) {
      if (!name.endsWith("/HEAD")) {
        tips.put(name, repository.referenceNameToId(name));
      }
    }
    return tips;
  }
}
