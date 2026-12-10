package com.marvinformatics.libgit4j.internal.ffi;

public final class Git2Loader {

  private Git2Loader() {}

  public static Git2 git2() {
    return Holder.LOADED.git2();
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

  static Loaded loadCurrent() {
    try {
      NativeLibrary.load();
      return new Loaded(load(NativeLibrary.os()), null);
    } catch (RuntimeException | LinkageError e) {
      return new Loaded(null, e);
    }
  }

  record Loaded(Git2 bindings, Throwable failure) {

    Git2 git2() {
      if (failure != null) {
        throw new IllegalStateException("libgit2 could not be loaded: " + failure.getMessage(), failure);
      }
      return bindings;
    }
  }

  private static final class Holder {
    private static final Loaded LOADED = loadCurrent();
  }
}
