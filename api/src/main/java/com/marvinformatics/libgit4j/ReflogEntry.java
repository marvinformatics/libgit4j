package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;

import java.lang.foreign.MemorySegment;
import java.util.Optional;

/**
 * One line of a {@link Reflog}, as {@code git reflog} shows it ({@code git_reflog_entry}, git2-rs
 * {@code ReflogEntry}).
 *
 * @param oldId what the reference pointed to before; the zero id for the first entry
 * @param newId what it pointed to after
 * @param committer who moved it, and when
 * @param message such as {@code commit: subject} or {@code checkout: moving from a to b}; empty when
 *     none was written
 */
public record ReflogEntry(Oid oldId, Oid newId, Signature committer, Optional<String> message) {

  static ReflogEntry fromNative(MemorySegment entry) {
    return new ReflogEntry(
        Native.toOidOrNull(git2().git_reflog_entry_id_old(entry)),
        Native.toOidOrNull(git2().git_reflog_entry_id_new(entry)),
        Signature.fromNative(git2().git_reflog_entry_committer(entry)),
        Optional.ofNullable(Native.readCStringOrNull(git2().git_reflog_entry_message(entry))));
  }
}
