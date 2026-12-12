package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;
import static java.util.stream.Collectors.joining;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Commit messages as git writes them: {@code git stripspace}, with {@code -s} for a comment string
 * of any length as {@code core.commentChar} allows since git 2.45, {@code core.commentChar=auto},
 * {@code git interpret-trailers} and the {@code git commit -s} trailer.
 */
final class Messages {

  private Messages() {}

  static String prettify(String message) {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment buffer = git2().git_buf$allocate(arena);
      Native.check(git2().git_message_prettify(buffer, arena.allocateFrom(message), 0, (byte) '#'));
      return Native.readAndDisposeGitBuf(buffer);
    }
  }

  static String prettifyWithoutComments(String message, String comment) {
    return prettify(
        Arrays.stream(message.split("(?<=\n)")).filter(line -> !line.startsWith(comment)).collect(joining()));
  }

  static String autoComment(String message) {
    List<String> lines = message.lines().toList();
    return "#;@!$%^&|:"
        .chars()
        .mapToObj(Character::toString)
        .filter(candidate -> lines.stream().noneMatch(line -> line.startsWith(candidate)))
        .findFirst()
        .orElseThrow(
            () -> new GitException(
                ErrorCode.INVALID,
                ErrorClass.CONFIG,
                "core.commentChar=auto found no comment character that starts no line of the message",
                false));
  }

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
