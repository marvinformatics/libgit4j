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

  private final byte[] contents;

  Blame(MemorySegment pointer, Repository owner) {
    this(pointer, owner, null);
  }

  private Blame(MemorySegment pointer, Repository owner, byte[] contents) {
    super(pointer, owner, ptr -> git2().git_blame_free(ptr));
    this.contents = contents;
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
    requireOpenPointer();
    if (contents != null) {
      return linesOf(contents);
    }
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

  private static List<String> linesOf(byte[] contents) {
    List<String> lines = new ArrayList<>();
    int start = 0;
    for (int i = 0; i < contents.length; i++) {
      if (contents[i] == '\n') {
        lines.add(new String(contents, start, i - start, StandardCharsets.UTF_8));
        start = i + 1;
      }
    }
    if (start < contents.length) {
      lines.add(new String(contents, start, contents.length - start, StandardCharsets.UTF_8));
    }
    return List.copyOf(lines);
  }

  /**
   * {@code git blame --contents <file>}: blames {@code contents}, such as the file as edited in the
   * working tree, on top of this blame; lines it changes have an all-zero {@link
   * BlameHunk#finalCommitId} ({@code git_blame_buffer}, git2-rs {@code blame_buffer}).
   *
   * @param contents at least one byte; libgit2 cannot blame an empty buffer
   * @throws IllegalArgumentException if {@code contents} is empty
   */
  public Blame blameBuffer(byte[] contents) {
    if (contents.length == 0) {
      throw new IllegalArgumentException("libgit2 cannot blame an empty buffer");
    }
    byte[] copy = contents.clone();
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = Native.allocateOutPointer(arena);
      Native.check(
          git2().git_blame_buffer(
              out, requireOpenPointer(), arena.allocateFrom(ValueLayout.JAVA_BYTE, copy), copy.length));
      return new Blame(Native.readPointer(out), owner(), copy);
    }
  }

  @Override
  String describeOpen() {
    return "blame of " + git2().git_blame_hunkcount(requireOpenPointer()) + " hunks";
  }
}
