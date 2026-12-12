package com.marvinformatics.libgit4j;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * {@code git tag}, from {@link Git#tag()}: set it up, then {@link #call()}. It creates a tag unless
 * {@link #delete()} or {@link #list()} says otherwise; a {@link #message} makes it annotated.
 */
public final class TagCommand {

  private final Git git;
  private String name;
  private String message;
  private String target;
  private String pattern;
  private boolean force;
  private boolean delete;
  private boolean list;

  TagCommand(Git git) {
    this.git = git;
  }

  /** {@code <tagname>}, such as {@code v1.0}, without {@code refs/tags/}. */
  public TagCommand name(String name) {
    this.name = Objects.requireNonNull(name, "name");
    return this;
  }

  /** {@code -a -m <message>}: an annotated tag, tagged by the {@link Git}'s committer, with this message. */
  public TagCommand message(String message) {
    this.message = Objects.requireNonNull(message, "message");
    return this;
  }

  /** {@code <commit>}: tags this revision instead of HEAD. */
  public TagCommand target(String revision) {
    this.target = Objects.requireNonNull(revision, "revision");
    return this;
  }

  /** {@code -f}: replaces a tag of the same name. */
  public TagCommand force() {
    force = true;
    return this;
  }

  /** {@code -d}: deletes the {@link #name} tag. */
  public TagCommand delete() {
    delete = true;
    return this;
  }

  /** {@code -l}: lists the tags, all of them or those matching {@link #pattern}. */
  public TagCommand list() {
    list = true;
    return this;
  }

  /** {@code -l <pattern>}: lists only the tags matching this {@code fnmatch} pattern, such as {@code v1.*}. */
  public TagCommand pattern(String pattern) {
    this.pattern = Objects.requireNonNull(pattern, "pattern");
    return this;
  }

  /**
   * Creates, deletes or lists the tags.
   *
   * @throws GitException {@link ErrorCode#INVALID} if the settings contradict each other, such as
   *     {@link #list()} with a {@link #name}, or a create or {@link #delete()} lacks a name; {@link
   *     ErrorCode#EXISTS} if the tag exists and {@link #force()} is not set; {@link
   *     ErrorCode#NOT_FOUND} if the tag to delete or the target does not exist
   */
  public TagResult call() {
    requireConsistent();
    if (list) {
      List<String> tags = new ArrayList<>(git.repo().tagNames(pattern));
      tags.sort(null);
      List<String> arguments = new ArrayList<>(List.of("tag", "-l"));
      Optional.ofNullable(pattern).ifPresent(arguments::add);
      return new TagResult(GitCommandLine.git(arguments), tags, Optional.empty(), false);
    }
    if (delete) {
      Oid was = tagged();
      git.repo().tagDelete(name);
      return new TagResult(GitCommandLine.git(List.of("tag", "-d", name)), List.of(name), Optional.of(was), true);
    }
    return create();
  }

  private TagResult create() {
    Repository repository = git.repo();
    Oid id;
    try (GitObject object = repository.revParse(target == null ? "HEAD" : target)) {
      id = message == null
          ? repository.tagLightweight(name, object.id(), force)
          : repository.tag(name, object.id(), git.authorAndCommitter().get(1), Messages.prettify(message), force);
    }
    List<String> arguments = new ArrayList<>(List.of("tag"));
    if (force) {
      arguments.add("-f");
    }
    if (message != null) {
      arguments.addAll(List.of("-a", "-m", message));
    }
    arguments.add(name);
    Optional.ofNullable(target).ifPresent(arguments::add);
    return new TagResult(GitCommandLine.git(arguments), List.of(name), Optional.of(id), false);
  }

  private Oid tagged() {
    try {
      return git.repo().referenceNameToId("refs/tags/" + name);
    } catch (GitException e) {
      if (e.code() == ErrorCode.NOT_FOUND) {
        throw Git.error(ErrorCode.NOT_FOUND, ErrorClass.TAG, "tag '" + name + "' not found.");
      }
      throw e;
    }
  }

  private void requireConsistent() {
    if (list && delete) {
      throw invalid("-l and -d are incompatible");
    }
    if (list && (name != null || message != null || target != null || force)) {
      throw invalid("-l takes only a pattern, not a name, message, target or -f");
    }
    if (!list && pattern != null) {
      throw invalid("a pattern only applies to -l");
    }
    if (delete && (message != null || target != null || force)) {
      throw invalid("-d takes only a name, not a message, target or -f");
    }
    if (!list && name == null) {
      throw invalid(delete ? "-d needs the name of the tag to delete" : "a tag needs a name");
    }
  }

  private static GitException invalid(String message) {
    return Git.error(ErrorCode.INVALID, ErrorClass.TAG, message);
  }
}
