package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;

import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.GZIPOutputStream;

/** Writes a tree as {@code git archive} does, through an {@link ArchiveWriter} for the format. */
final class Archiver {

  enum Kind {
    DIRECTORY,
    FILE,
    EXECUTABLE,
    SYMLINK
  }

  record Entry(String path, Kind kind, Oid id, byte[] content) {}

  interface ArchiveWriter {
    void write(Entry entry) throws IOException;

    void finish() throws IOException;
  }

  private final Repository repository;
  private final ArchiveOptions options;
  private final Oid commit;

  private Archiver(Repository repository, ArchiveOptions options, Oid commit) {
    this.repository = repository;
    this.options = options;
    this.commit = commit;
  }

  static void archive(Repository repository, GitObject treeish, OutputStream out, ArchiveOptions options) {
    Oid commit = null;
    Instant time = Instant.now();
    if (treeish.type() != ObjectType.TREE) {
      try (Commit peeled = treeish.peelToCommit()) {
        commit = peeled.id();
        time = peeled.committer().when().toInstant();
      }
    }
    Archiver archiver = new Archiver(repository, options, commit);
    try (Tree tree = treeish.peelToTree()) {
      List<Entry> entries = archiver.entriesOf(tree);
      switch (options.format()) {
        case TAR -> archiver.writeAll(new TarArchiveWriter(out, time, commit), entries);
        case TGZ -> {
          GZIPOutputStream gzip = new GZIPOutputStream(out);
          archiver.writeAll(new TarArchiveWriter(gzip, time, commit), entries);
          gzip.finish();
        }
        case ZIP -> archiver.writeAll(new ZipArchiveWriter(out, time, commit), entries);
      }
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private List<Entry> entriesOf(Tree tree) {
    List<Entry> entries = new ArrayList<>();
    String prefix = options.prefix();
    if (prefix.endsWith("/")) {
      entries.add(new Entry(prefix, Kind.DIRECTORY, tree.id(), null));
    }
    tree.walk(
        TreeWalkMode.PRE_ORDER,
        (parent, entry) -> {
          String path = parent + entry.name();
          boolean directory = entry.mode() == FileMode.TREE || entry.mode() == FileMode.COMMIT;
          if (!selected(path, directory) || exportIgnored(directory ? path + "/" : path)) {
            return TreeWalkResult.SKIP;
          }
          Kind kind =
              switch (entry.mode()) {
                case TREE, COMMIT -> Kind.DIRECTORY;
                case BLOB_EXECUTABLE -> Kind.EXECUTABLE;
                case LINK -> Kind.SYMLINK;
                default -> Kind.FILE;
              };
          entries.add(new Entry(prefix + path + (directory ? "/" : ""), kind, entry.id(), null));
          return TreeWalkResult.OK;
        });
    return entries;
  }

  private boolean selected(String path, boolean directory) {
    if (options.paths().isEmpty()) {
      return true;
    }
    for (String wanted : options.paths()) {
      String trimmed = wanted.endsWith("/") ? wanted.substring(0, wanted.length() - 1) : wanted;
      if (path.equals(trimmed) || path.startsWith(trimmed + "/") || directory && trimmed.startsWith(path + "/")) {
        return true;
      }
    }
    return false;
  }

  private void writeAll(ArchiveWriter writer, List<Entry> entries) throws IOException {
    String prefix = options.prefix();
    for (Entry entry : entries) {
      if (entry.kind() == Kind.DIRECTORY) {
        writer.write(entry);
      } else {
        writer.write(
            new Entry(entry.path(), entry.kind(), entry.id(), content(entry, entry.path().substring(prefix.length()))));
      }
    }
    writer.finish();
  }

  private byte[] content(Entry entry, String path) {
    try (Blob blob = repository.findBlob(entry.id())) {
      if (entry.kind() == Kind.SYMLINK) {
        return blob.content();
      }
      try (Arena arena = Arena.ofConfined()) {
        MemorySegment options = git2().git_blob_filter_options$allocate(arena);
        Native.check(git2().git_blob_filter_options_init(options, git2().GIT_BLOB_FILTER_OPTIONS_VERSION()));
        git2().git_blob_filter_options$flags(options, 0);
        if (commit != null) {
          git2().git_blob_filter_options$flags(options, git2().GIT_BLOB_FILTER_ATTRIBUTES_FROM_COMMIT());
          MemorySegment.copy(
              Native.allocateNativeOid(arena, commit),
              0,
              git2().git_blob_filter_options$attr_commit_id(options),
              0,
              git2().git_oid$sizeof());
        }
        MemorySegment buffer = git2().git_buf$allocate(arena);
        Native.check(git2().git_blob_filter(buffer, blob.requireOpenPointer(), arena.allocateFrom(path), options));
        try {
          return git2()
              .git_buf$ptr(buffer)
              .reinterpret(git2().git_buf$size(buffer))
              .toArray(ValueLayout.JAVA_BYTE);
        } finally {
          git2().git_buf_dispose(buffer);
        }
      }
    }
  }

  private boolean exportIgnored(String path) {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment options = git2().git_attr_options$allocate(arena);
      git2().git_attr_options$version(options, git2().GIT_ATTR_OPTIONS_VERSION());
      int flags = git2().GIT_ATTR_CHECK_INDEX_ONLY();
      if (commit != null) {
        flags |= git2().GIT_ATTR_CHECK_INCLUDE_COMMIT();
        MemorySegment.copy(
            Native.allocateNativeOid(arena, commit),
            0,
            git2().git_attr_options$attr_commit_id(options),
            0,
            git2().git_oid$sizeof());
      }
      git2().git_attr_options$flags(options, flags);
      MemorySegment value = Native.allocateOutPointer(arena);
      Native.check(
          git2().git_attr_get_ext(
              value,
              repository.requireOpenPointer(),
              options,
              arena.allocateFrom(path),
              arena.allocateFrom("export-ignore")));
      return git2().git_attr_value(Native.readPointer(value)) == git2().GIT_ATTR_VALUE_TRUE();
    }
  }
}
