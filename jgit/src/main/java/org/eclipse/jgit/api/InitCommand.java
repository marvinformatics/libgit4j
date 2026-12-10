package org.eclipse.jgit.api;

import java.io.File;
import java.util.concurrent.Callable;
import java.util.regex.Pattern;
import org.eclipse.jgit.api.errors.GitAPIException;
import org.eclipse.jgit.api.errors.InvalidRefNameException;
import org.eclipse.jgit.internal.libgit4j.NativeRepo;
import org.eclipse.jgit.internal.libgit4j.RepositoryAccess;
import org.eclipse.jgit.util.FS;
import org.eclipse.jgit.util.SystemReader;

public class InitCommand implements Callable<Git> {

  private static final Pattern INVALID_REF_NAME =
      Pattern.compile("(^/|/$|^\\.|\\.\\.|//|@\\{|\\.lock$|/\\.|[\\x00-\\x20~^:?*\\[\\\\\\x7f])");

  private File directory;

  private boolean bare;

  private String initialBranch;

  public InitCommand() {}

  @Override
  public Git call() throws GitAPIException {
    File target = directory;
    if (target == null) {
      target = new File(SystemReader.getInstance().getProperty("user.dir"));
    }
    return new Git(RepositoryAccess.create(NativeRepo.init(target, bare, initialBranch)), true);
  }

  public InitCommand setDirectory(File directory) {
    this.directory = directory;
    return this;
  }

  public InitCommand setBare(boolean bare) {
    this.bare = bare;
    return this;
  }

  public InitCommand setFs(FS fs) {
    return this;
  }

  public InitCommand setInitialBranch(String branch) throws InvalidRefNameException {
    if (branch != null && (branch.isBlank() || INVALID_REF_NAME.matcher(branch).find())) {
      throw new InvalidRefNameException("Branch name " + branch + " is not allowed");
    }
    initialBranch = branch;
    return this;
  }
}
