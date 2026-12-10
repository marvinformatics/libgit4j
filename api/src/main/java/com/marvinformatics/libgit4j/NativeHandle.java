package com.marvinformatics.libgit4j;

import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.lang.foreign.MemorySegment;
import java.lang.ref.Cleaner;
import java.util.function.Consumer;

/**
 * Owns one libgit2 pointer and frees it exactly once. A handle created from a repository is also
 * owned by that repository, which frees it on close if the caller has not.
 */
abstract sealed class NativeHandle implements AutoCloseable
    permits Repository, GitObject, Commit, Reference, Remote, Config {

  private static final Cleaner CLEANER = Cleaner.create();
  private static final Logger LOG = System.getLogger("com.marvinformatics.libgit4j");

  private final Repository owner;
  private final Consumer<MemorySegment> free;
  private final LeakReport leakReport;
  private final Cleaner.Cleanable cleanable;
  private MemorySegment pointer;

  NativeHandle(MemorySegment pointer, Repository owner, Consumer<MemorySegment> free) {
    this.pointer = pointer;
    this.owner = owner;
    this.free = free;
    this.leakReport = new LeakReport(getClass().getSimpleName());
    this.cleanable = CLEANER.register(this, leakReport);
    if (owner != null) {
      owner.adopt(this);
    }
  }

  MemorySegment pointer() {
    if (pointer == null) {
      throw new IllegalStateException(getClass().getSimpleName() + " is closed");
    }
    return pointer;
  }

  Repository owner() {
    return owner;
  }

  boolean isClosed() {
    return pointer == null;
  }

  /** Frees the native object. Calling it again has no effect. */
  @Override
  public void close() {
    if (pointer == null) {
      return;
    }
    MemorySegment released = pointer;
    pointer = null;
    leakReport.closed = true;
    cleanable.clean();
    if (owner != null) {
      owner.release(this);
    }
    free.accept(released);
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
