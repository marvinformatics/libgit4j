package org.eclipse.jgit.internal.libgit4j;

import org.eclipse.jgit.lib.ObjectId;
import org.eclipse.jgit.lib.Ref;

public record CheckedOut(String branch, ObjectId commit) {

  public Ref ref() {
    if (branch == null) {
      return null;
    }
    return new Ref() {
      @Override
      public String getName() {
        return branch;
      }

      @Override
      public boolean isSymbolic() {
        return false;
      }

      @Override
      public ObjectId getObjectId() {
        return commit;
      }
    };
  }
}
