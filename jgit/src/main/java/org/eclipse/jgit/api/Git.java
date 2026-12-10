package org.eclipse.jgit.api;

import java.io.File;
import java.io.IOException;
import org.eclipse.jgit.internal.libgit4j.NativeRepo;
import org.eclipse.jgit.internal.libgit4j.RepositoryAccess;
import org.eclipse.jgit.lib.Repository;
import org.eclipse.jgit.util.FS;

public class Git implements AutoCloseable {

  private final Repository repo;

  private final boolean closeRepo;

  public static Git open(File dir) throws IOException {
    return open(dir, FS.DETECTED);
  }

  public static Git open(File dir, FS fs) throws IOException {
    return new Git(RepositoryAccess.create(NativeRepo.open(dir)), true);
  }

  public static Git wrap(Repository repo) {
    return new Git(repo);
  }

  public static CloneCommand cloneRepository() {
    return new CloneCommand();
  }

  public static InitCommand init() {
    return new InitCommand();
  }

  public Git(Repository repo) {
    this(repo, false);
  }

  Git(Repository repo, boolean closeRepo) {
    if (repo == null) {
      throw new NullPointerException();
    }
    this.repo = repo;
    this.closeRepo = closeRepo;
  }

  @Override
  public void close() {
    if (closeRepo) {
      repo.close();
    }
  }

  public CommitCommand commit() {
    return new CommitCommand(repo);
  }

  public AddCommand add() {
    return new AddCommand(repo);
  }

  public FetchCommand fetch() {
    return new FetchCommand(repo);
  }

  public PushCommand push() {
    return new PushCommand(repo);
  }

  public CheckoutCommand checkout() {
    return new CheckoutCommand(repo);
  }

  public SubmoduleAddCommand submoduleAdd() {
    return new SubmoduleAddCommand(repo);
  }

  public SubmoduleInitCommand submoduleInit() {
    return new SubmoduleInitCommand(repo);
  }

  public SubmoduleStatusCommand submoduleStatus() {
    return new SubmoduleStatusCommand(repo);
  }

  public SubmoduleUpdateCommand submoduleUpdate() {
    return new SubmoduleUpdateCommand(repo);
  }

  public RemoteAddCommand remoteAdd() {
    return new RemoteAddCommand(repo);
  }

  public Repository getRepository() {
    return repo;
  }

  @Override
  public String toString() {
    return "Git[" + repo + "]";
  }
}
