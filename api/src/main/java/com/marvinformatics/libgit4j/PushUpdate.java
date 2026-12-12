package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;

import java.lang.foreign.MemorySegment;

/**
 * One reference a push is about to update, a line of what git's {@code pre-push} hook reads
 * ({@code git_push_update}, git2-rs {@code PushUpdate}).
 *
 * @param sourceRefname the local reference pushed, such as {@code refs/heads/main}; empty when the
 *     push deletes the destination
 * @param destinationRefname the remote reference updated, such as {@code refs/heads/main}
 * @param oldId what the remote reference points to now (libgit2's {@code src}); zero (see {@link
 *     Oid#isZero()}) when the push creates it
 * @param newId what the remote reference will point to (libgit2's {@code dst}); zero when the push
 *     deletes it
 */
public record PushUpdate(String sourceRefname, String destinationRefname, Oid oldId, Oid newId) {

  static PushUpdate fromNative(MemorySegment update) {
    MemorySegment fields = update.reinterpret(git2().git_push_update$sizeof());
    return new PushUpdate(
        Native.readCStringOrNull(git2().git_push_update$src_refname(fields)),
        Native.readCStringOrNull(git2().git_push_update$dst_refname(fields)),
        Native.toOidOrNull(git2().git_push_update$src(fields)),
        Native.toOidOrNull(git2().git_push_update$dst(fields)));
  }
}
