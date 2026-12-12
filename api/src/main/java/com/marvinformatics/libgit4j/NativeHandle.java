package com.marvinformatics.libgit4j;

import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.lang.foreign.MemorySegment;
import java.lang.ref.Cleaner;
import java.util.function.Consumer;

/** Owns one libgit2 pointer and frees it exactly once. */
abstract sealed class NativeHandle implements AutoCloseable
    permits Repository,
        GitObject,
        Commit,
        Tree,
        Blob,
        AnnotatedCommit,
        Tag,
        Reference,
        Remote,
        Config,
        Index,
        TreeBuilder,
        Revwalk,
        CommitGraphWriter,
        PackBuilder,
        Diff,
        Patch,
        Blame,
        Rebase,
        Reflog,
        Odb {

  private static final Cleaner CLEANER = Cleaner.create();
  private static final Logger LOG = System.getLogger("com.marvinformatics.libgit4j");

  private final Repository owner;
  private final Consumer<MemorySegment> freeFunction;
  private final LeakReport leakReport;
  private final Cleaner.Cleanable cleanable;
  private MemorySegment pointer;

  NativeHandle(MemorySegment pointer, Repository owner, Consumer<MemorySegment> freeFunction) {
    this.pointer = pointer;
    this.owner = owner;
    this.freeFunction = freeFunction;
    this.leakReport = new LeakReport(getClass().getSimpleName());
    this.cleanable = CLEANER.register(this, leakReport);
    if (owner != null) {
      owner.trackOpenHandle(this);
    }
  }

  MemorySegment requireOpenPointer() {
    if (pointer == null) {
      throw new IllegalStateException(getClass().getSimpleName() + " is closed");
    }
    return pointer;
  }

  Repository owner() {
    return owner;
  }

  String describeOpen() {
    return super.toString();
  }

  /** Describes the handle, or {@code "<Type> (closed)"} once it is closed. */
  @Override
  public final String toString() {
    return pointer == null ? getClass().getSimpleName() + " (closed)" : describeOpen();
  }

  /** Frees the native object. Calling it again has no effect. */
  @Override
  public void close() {
    if (pointer == null) {
      return;
    }
    MemorySegment pointerToFree = pointer;
    pointer = null;
    leakReport.closed = true;
    cleanable.clean();
    if (owner != null) {
      owner.disown(this);
    }
    freeFunction.accept(pointerToFree);
  }

  private static final class LeakReport implements Runnable {
    private final String type;
    private volatile boolean closed;

    LeakReport(String type) {
      this.type = type;
    }

    @Override
    public void run() {
      if (!closed) {
        LOG.log(Level.WARNING, "{0} was garbage collected without close(); its native memory leaked", type);
      }
    }
  }
}
