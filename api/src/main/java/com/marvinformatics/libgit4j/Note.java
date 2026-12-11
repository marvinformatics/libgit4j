package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;

import java.lang.foreign.MemorySegment;
import java.util.Objects;

/**
 * A note attached to an object, as {@code git notes show} prints it ({@code git_note}, git2-rs
 * {@code Note}), read into Java so it needs no closing.
 *
 * @param id the note's blob
 * @param message the note's text
 * @param author who wrote the notes commit that added it
 * @param committer who committed it
 */
public record Note(Oid id, String message, Signature author, Signature committer) {

  public Note {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(message, "message");
  }

  static Note fromNative(MemorySegment note) {
    return new Note(
        Native.toOidOrNull(git2().git_note_id(note)),
        Native.readCStringOrNull(git2().git_note_message(note)),
        Signature.fromNative(git2().git_note_author(note)),
        Signature.fromNative(git2().git_note_committer(note)));
  }
}
