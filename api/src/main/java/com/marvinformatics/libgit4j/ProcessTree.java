package com.marvinformatics.libgit4j;

import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;

/**
 * A process and every process it starts, recorded while the process runs, so that a descendant
 * orphaned by its parent's exit, which {@link Process#descendants()} no longer reaches, is still
 * found and stopped by {@link #destroyForcibly()}.
 */
final class ProcessTree {

  private static final Duration RECORD_INTERVAL = Duration.ofMillis(10);

  private final Process root;
  private final Set<ProcessHandle> recorded = ConcurrentHashMap.newKeySet();
  private final Thread recorder;

  ProcessTree(Process root) {
    this.root = root;
    this.recorder = Thread.ofVirtual().name("libgit4j-process-tree-" + root.pid()).start(this::recordWhileAlive);
  }

  private void recordWhileAlive() {
    try {
      while (root.isAlive()) {
        record();
        Thread.sleep(RECORD_INTERVAL);
      }
    } catch (InterruptedException destroyed) {
      Thread.currentThread().interrupt();
    }
  }

  private void record() {
    root.descendants().forEach(recorded::add);
    List.copyOf(recorded).forEach(handle -> handle.descendants().forEach(recorded::add));
  }

  List<ProcessHandle> destroyForcibly() {
    recorder.interrupt();
    record();
    List<ProcessHandle> tree = Stream.concat(recorded.stream(), Stream.of(root.toHandle())).toList();
    tree.forEach(ProcessHandle::destroyForcibly);
    return tree;
  }
}
