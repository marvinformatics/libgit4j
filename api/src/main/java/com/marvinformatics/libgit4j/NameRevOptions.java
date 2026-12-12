package com.marvinformatics.libgit4j;

import java.util.List;

/**
 * Options for {@link Repository#nameRev(Oid, NameRevOptions)}. By default it is {@code git
 * name-rev}: every reference under {@code refs/} may name the commit.
 */
public final class NameRevOptions {

  private boolean tags;
  private List<String> refs = List.of();
  private List<String> exclude = List.of();

  /**
   * {@code --tags}: only tags name the commit, shortened as {@code git name-rev --name-only --tags}
   * prints them, such as {@code v1.0~2}.
   */
  public NameRevOptions tags(boolean tags) {
    this.tags = tags;
    return this;
  }

  /**
   * {@code --refs=<pattern>}, repeated: only references matching one of these globs, such as {@code
   * refs/heads/*} or {@code v*}. A glob may match the whole name or any part after a {@code /}; when
   * one matches only such a part, the names are shortened as far as they stay unambiguous, such as
   * {@code v1.0} instead of {@code tags/v1.0}.
   */
  public NameRevOptions refs(List<String> patterns) {
    this.refs = List.copyOf(patterns);
    return this;
  }

  /** {@code --exclude=<pattern>}, repeated: no reference matching one of these globs. */
  public NameRevOptions exclude(List<String> patterns) {
    this.exclude = List.copyOf(patterns);
    return this;
  }

  boolean tags() {
    return tags;
  }

  List<String> refs() {
    return refs;
  }

  List<String> exclude() {
    return exclude;
  }
}
