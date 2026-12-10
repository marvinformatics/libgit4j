package org.eclipse.jgit.internal.libgit4j;

import org.eclipse.jgit.dircache.DirCache;

final class NativeDirCache extends DirCache {

  NativeDirCache(int entryCount) {
    super(entryCount);
  }
}
