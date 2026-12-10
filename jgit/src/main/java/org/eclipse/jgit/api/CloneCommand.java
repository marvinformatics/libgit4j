package org.eclipse.jgit.api;

import java.io.File;
import java.io.IOException;
import java.net.URISyntaxException;
import org.eclipse.jgit.api.errors.GitAPIException;
import org.eclipse.jgit.api.errors.InvalidRemoteException;
import org.eclipse.jgit.internal.libgit4j.NativeRepo;
import org.eclipse.jgit.internal.libgit4j.RepositoryAccess;
import org.eclipse.jgit.internal.libgit4j.Transfer;
import org.eclipse.jgit.transport.TagOpt;
import org.eclipse.jgit.transport.URIish;

public class CloneCommand extends TransportCommand<CloneCommand, Git> {

  private String uri;

  private File directory;

  private boolean bare;

  private String branch;

  private boolean cloneSubmodules;

  private TagOpt tagOption;

  public CloneCommand() {
    super(null);
  }

  @Override
  public Git call() throws GitAPIException {
    if (uri == null) {
      throw new InvalidRemoteException("Invalid remote: null");
    }
    File target = directory != null ? directory : new File(humanishName());
    Transfer transfer = Transfer.of(credentialsProvider, timeout);
    Git git =
        new Git(
            RepositoryAccess.create(
                NativeRepo.cloneRepository(uri, target, bare, branch, tagOption, transfer)),
            true);
    if (cloneSubmodules && !bare) {
      cloneSubmodules(git);
    }
    return git;
  }

  public CloneCommand setURI(String uri) {
    this.uri = uri;
    return this;
  }

  public CloneCommand setDirectory(File directory) {
    this.directory = directory;
    return this;
  }

  public CloneCommand setBare(boolean bare) {
    this.bare = bare;
    return this;
  }

  public CloneCommand setBranch(String branch) {
    this.branch = branch;
    return this;
  }

  public CloneCommand setCloneSubmodules(boolean cloneSubmodules) {
    this.cloneSubmodules = cloneSubmodules;
    return this;
  }

  public CloneCommand setTagOption(TagOpt tagOption) {
    this.tagOption = tagOption;
    return this;
  }

  public CloneCommand setNoTags() {
    return setTagOption(TagOpt.NO_TAGS);
  }

  private void cloneSubmodules(Git git) throws GitAPIException {
    git.submoduleInit().call();
    git.submoduleUpdate().setCredentialsProvider(credentialsProvider).setTimeout(timeout).call();
    for (String path : git.submoduleStatus().call().keySet()) {
      try (Git child = Git.open(new File(git.getRepository().getWorkTree(), path))) {
        cloneSubmodules(child);
      } catch (IOException e) {
        throw new InvalidRemoteException("Cannot open submodule " + path, e);
      }
    }
  }

  private String humanishName() throws InvalidRemoteException {
    try {
      return new URIish(uri).getHumanishName();
    } catch (URISyntaxException | IllegalArgumentException e) {
      throw new InvalidRemoteException("Invalid remote: " + uri, e);
    }
  }
}
