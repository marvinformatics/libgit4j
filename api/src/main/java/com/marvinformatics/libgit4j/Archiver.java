package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;

import java.io.FilterOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.zip.GZIPOutputStream;

/**
 * Writes a tree as {@code git archive} does, through an {@link ArchiveWriter} for the format. Like
 * git, it reads {@code .gitattributes} from the archived tree alone: a second handle on the
 * repository holds an in-memory index of that tree, and an empty work tree in which each directory
 * is created before its attributes are read, since libgit2 knows a directory only by finding it there.
 * A blob over {@code core.bigFileThreshold} is streamed unfiltered, as git streams it.
 */
final class Archiver {

  enum Kind {
    DIRECTORY,
    FILE,
    EXECUTABLE,
    SYMLINK
  }

  record Entry(String path, Kind kind, Oid id) {}

  interface ArchiveWriter {
    void write(Entry entry, MemorySegment content, boolean streamed) throws IOException;

    void finish() throws IOException;
  }

  interface ChunkConsumer {
    void accept(byte[] chunk, int length) throws IOException;
  }

  private static final long DEFAULT_BIG_FILE_THRESHOLD = 512L * 1024 * 1024;
  private static final int CHUNK = 64 * 1024;
  private static final MemorySegment NO_CONTENT = MemorySegment.ofArray(new byte[0]);

  private final Repository treeView;
  private final Path directories;
  private final ArchiveOptions options;
  private final long bigFileThreshold;

  private Archiver(Repository treeView, Path directories, ArchiveOptions options, long bigFileThreshold) {
    this.treeView = treeView;
    this.directories = directories;
    this.options = options;
    this.bigFileThreshold = bigFileThreshold;
  }

  static void forEachChunk(MemorySegment content, ChunkConsumer consumer) throws IOException {
    byte[] chunk = new byte[(int) Math.min(CHUNK, content.byteSize())];
    for (long offset = 0; offset < content.byteSize(); offset += chunk.length) {
      int length = (int) Math.min(chunk.length, content.byteSize() - offset);
      MemorySegment.copy(content, ValueLayout.JAVA_BYTE, offset, chunk, 0, length);
      consumer.accept(chunk, length);
    }
  }

  static void archive(Repository repository, GitObject treeish, OutputStream out, ArchiveOptions options) {
    Oid commit = null;
    Instant time = Instant.now();
    try (Commit peeled = commitOf(repository, treeish)) {
      if (peeled != null) {
        commit = peeled.id();
        time = peeled.committer().when().toInstant();
      }
    }
    try (Tree tree = treeish.peelToTree()) {
      requireSafeNamesAndEveryPath(tree, options);
      Path directories = createTemporaryDirectory();
      try {
        write(repository, tree, directories, out, options, time, commit);
      } catch (RuntimeException | Error failure) {
        Failures.cleanUpAfter(failure, () -> Directories.removeWhatWasCreated(directories, false));
        throw failure;
      }
      Directories.removeWhatWasCreated(directories, false);
    }
  }

  private static void write(
      Repository repository,
      Tree tree,
      Path directories,
      OutputStream out,
      ArchiveOptions options,
      Instant time,
      Oid commit) {
    try (Repository treeView = treeView(repository, tree, directories)) {
      Archiver archiver = new Archiver(treeView, directories, options, bigFileThreshold(repository));
      List<Entry> entries = archiver.entriesOf(tree);
      switch (options.format()) {
        case TAR -> archiver.writeAll(new TarArchiveWriter(out, time, commit), entries);
        case TGZ -> {
          try (GZIPOutputStream gzip = new GZIPOutputStream(new KeepOpenOutputStream(out))) {
            archiver.writeAll(new TarArchiveWriter(gzip, time, commit), entries);
          }
        }
        case ZIP -> archiver.writeAll(new ZipArchiveWriter(out, time, commit), entries);
      }
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private static long bigFileThreshold(Repository repository) {
    try (Config config = repository.config()) {
      long threshold = config.getLong("core.bigFileThreshold").orElse(DEFAULT_BIG_FILE_THRESHOLD);
      if (threshold < 0) {
        throw new GitException(
            ErrorCode.INVALID,
            ErrorClass.CONFIG,
            "bad numeric config value '" + config.get("core.bigFileThreshold").orElseThrow()
                + "' for 'core.bigfilethreshold': invalid unit",
            false);
      }
      return threshold;
    }
  }

  private static void requireSafeNamesAndEveryPath(Tree tree, ArchiveOptions options) {
    Set<String> matched = new HashSet<>();
    List<String> unsafe = new ArrayList<>();
    tree.walk(
        TreeWalkMode.PRE_ORDER,
        (parent, entry) -> {
          String name = entry.name();
          String path = parent + name;
          if (name.isEmpty() || name.equals(".") || name.equals("..") || name.contains("/") || name.contains("\\")) {
            unsafe.add(path);
            return TreeWalkResult.ABORT;
          }
          for (String wanted : options.paths()) {
            String trimmed = wanted.endsWith("/") ? wanted.substring(0, wanted.length() - 1) : wanted;
            if (path.equals(trimmed) || path.startsWith(trimmed + "/")) {
              matched.add(wanted);
            }
          }
          return TreeWalkResult.OK;
        });
    if (!unsafe.isEmpty()) {
      throw new GitException(
          ErrorCode.INVALID,
          ErrorClass.TREE,
          "Tree entry '" + unsafe.getFirst() + "' is not a safe path component; libgit4j does not archive it",
          false);
    }
    for (String wanted : options.paths()) {
      if (!matched.contains(wanted)) {
        throw new GitException(
            ErrorCode.NOT_FOUND, ErrorClass.INVALID, "pathspec '" + wanted + "' did not match any files", false);
      }
    }
  }

  private static Commit commitOf(Repository repository, GitObject treeish) {
    return switch (treeish.type()) {
      case COMMIT -> treeish.peelToCommit();
      case TAG -> {
        try (Tag tag = repository.findTag(treeish.id());
            GitObject target = tag.peel()) {
          yield target.type() == ObjectType.COMMIT ? target.peelToCommit() : null;
        }
      }
      default -> null;
    };
  }

  private static Path createTemporaryDirectory() {
    try {
      return Files.createTempDirectory("libgit4j-archive");
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private static Repository treeView(Repository repository, Tree tree, Path workTree) {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment out = Native.allocateOutPointer(arena);
      Native.check(git2().git_repository_open_bare(out, arena.allocateFrom(repository.gitDir().toString())));
      Repository view = new Repository(Native.readPointer(out));
      try {
        Native.check(
            git2().git_repository_set_workdir(view.requireOpenPointer(), arena.allocateFrom(workTree.toString()), 0));
        MemorySegment indexOptions = git2().git_index_options$allocate(arena);
        Native.check(git2().git_index_options_init(indexOptions, git2().GIT_INDEX_OPTIONS_VERSION()));
        git2().git_index_options$oid_type(indexOptions, repository.objectFormat().toOidType());
        Native.check(git2().git_index_new_ext(out, indexOptions));
        MemorySegment index = Native.readPointer(out);
        try {
          Native.check(git2().git_index_read_tree(index, tree.requireOpenPointer()));
          Native.check(git2().git_repository_set_index(view.requireOpenPointer(), index));
        } finally {
          git2().git_index_free(index);
        }
        return view;
      } catch (RuntimeException e) {
        view.close();
        throw e;
      }
    }
  }

  private List<Entry> entriesOf(Tree tree) {
    List<Entry> entries = new ArrayList<>();
    String prefix = options.prefix();
    if (prefix.endsWith("/")) {
      entries.add(new Entry(prefix, Kind.DIRECTORY, tree.id()));
    }
    tree.walk(
        TreeWalkMode.PRE_ORDER,
        (parent, entry) -> {
          String path = parent + entry.name();
          boolean directory = entry.mode() == FileMode.TREE || entry.mode() == FileMode.COMMIT;
          if (!selected(path, directory) || exportIgnored(path, directory)) {
            return TreeWalkResult.SKIP;
          }
          Kind kind =
              switch (entry.mode()) {
                case TREE, COMMIT -> Kind.DIRECTORY;
                case BLOB_EXECUTABLE -> Kind.EXECUTABLE;
                case LINK -> Kind.SYMLINK;
                default -> Kind.FILE;
              };
          entries.add(new Entry(prefix + path + (directory ? "/" : ""), kind, entry.id()));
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
        writer.write(entry, NO_CONTENT, false);
        continue;
      }
      try (Blob blob = treeView.findBlob(entry.id())) {
        if (entry.kind() == Kind.SYMLINK) {
          writer.write(entry, MemorySegment.ofArray(blob.content()), false);
        } else if (blob.size() > bigFileThreshold) {
          writer.write(entry, git2().git_blob_rawcontent(blob.requireOpenPointer()).reinterpret(blob.size()), true);
        } else {
          writeFiltered(writer, entry, blob, entry.path().substring(prefix.length()));
        }
      }
    }
    writer.finish();
  }

  private static void writeFiltered(ArchiveWriter writer, Entry entry, Blob blob, String path) throws IOException {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment options = git2().git_blob_filter_options$allocate(arena);
      Native.check(git2().git_blob_filter_options_init(options, git2().GIT_BLOB_FILTER_OPTIONS_VERSION()));
      git2().git_blob_filter_options$flags(options, 0);
      MemorySegment buffer = git2().git_buf$allocate(arena);
      Native.check(git2().git_blob_filter(buffer, blob.requireOpenPointer(), arena.allocateFrom(path), options));
      try {
        writer.write(entry, git2().git_buf$ptr(buffer).reinterpret(git2().git_buf$size(buffer)), false);
      } finally {
        git2().git_buf_dispose(buffer);
      }
    }
  }

  private void createDirectoryIfRepresentable(String path) {
    Path directory = directories;
    try {
      for (String name : path.split("/")) {
        Path component = directories.getFileSystem().getPath(name);
        if (component.getRoot() != null || component.getNameCount() != 1 || !component.toString().equals(name)) {
          return;
        }
        directory = directory.resolve(component);
      }
    } catch (InvalidPathException unrepresentable) {
      return;
    }
    if (!directory.normalize().startsWith(directories)) {
      throw new IllegalStateException(path + " resolves outside " + directories);
    }
    try {
      Files.createDirectories(directory);
    } catch (FileAlreadyExistsException windowsDeviceName) {
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private boolean exportIgnored(String path, boolean directory) {
    if (directory) {
      createDirectoryIfRepresentable(path);
    }
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment options = git2().git_attr_options$allocate(arena);
      Native.check(git2().git_attr_options_init(options, git2().GIT_ATTR_OPTIONS_VERSION()));
      git2().git_attr_options$flags(options, git2().GIT_ATTR_CHECK_INDEX_ONLY());
      MemorySegment value = Native.allocateOutPointer(arena);
      Native.check(
          git2().git_attr_get_ext(
              value,
              treeView.requireOpenPointer(),
              options,
              arena.allocateFrom(path),
              arena.allocateFrom("export-ignore")));
      return git2().git_attr_value(Native.readPointer(value)) == git2().GIT_ATTR_VALUE_TRUE();
    }
  }

  private static final class KeepOpenOutputStream extends FilterOutputStream {

    KeepOpenOutputStream(OutputStream out) {
      super(out);
    }

    @Override
    public void write(byte[] bytes, int offset, int length) throws IOException {
      out.write(bytes, offset, length);
    }

    @Override
    public void close() throws IOException {
      flush();
    }
  }
}
