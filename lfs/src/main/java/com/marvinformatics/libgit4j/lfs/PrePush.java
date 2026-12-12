package com.marvinformatics.libgit4j.lfs;

import com.marvinformatics.libgit4j.Blob;
import com.marvinformatics.libgit4j.Commit;
import com.marvinformatics.libgit4j.ErrorCode;
import com.marvinformatics.libgit4j.GitException;
import com.marvinformatics.libgit4j.GitObject;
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
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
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

  private static Set<Pointer> pointersToSend(Repository repository, PushContext push) throws IOException {
    Set<Pointer> pointers = new LinkedHashSet<>();
    List<Oid> pushed = new ArrayList<>();
    List<Oid> remoteHas = new ArrayList<>();
    try (Revwalk walk = repository.revwalk()) {
      for (PushUpdate update : push.updates()) {
        commitOf(repository, update.newId()).ifPresent(walk::push);
        commitOf(repository, update.oldId()).ifPresent(remoteHas::add);
      }
      push.remoteName()
          .ifPresent(
              remote -> {
                for (String name : repository.referenceNames("refs/remotes/" + remote + "/*")) {
                  commitOf(repository, repository.referenceNameToId(name)).ifPresent(remoteHas::add);
                }
              });
      remoteHas.forEach(walk::hide);
      walk.forEach(pushed::add);
    }
    if (pushed.isEmpty() || !Attributes.mentionLfs(repository, pushed)) {
      return pointers;
    }
    Set<Oid> seen = new HashSet<>();
    try (Odb odb = repository.odb()) {
      for (Oid commitId : remoteHas) {
        markEverythingIn(repository, commitId, seen);
      }
      for (Oid commitId : pushed) {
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

  /** Marks every tree and blob of {@code commitId} as seen, as {@code git rev-list --objects ^commit} does. */
  private static void markEverythingIn(Repository repository, Oid commitId, Set<Oid> seen) {
    try (Commit commit = repository.findCommit(commitId);
        Tree tree = commit.tree()) {
      if (seen.add(tree.id())) {
        tree.walk(TreeWalkMode.PRE_ORDER, (root, entry) -> seen.add(entry.id()) ? TreeWalkResult.OK : TreeWalkResult.SKIP);
      }
    }
  }

  /** The commit {@code id} peels to; empty for the zero id, an object missing here, or a tree or blob. */
  private static Optional<Oid> commitOf(Repository repository, Oid id) {
    if (id.isZero()) {
      return Optional.empty();
    }
    try (GitObject object = repository.revParse(id.toString());
        Commit commit = object.peelToCommit()) {
      return Optional.of(commit.id());
    } catch (GitException e) {
      if (e.code() == ErrorCode.NOT_FOUND || e.code() == ErrorCode.INVALID_SPEC || e.code() == ErrorCode.PEEL) {
        return Optional.empty();
      }
      throw e;
    }
  }
}
