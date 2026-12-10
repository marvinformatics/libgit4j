package org.eclipse.jgit.internal.libgit4j;

import org.eclipse.jgit.lib.Repository;

public final class RepositoryAccess {

  public interface Accessor {

    NativeRepo nativeRepo(Repository repository);

    Repository create(NativeRepo nativeRepo);
  }

  private static volatile Accessor accessor;

  private RepositoryAccess() {}

  public static void install(Accessor installed) {
    if (accessor == null) {
      accessor = installed;
    }
  }

  public static NativeRepo nativeRepo(Repository repository) {
    return accessor().nativeRepo(repository);
  }

  public static Repository create(NativeRepo nativeRepo) {
    return accessor().create(nativeRepo);
  }

  private static Accessor accessor() {
    if (accessor == null) {
      try {
        Class.forName(Repository.class.getName(), true, Repository.class.getClassLoader());
      } catch (ClassNotFoundException e) {
        throw new IllegalStateException(e);
      }
    }
    return accessor;
  }
}
