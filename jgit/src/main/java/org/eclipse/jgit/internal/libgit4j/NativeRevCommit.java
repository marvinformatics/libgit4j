package org.eclipse.jgit.internal.libgit4j;

import org.eclipse.jgit.lib.AnyObjectId;
import org.eclipse.jgit.revwalk.RevCommit;

final class NativeRevCommit extends RevCommit {

  private static final long serialVersionUID = 1L;

  NativeRevCommit(AnyObjectId id, String message) {
    super(id);
    setMessage(message);
  }
}
