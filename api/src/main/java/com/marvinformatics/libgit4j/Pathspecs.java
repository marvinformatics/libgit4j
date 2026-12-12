package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.util.List;
import java.util.stream.LongStream;

/** The pathspecs that match no path of an index or tree, through {@code git_pathspec_match_*}. */
final class Pathspecs {

  private interface Match {
    int into(MemorySegment list, int flags, MemorySegment pathspec);
  }

  private Pathspecs() {}

  static List<String> unmatchedIn(Index index, List<String> pathspecs) {
    return unmatched(pathspecs, (list, flags, pathspec) ->
        git2().git_pathspec_match_index(list, index.requireOpenPointer(), flags, pathspec));
  }

  static List<String> unmatchedIn(Tree tree, List<String> pathspecs) {
    return unmatched(pathspecs, (list, flags, pathspec) ->
        git2().git_pathspec_match_tree(list, tree.requireOpenPointer(), flags, pathspec));
  }

  private static List<String> unmatched(List<String> pathspecs, Match match) {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = Native.allocateOutPointer(arena);
      Native.check(git2().git_pathspec_new(out, Native.allocateGitStrarrayOrNull(arena, pathspecs)));
      MemorySegment pathspec = Native.readPointer(out);
      try {
        int flags = git2().GIT_PATHSPEC_FIND_FAILURES() | git2().GIT_PATHSPEC_FAILURES_ONLY();
        Native.check(match.into(out, flags, pathspec));
        MemorySegment list = Native.readPointer(out);
        try {
          return LongStream.range(0, git2().git_pathspec_match_list_failed_entrycount(list))
              .mapToObj(i -> Native.readCStringOrNull(git2().git_pathspec_match_list_failed_entry(list, i)))
              .toList();
        } finally {
          git2().git_pathspec_match_list_free(list);
        }
      } finally {
        git2().git_pathspec_free(pathspec);
      }
    }
  }
}
