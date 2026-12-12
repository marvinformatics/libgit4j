package com.marvinformatics.libgit4j.lfs;

import com.marvinformatics.libgit4j.Blob;
import com.marvinformatics.libgit4j.Commit;
import com.marvinformatics.libgit4j.ErrorCode;
import com.marvinformatics.libgit4j.GitException;
import com.marvinformatics.libgit4j.ObjectType;
import com.marvinformatics.libgit4j.Odb;
import com.marvinformatics.libgit4j.Oid;
import com.marvinformatics.libgit4j.PushContext;
import com.marvinformatics.libgit4j.PushUpdate;
import com.marvinformatics.libgit4j.Repository;
import com.marvinformatics.libgit4j.Revwalk;
import com.marvinformatics.libgit4j.Tree;
import com.marvinformatics.libgit4j.TreeWalkMode;
import com.marvinformatics.libgit4j.TreeWalkResult;
import java.io.IOException;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * What git-lfs's pre-push hook does: finds the LFS pointers in the commits a push sends, those not
 * reachable from what the remote already has, and uploads their objects before the references go.
 */
final class PrePush {

  private PrePush() {}

  static void upload(PushContext push) throws IOException {
    Repository repository = push.repository();
    List<Pointer> pointers = List.copyOf(pointersToSend(repository, push));
    if (pointers.isEmpty()) {
      return;
    }
    LfsClient.forRemote(repository, push.remoteName(), push.url(), push::credentialsFor)
        .upload(pointers, new LocalStore(repository.commonDir()));
  }

  private static Set<Pointer> pointersToSend(Repository repository, PushContext push) {
    Set<Pointer> pointers = new LinkedHashSet<>();
    if (push.updates().stream().allMatch(update -> update.newId().isZero())) {
      return pointers;
    }
    Set<Oid> seen = new HashSet<>();
    try (Revwalk walk = repository.revwalk();
        Odb odb = repository.odb()) {
      for (PushUpdate update : push.updates()) {
        if (!update.newId().isZero()) {
          walk.push(update.newId());
        }
        if (!update.oldId().isZero() && hasCommit(repository, update.oldId())) {
          walk.hide(update.oldId());
        }
      }
      push.remoteName().ifPresent(remote -> walk.hideGlob("refs/remotes/" + remote + "/*"));
      for (Oid commitId : walk) {
        try (Commit commit = repository.findCommit(commitId);
            Tree tree = commit.tree()) {
          tree.walk(
              TreeWalkMode.PRE_ORDER,
              (root, entry) -> {
                if (!seen.add(entry.id())) {
                  return TreeWalkResult.SKIP;
                }
                if (entry.type() == ObjectType.BLOB && odb.readHeader(entry.id()).size() < Pointer.MAX_SIZE) {
                  try (Blob blob = repository.findBlob(entry.id())) {
                    Pointer.parse(blob.content()).ifPresent(pointers::add);
                  }
                }
                return TreeWalkResult.OK;
              });
        }
      }
    }
    return pointers;
  }

  private static boolean hasCommit(Repository repository, Oid id) {
    try (Commit commit = repository.findCommit(id)) {
      return true;
    } catch (GitException e) {
      if (e.code() == ErrorCode.NOT_FOUND) {
        return false;
      }
      throw e;
    }
  }
}
