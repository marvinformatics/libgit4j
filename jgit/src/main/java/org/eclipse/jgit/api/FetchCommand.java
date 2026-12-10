package org.eclipse.jgit.api;

import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.eclipse.jgit.api.errors.GitAPIException;
import org.eclipse.jgit.internal.libgit4j.RepositoryAccess;
import org.eclipse.jgit.internal.libgit4j.Transfer;
import org.eclipse.jgit.lib.Repository;
import org.eclipse.jgit.transport.FetchResult;
import org.eclipse.jgit.transport.RefSpec;
import org.eclipse.jgit.transport.TagOpt;
import org.eclipse.jgit.transport.URIish;

public class FetchCommand extends TransportCommand<FetchCommand, FetchResult> {

  private String remote = "origin";

  private final List<RefSpec> refSpecs = new ArrayList<>();

  private int depth;

  private TagOpt tagOption;

  protected FetchCommand(Repository repo) {
    super(repo);
  }

  @Override
  public FetchResult call() throws GitAPIException {
    checkCallable();
    List<String> specs = refSpecs.stream().map(RefSpec::toString).toList();
    RepositoryAccess.nativeRepo(repo)
        .fetch(remote, specs, depth, tagOption, Transfer.of(credentialsProvider, timeout));
    return new FetchResult(uri(remote));
  }

  public FetchCommand setRemote(String remote) {
    checkCallable();
    this.remote = remote;
    return this;
  }

  public String getRemote() {
    return remote;
  }

  public int getTimeout() {
    return timeout;
  }

  public List<RefSpec> getRefSpecs() {
    return refSpecs;
  }

  public FetchCommand setRefSpecs(String... specs) {
    return setRefSpecs(Arrays.stream(specs).map(RefSpec::new).toList());
  }

  public FetchCommand setRefSpecs(RefSpec... specs) {
    return setRefSpecs(Arrays.asList(specs));
  }

  public FetchCommand setRefSpecs(List<RefSpec> specs) {
    checkCallable();
    refSpecs.clear();
    refSpecs.addAll(specs);
    return this;
  }

  public FetchCommand setTagOpt(TagOpt tagOpt) {
    checkCallable();
    tagOption = tagOpt;
    return this;
  }

  public FetchCommand setDepth(int depth) {
    if (depth < 1) {
      throw new IllegalArgumentException("Depth must be greater than 0");
    }
    this.depth = depth;
    return this;
  }

  private static URIish uri(String remote) {
    try {
      return new URIish(remote);
    } catch (URISyntaxException e) {
      return null;
    }
  }
}
