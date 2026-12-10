package org.eclipse.jgit.util;

import java.io.File;

public abstract class FS {

  public static final FS DETECTED = detect();

  private volatile File userHome;

  protected FS() {}

  public static FS detect() {
    return detect(null);
  }

  public static FS detect(Boolean cygwinUsed) {
    return new Detected();
  }

  public abstract FS newInstance();

  public boolean supportsSymlinks() {
    return !SystemReader.getInstance().isWindows();
  }

  public boolean isCaseSensitive() {
    return !SystemReader.getInstance().isWindows() && !SystemReader.getInstance().isMacOS();
  }

  public File userHome() {
    File home = userHome;
    if (home == null) {
      String property = SystemReader.getInstance().getProperty("user.home");
      home = property == null || property.isEmpty() ? null : new File(property).getAbsoluteFile();
      userHome = home;
    }
    return home;
  }

  public FS setUserHome(File path) {
    userHome = path;
    return this;
  }

  private static final class Detected extends FS {

    @Override
    public FS newInstance() {
      return new Detected();
    }
  }
}
