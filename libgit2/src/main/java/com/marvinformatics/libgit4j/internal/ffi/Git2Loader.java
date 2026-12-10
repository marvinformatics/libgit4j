package com.marvinformatics.libgit4j.internal.ffi;

public final class Git2Loader {

  private Git2Loader() {}

  public static Git2 git2() {
    return Holder.GIT2;
  }

  static Git2 load(String os) {
    String implementation = Git2Loader.class.getPackageName() + "." + os + ".Git2Impl";
    try {
      return (Git2) Class.forName(implementation).getDeclaredConstructor().newInstance();
    } catch (ClassNotFoundException e) {
      throw new UnsupportedOperationException("libgit4j-libgit2 has no bindings for " + os, e);
    } catch (ReflectiveOperationException e) {
      throw new IllegalStateException("Cannot create " + implementation, e);
    }
  }

  private static final class Holder {
    private static final Git2 GIT2 = loadCurrent();

    private static Git2 loadCurrent() {
      NativeLibrary.load();
      return load(NativeLibrary.os());
    }
  }
}
