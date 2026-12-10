package org.eclipse.jgit.api;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import org.eclipse.jgit.api.errors.GitAPIException;
import org.eclipse.jgit.api.errors.NoFilepatternException;
import org.eclipse.jgit.dircache.DirCache;
import org.eclipse.jgit.internal.libgit4j.RepositoryAccess;
import org.eclipse.jgit.lib.Repository;

public class AddCommand extends GitCommand<DirCache> {

  private final List<String> filepatterns = new ArrayList<>();

  public AddCommand(Repository repo) {
    super(repo);
  }

  public AddCommand addFilepattern(String filepattern) {
    checkCallable();
    filepatterns.add(filepattern);
    return this;
  }

  public AddCommand addFilepatterns(String... patterns) {
    return addFilepatterns(Arrays.asList(patterns));
  }

  public AddCommand addFilepatterns(Collection<String> patterns) {
    checkCallable();
    filepatterns.addAll(patterns);
    return this;
  }

  @Override
  public DirCache call() throws GitAPIException, NoFilepatternException {
    if (filepatterns.isEmpty()) {
      throw new NoFilepatternException("At least one pattern is expected");
    }
    checkCallable();
    DirCache dirCache = RepositoryAccess.nativeRepo(repo).add(filepatterns);
    setCallable(false);
    return dirCache;
  }
}
