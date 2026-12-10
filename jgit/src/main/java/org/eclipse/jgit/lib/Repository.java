package org.eclipse.jgit.lib;

import java.io.File;
import java.io.IOException;
import org.eclipse.jgit.errors.ConfigInvalidException;
import org.eclipse.jgit.errors.NoWorkTreeException;
import org.eclipse.jgit.internal.libgit4j.NativeRepo;
import org.eclipse.jgit.internal.libgit4j.RepositoryAccess;
import org.eclipse.jgit.storage.file.FileBasedConfig;
import org.eclipse.jgit.util.FS;
import org.eclipse.jgit.util.SystemReader;

public class Repository implements AutoCloseable {

  static {
    RepositoryAccess.install(
        new RepositoryAccess.Accessor() {
          @Override
          public NativeRepo nativeRepo(Repository repository) {
            return repository.nativeRepo;
          }

          @Override
          public Repository create(NativeRepo nativeRepo) {
            return new Repository(nativeRepo);
          }
        });
  }

  private final NativeRepo nativeRepo;

  private FileBasedConfig repoConfig;

  Repository(NativeRepo nativeRepo) {
    this.nativeRepo = nativeRepo;
  }

  public synchronized StoredConfig getConfig() {
    try {
      if (repoConfig == null) {
        repoConfig =
            new FileBasedConfig(
                SystemReader.getInstance().getUserConfig(),
                new File(getDirectory(), "config"),
                FS.DETECTED);
        repoConfig.load();
      } else if (repoConfig.isOutdated()) {
        repoConfig.load();
      }
    } catch (IOException | ConfigInvalidException e) {
      throw new RuntimeException(e);
    }
    return repoConfig;
  }

  public File getDirectory() {
    return nativeRepo.gitDir();
  }

  public File getWorkTree() {
    if (isBare()) {
      throw new NoWorkTreeException();
    }
    return nativeRepo.workTree();
  }

  public boolean isBare() {
    return nativeRepo.isBare();
  }

  @Override
  public void close() {
    nativeRepo.close();
  }

  @Override
  public String toString() {
    return "Repository[" + getDirectory() + "]";
  }
}
