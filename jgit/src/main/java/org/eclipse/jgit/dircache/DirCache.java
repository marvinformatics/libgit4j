package org.eclipse.jgit.dircache;

public class DirCache {

  private final int entryCount;

  protected DirCache(int entryCount) {
    this.entryCount = entryCount;
  }

  public int getEntryCount() {
    return entryCount;
  }
}
