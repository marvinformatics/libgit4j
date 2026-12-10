package org.eclipse.jgit.revwalk;

import org.eclipse.jgit.lib.AnyObjectId;
import org.eclipse.jgit.lib.ObjectId;

public abstract class RevObject extends ObjectId {

  private static final long serialVersionUID = 1L;

  RevObject(AnyObjectId name) {
    super(name);
  }

  public final ObjectId getId() {
    return this;
  }
}
