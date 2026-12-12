package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;
import static java.util.stream.Collectors.joining;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.util.ArrayList;
import java.util.List;

/** Commit message clean-up and trailers as git does them, through libgit2's message functions. */
final class Messages {

  private Messages() {}

  /**
   * {@code git stripspace}: trims trailing whitespace and blank lines at either end, collapses runs
   * of blank lines and ends with a newline, as {@code git commit -m} does.
   */
  static String prettify(String message) {
    return prettify(message, false, '#');
  }

  /** {@link #prettify(String)} that also drops the lines starting with {@code commentChar}, as after an editor. */
  static String prettifyWithoutComments(String message, char commentChar) {
    return prettify(message, true, commentChar);
  }

  private static String prettify(String message, boolean stripComments, char commentChar) {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment buffer = git2().git_buf$allocate(arena);
      Native.check(
          git2().git_message_prettify(buffer, arena.allocateFrom(message), stripComments ? 1 : 0, (byte) commentChar));
      return Native.readAndDisposeGitBuf(buffer);
    }
  }

  /** The {@code Key: value} lines of the message's trailer block, as {@code git interpret-trailers} reads it. */
  static List<String> trailers(String message) {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment array = git2().git_message_trailer_array$allocate(arena);
      Native.check(git2().git_message_trailers(array, arena.allocateFrom(message)));
      try {
        long count = git2().git_message_trailer_array$count(array);
        MemorySegment trailers =
            git2().git_message_trailer_array$trailers(array).reinterpret(count * git2().git_message_trailer$sizeof());
        List<String> lines = new ArrayList<>();
        for (long i = 0; i < count; i++) {
          MemorySegment trailer = git2().git_message_trailer$asSlice(trailers, i);
          lines.add(
              Native.readCStringOrNull(git2().git_message_trailer$key(trailer))
                  + ": "
                  + Native.readCStringOrNull(git2().git_message_trailer$value(trailer)));
        }
        return lines;
      } finally {
        git2().git_message_trailer_array_free(array);
      }
    }
  }

  /**
   * {@code git commit -s}: adds {@code Signed-off-by: <signer>} to a prettified message, in its
   * trailer block if it ends with one, unless it is already the last trailer, and before the blank
   * and {@code #} lines that end it.
   */
  static String signOff(String message, Signature signer) {
    List<String> lines = message.lines().toList();
    int bodyLines = lines.size();
    while (bodyLines > 0 && (lines.get(bodyLines - 1).isBlank() || lines.get(bodyLines - 1).startsWith("#"))) {
      bodyLines--;
    }
    String body = String.join("\n", lines.subList(0, bodyLines)) + "\n";
    String ignored = lines.subList(bodyLines, lines.size()).stream().map(line -> line + "\n").collect(joining());
    String signOff = "Signed-off-by: " + signer.name() + " <" + signer.email() + ">";
    List<String> trailers = trailers(body);
    if (!trailers.isEmpty() && trailers.getLast().equals(signOff)) {
      return message;
    }
    return body + (trailers.isEmpty() ? "\n" : "") + signOff + "\n" + ignored;
  }
}
