package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * {@code git blame}: which commit last changed each line of a file ({@code git_blame}, git2-rs
 * {@code Blame}). Get one from {@link Repository#blameFile}.
 */
public final class Blame extends NativeHandle {

  Blame(MemorySegment pointer, Repository owner) {
    super(pointer, owner, ptr -> git2().git_blame_free(ptr));
  }

  /** The hunks in line order, together covering every blamed line. */
  public List<BlameHunk> hunks() {
    long count = git2().git_blame_hunkcount(requireOpenPointer());
    List<BlameHunk> hunks = new ArrayList<>();
    for (long i = 0; i < count; i++) {
      hunks.add(BlameHunk.fromNative(git2().git_blame_hunk_byindex(requireOpenPointer(), i)));
    }
    return List.copyOf(hunks);
  }

  /** The hunk holding line {@code line}, counted from 1, or empty past the end. */
  public Optional<BlameHunk> hunkByLine(long line) {
    MemorySegment hunk = git2().git_blame_hunk_byline(requireOpenPointer(), line);
    return hunk.equals(MemorySegment.NULL) ? Optional.empty() : Optional.of(BlameHunk.fromNative(hunk));
  }

  /** The blamed file's lines, decoded as UTF-8, each without its {@code \n}. */
  public List<String> lines() {
    long countWithSentinel = git2().git_blame_linecount(requireOpenPointer());
    List<String> lines = new ArrayList<>();
    for (long i = 1; i <= countWithSentinel; i++) {
      MemorySegment line = git2().git_blame_line_byindex(requireOpenPointer(), i);
      if (line.equals(MemorySegment.NULL)) {
        break;
      }
      line = line.reinterpret(git2().git_blame_line$sizeof());
      long length = git2().git_blame_line$len(line);
      byte[] bytes = git2().git_blame_line$ptr(line).reinterpret(length).toArray(ValueLayout.JAVA_BYTE);
      lines.add(new String(bytes, StandardCharsets.UTF_8));
    }
    return List.copyOf(lines);
  }

  /**
   * {@code git blame --contents <file>}: blames {@code contents}, such as the file as edited in the
   * working tree, on top of this blame; lines it changes have an all-zero {@link
   * BlameHunk#finalCommitId} ({@code git_blame_buffer}, git2-rs {@code blame_buffer}).
   */
  public Blame blameBuffer(byte[] contents) {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = Native.allocateOutPointer(arena);
      Native.check(
          git2().git_blame_buffer(
              out, requireOpenPointer(), arena.allocateFrom(ValueLayout.JAVA_BYTE, contents), contents.length));
      return new Blame(Native.readPointer(out), owner());
    }
  }

  @Override
  String describeOpen() {
    return "blame of " + git2().git_blame_hunkcount(requireOpenPointer()) + " hunks";
  }
}
