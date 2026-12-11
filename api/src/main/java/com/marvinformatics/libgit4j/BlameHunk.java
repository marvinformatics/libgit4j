package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;

import java.lang.foreign.MemorySegment;

/**
 * Consecutive lines that one commit last changed, as {@code git blame --porcelain} groups them
 * ({@code git_blame_hunk}, git2-rs {@code BlameHunk}).
 *
 * @param linesInHunk how many lines
 * @param finalCommitId the commit that last changed them; all zeros for lines not committed yet
 * @param finalStartLineNumber the first line's number, from 1, in the blamed version of the file
 * @param finalSignature that commit's author, or {@code null} for lines not committed yet
 * @param finalCommitter that commit's committer, or {@code null} for lines not committed yet
 * @param origCommitId the commit the lines were found in, {@code finalCommitId} unless they came
 *     from another path
 * @param origPath the path the lines had in {@code origCommitId}
 * @param origStartLineNumber the first line's number in {@code origPath}
 * @param origSignature that commit's author, or {@code null}
 * @param origCommitter that commit's committer, or {@code null}
 * @param summary the first line of the commit message, or {@code null}
 * @param boundary whether the lines reach {@link BlameOptions#oldestCommit}, like {@code ^} in
 *     {@code git blame}
 */
public record BlameHunk(
    long linesInHunk,
    Oid finalCommitId,
    long finalStartLineNumber,
    Signature finalSignature,
    Signature finalCommitter,
    Oid origCommitId,
    String origPath,
    long origStartLineNumber,
    Signature origSignature,
    Signature origCommitter,
    String summary,
    boolean boundary) {

  static BlameHunk fromNative(MemorySegment hunk) {
    MemorySegment fields = hunk.reinterpret(git2().git_blame_hunk$sizeof());
    return new BlameHunk(
        git2().git_blame_hunk$lines_in_hunk(fields),
        Native.toOidOrNull(git2().git_blame_hunk$final_commit_id(fields)),
        git2().git_blame_hunk$final_start_line_number(fields),
        signatureOrNull(git2().git_blame_hunk$final_signature(fields)),
        signatureOrNull(git2().git_blame_hunk$final_committer(fields)),
        Native.toOidOrNull(git2().git_blame_hunk$orig_commit_id(fields)),
        Native.readCStringOrNull(git2().git_blame_hunk$orig_path(fields)),
        git2().git_blame_hunk$orig_start_line_number(fields),
        signatureOrNull(git2().git_blame_hunk$orig_signature(fields)),
        signatureOrNull(git2().git_blame_hunk$orig_committer(fields)),
        Native.readCStringOrNull(git2().git_blame_hunk$summary(fields)),
        git2().git_blame_hunk$boundary(fields) != 0);
  }

  private static Signature signatureOrNull(MemorySegment signature) {
    return signature.equals(MemorySegment.NULL) ? null : Signature.fromNative(signature);
  }
}
