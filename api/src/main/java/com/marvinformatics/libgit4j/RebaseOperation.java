package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;

import java.lang.foreign.MemorySegment;
import java.util.Optional;

/**
 * One step of a {@link Rebase} ({@code git_rebase_operation}, git2-rs {@code RebaseOperation}).
 *
 * @param type what the step does
 * @param id the commit it applies; the zero id for {@link RebaseOperationType#EXEC}
 * @param exec the command an {@link RebaseOperationType#EXEC} step runs; empty for the others
 */
public record RebaseOperation(RebaseOperationType type, Oid id, Optional<String> exec) {

  static RebaseOperation fromNative(MemorySegment operation) {
    MemorySegment sized = operation.reinterpret(git2().git_rebase_operation$sizeof());
    return new RebaseOperation(
        RebaseOperationType.fromLibgit2(git2().git_rebase_operation$type(sized)),
        Native.toOidOrNull(git2().git_rebase_operation$id(sized)),
        Optional.ofNullable(Native.readCStringOrNull(git2().git_rebase_operation$exec(sized))));
  }
}
