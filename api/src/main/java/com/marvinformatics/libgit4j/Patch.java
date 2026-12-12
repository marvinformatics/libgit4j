package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;
import static java.lang.foreign.ValueLayout.JAVA_BYTE;
import static java.lang.foreign.ValueLayout.JAVA_LONG;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.util.Objects;
import java.util.Optional;

/**
 * The text changes of one file, hunk by hunk and line by line ({@code git_patch}, git2-rs {@code
 * Patch}): one entry of {@code git diff}. Get one from {@link #fromDiff}, {@link #fromBlobs}, {@link
 * #fromBlobAndBuffer} or {@link #fromBuffers}.
 */
public final class Patch extends NativeHandle {

  private Patch(MemorySegment pointer, Repository owner, Arena contents) {
    super(
        pointer,
        owner,
        ptr -> {
          git2().git_patch_free(ptr);
          if (contents != null) {
            contents.close();
          }
        });
  }

  /**
   * The patch of the delta at {@code index} of {@link Diff#deltas()}; empty when the diff's options
   * leave the delta out, such as an unchanged file. A binary file's patch has no hunks, and its
   * {@link #toText()} is {@code git diff}'s "Binary files ... differ". It stays usable after the diff
   * is closed.
   *
   * @throws IndexOutOfBoundsException if there is no delta at {@code index}
   */
  public static Optional<Patch> fromDiff(Diff diff, long index) {
    Objects.checkIndex(index, git2().git_diff_num_deltas(diff.requireOpenPointer()));
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = Native.allocateOutPointer(arena);
      Native.check(git2().git_patch_from_diff(out, diff.requireOpenPointer(), index));
      MemorySegment patch = Native.readPointer(out);
      return patch.equals(MemorySegment.NULL) ? Optional.empty() : Optional.of(new Patch(patch, diff.owner(), null));
    }
  }

  /**
   * {@code git diff --no-index} of two contents, without a repository; the caller must close the
   * result.
   *
   * @param oldContent {@code null} for a file that is added
   * @param oldPath the old file's name in the patch text, {@code null} for {@code newPath}
   * @param newContent {@code null} for a file that is deleted
   * @param newPath the new file's name in the patch text, {@code null} for {@code oldPath}
   */
  public static Patch fromBuffers(
      byte[] oldContent, String oldPath, byte[] newContent, String newPath, DiffOptions options) {
    Arena contents = Arena.ofShared();
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = Native.allocateOutPointer(arena);
      Native.check(
          git2().git_patch_from_buffers(
              out,
              allocateOrNull(contents, oldContent),
              oldContent == null ? 0 : oldContent.length,
              Native.allocateOrNull(arena, oldPath),
              allocateOrNull(contents, newContent),
              newContent == null ? 0 : newContent.length,
              Native.allocateOrNull(arena, newPath),
              options.toNative(arena)));
      return new Patch(Native.readPointer(out), null, contents);
    } catch (RuntimeException e) {
      contents.close();
      throw e;
    }
  }

  /**
   * {@code git diff <old-blob> <new-blob>}. It stays usable after the blobs are closed.
   *
   * @param oldBlob {@code null} for a file that is added
   * @param oldPath the old file's name in the patch text, {@code null} for {@code newPath}
   * @param newBlob {@code null} for a file that is deleted
   * @param newPath the new file's name in the patch text, {@code null} for {@code oldPath}
   */
  public static Patch fromBlobs(Blob oldBlob, String oldPath, Blob newBlob, String newPath, DiffOptions options) {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = Native.allocateOutPointer(arena);
      Native.check(
          git2().git_patch_from_blobs(
              out,
              pointerOrNull(oldBlob),
              Native.allocateOrNull(arena, oldPath),
              pointerOrNull(newBlob),
              Native.allocateOrNull(arena, newPath),
              options.toNative(arena)));
      return new Patch(Native.readPointer(out), ownerOf(oldBlob, newBlob), null);
    }
  }

  /**
   * A blob against new content, such as a committed file against its edited text, like {@code git
   * diff} of the file. It stays usable after the blob is closed.
   *
   * @param oldBlob {@code null} for a file that is added
   * @param oldPath the old file's name in the patch text, {@code null} for {@code newPath}
   * @param newContent {@code null} for a file that is deleted
   * @param newPath the new file's name in the patch text, {@code null} for {@code oldPath}
   */
  public static Patch fromBlobAndBuffer(
      Blob oldBlob, String oldPath, byte[] newContent, String newPath, DiffOptions options) {
    Arena contents = Arena.ofShared();
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = Native.allocateOutPointer(arena);
      Native.check(
          git2().git_patch_from_blob_and_buffer(
              out,
              pointerOrNull(oldBlob),
              Native.allocateOrNull(arena, oldPath),
              allocateOrNull(contents, newContent),
              newContent == null ? 0 : newContent.length,
              Native.allocateOrNull(arena, newPath),
              options.toNative(arena)));
      return new Patch(Native.readPointer(out), ownerOf(oldBlob, null), contents);
    } catch (RuntimeException e) {
      contents.close();
      throw e;
    }
  }

  private static MemorySegment pointerOrNull(Blob blob) {
    return blob == null ? MemorySegment.NULL : blob.requireOpenPointer();
  }

  private static Repository ownerOf(Blob oldBlob, Blob newBlob) {
    return oldBlob != null ? oldBlob.owner() : newBlob == null ? null : newBlob.owner();
  }

  private static MemorySegment allocateOrNull(Arena arena, byte[] content) {
    return content == null ? MemorySegment.NULL : arena.allocateFrom(JAVA_BYTE, content);
  }

  /** The file this patch changes. */
  public DiffDelta delta() {
    return DiffDelta.fromNative(git2().git_patch_get_delta(requireOpenPointer()));
  }

  /** How many {@code @@} hunks it has. */
  public int hunkCount() {
    return Math.toIntExact(git2().git_patch_num_hunks(requireOpenPointer()));
  }

  /**
   * The hunk at {@code hunkIndex}, counted from 0.
   *
   * @throws IndexOutOfBoundsException if there is no such hunk
   */
  public DiffHunk hunk(int hunkIndex) {
    Objects.checkIndex(hunkIndex, hunkCount());
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = Native.allocateOutPointer(arena);
      Native.check(git2().git_patch_get_hunk(out, MemorySegment.NULL, requireOpenPointer(), hunkIndex));
      return DiffHunk.fromNative(Native.readPointer(out));
    }
  }

  /**
   * How many lines the hunk at {@code hunkIndex} has.
   *
   * @throws IndexOutOfBoundsException if there is no such hunk
   */
  public int lineCountInHunk(int hunkIndex) {
    Objects.checkIndex(hunkIndex, hunkCount());
    int count = git2().git_patch_num_lines_in_hunk(requireOpenPointer(), hunkIndex);
    Native.check(count);
    return count;
  }

  /**
   * The line at {@code lineIndex} of the hunk at {@code hunkIndex}, both counted from 0.
   *
   * @throws IndexOutOfBoundsException if there is no such hunk or line
   */
  public DiffLine lineInHunk(int hunkIndex, int lineIndex) {
    Objects.checkIndex(lineIndex, lineCountInHunk(hunkIndex));
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = Native.allocateOutPointer(arena);
      Native.check(git2().git_patch_get_line_in_hunk(out, requireOpenPointer(), hunkIndex, lineIndex));
      return DiffLine.fromNative(Native.readPointer(out));
    }
  }

  /** The context, added and deleted lines it counts. */
  public DiffLineStats lineStats() {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment context = arena.allocate(JAVA_LONG);
      MemorySegment additions = arena.allocate(JAVA_LONG);
      MemorySegment deletions = arena.allocate(JAVA_LONG);
      Native.check(git2().git_patch_line_stats(context, additions, deletions, requireOpenPointer()));
      return new DiffLineStats(context.get(JAVA_LONG, 0), additions.get(JAVA_LONG, 0), deletions.get(JAVA_LONG, 0));
    }
  }

  /**
   * The size of the patch text in bytes; the added and deleted lines alone, each with its {@code +} or
   * {@code -}, when every flag is false.
   *
   * @param includeContext also count unchanged context lines
   * @param includeHunkHeaders also count the {@code @@} lines
   * @param includeFileHeaders also count the {@code diff --git} and {@code ---}/{@code +++} lines
   */
  public long size(boolean includeContext, boolean includeHunkHeaders, boolean includeFileHeaders) {
    return git2().git_patch_size(
        requireOpenPointer(), includeContext ? 1 : 0, includeHunkHeaders ? 1 : 0, includeFileHeaders ? 1 : 0);
  }

  /** The patch as {@code git diff} prints it for this file, headers included. */
  public String toText() {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment buffer = git2().git_buf$allocate(arena);
      try {
        Native.check(git2().git_patch_to_buf(buffer, requireOpenPointer()));
        MemorySegment text = git2().git_buf$ptr(buffer);
        return text.equals(MemorySegment.NULL) ? "" : Native.readCStringOrNull(text);
      } finally {
        git2().git_buf_dispose(buffer);
      }
    }
  }

  @Override
  String describeOpen() {
    return "patch of " + delta().newFile().path();
  }
}
