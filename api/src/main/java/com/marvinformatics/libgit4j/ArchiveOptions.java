package com.marvinformatics.libgit4j;

import java.util.List;
import java.util.Objects;

/**
 * Options for {@link Repository#archive}. By default it is
 * {@code git archive <tree-ish>}: a tar of the whole tree, without a prefix.
 */
public final class ArchiveOptions {

  private ArchiveFormat format = ArchiveFormat.TAR;
  private String prefix = "";
  private List<String> paths = List.of();

  /** {@code --format}. */
  public ArchiveOptions format(ArchiveFormat format) {
    this.format = Objects.requireNonNull(format, "format");
    return this;
  }

  /**
   * {@code --prefix=<prefix>}: put before every path; end it with {@code /} for a directory, which
   * then has an entry of its own.
   */
  public ArchiveOptions prefix(String prefix) {
    this.prefix = Objects.requireNonNull(prefix, "prefix");
    return this;
  }

  /**
   * {@code git archive <tree-ish> <path>...}: only these files and directories, given relative to
   * the tree without wildcards, with the directories that lead to them.
   */
  public ArchiveOptions paths(List<String> paths) {
    this.paths = List.copyOf(paths);
    return this;
  }

  ArchiveFormat format() {
    return format;
  }

  String prefix() {
    return prefix;
  }

  List<String> paths() {
    return paths;
  }
}
