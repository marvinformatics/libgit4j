package com.marvinformatics.libgit4j.it;

import static com.marvinformatics.libgit4j.it.GitCli.gitWithInput;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Writes a whole history into a repository with one {@code git fast-import}, so a fixture costs one
 * git process instead of several per object. Each method returns the new object's mark, and
 * {@link #run} maps the marks to object ids.
 */
final class FastImport {

  /** A tree entry: its mode, its path and the mark or id of what it holds. */
  record Entry(String mode, String path, String dataref) {

    static Entry file(String mode, String path, int blob) {
      return new Entry(mode, path, ":" + blob);
    }

    static Entry gitlink(String path, String commitId) {
      return new Entry("160000", path, commitId);
    }
  }

  private static final String AUTHOR = "A <a@example.com>";
  private static final String COMMITTER = "C <c@example.com>";

  private final StringBuilder stream = new StringBuilder();
  private int lastMark;

  int blob(String content) {
    stream.append("blob\nmark :").append(++lastMark).append('\n');
    data(content);
    return lastMark;
  }

  int commit(String ref, List<Integer> parents, List<Entry> entries, long time, String message) {
    stream.append("reset ").append(ref).append("\ncommit ").append(ref).append("\nmark :").append(++lastMark);
    stream.append("\nauthor ").append(AUTHOR).append(' ').append(time).append(" +0000\n");
    stream.append("committer ").append(COMMITTER).append(' ').append(time).append(" +0000\n");
    data(message);
    for (int i = 0; i < parents.size(); i++) {
      stream.append(i == 0 ? "from :" : "merge :").append(parents.get(i)).append('\n');
    }
    stream.append("deleteall\n");
    for (Entry entry : entries) {
      stream.append("M ").append(entry.mode()).append(' ').append(entry.dataref()).append(' ').append(entry.path());
      stream.append('\n');
    }
    stream.append('\n');
    return lastMark;
  }

  void reset(String ref, int commit) {
    stream.append("reset ").append(ref).append("\nfrom :").append(commit).append("\n\n");
  }

  Map<Integer, String> run(Path repository, Path marksDirectory) {
    try {
      Path marks = Files.createTempFile(marksDirectory, "marks", "");
      try {
        gitWithInput(repository, stream.toString(), "fast-import", "--quiet", "--export-marks=" + marks);
        Map<Integer, String> ids = new HashMap<>();
        for (String line : Files.readAllLines(marks)) {
          String[] markAndId = line.split(" ");
          ids.put(Integer.parseInt(markAndId[0].substring(1)), markAndId[1]);
        }
        return ids;
      } finally {
        Files.delete(marks);
      }
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private void data(String content) {
    stream.append("data ").append(content.getBytes(StandardCharsets.UTF_8).length).append('\n');
    stream.append(content).append('\n');
  }
}
