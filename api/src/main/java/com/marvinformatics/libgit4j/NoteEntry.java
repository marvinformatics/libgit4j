package com.marvinformatics.libgit4j;

/**
 * One line of {@code git notes list}: a note's blob and the object it annotates (git2-rs {@code
 * Notes} items).
 *
 * @param noteId the note's blob, see {@link Note#id()}
 * @param annotatedId the object the note is attached to
 */
public record NoteEntry(Oid noteId, Oid annotatedId) {}
