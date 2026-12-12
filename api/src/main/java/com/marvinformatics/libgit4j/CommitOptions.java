package com.marvinformatics.libgit4j;

import java.util.Objects;

/**
 * Options for {@link Git#commit(String, CommitOptions)}, the same ones {@link CommitCommand}
 * sets. By default it is {@code git commit -m}: it commits the index on top of HEAD, unsigned, and
 * refuses a commit that changes nothing.
 */
public final class CommitOptions {

  private boolean all;
  private boolean signed;
  private boolean signOff;
  private boolean amend;
  private boolean allowEmpty;
  private Signature author;

  /** {@code -a}: first stages every change to tracked files, deletions included; new files stay untracked. */
  public CommitOptions all() {
    all = true;
    return this;
  }

  /** {@code -S}: signs with the {@link Git} context's signer. */
  public CommitOptions signed() {
    signed = true;
    return this;
  }

  /** {@code -s}: adds a {@code Signed-off-by} trailer naming the committer. */
  public CommitOptions signOff() {
    signOff = true;
    return this;
  }

  /**
   * {@code --amend}: replaces HEAD with a commit of the same parents, keeping its author. Refused
   * with {@link ErrorCode#INVALID} during a merge, as git refuses it.
   */
  public CommitOptions amend() {
    amend = true;
    return this;
  }

  /** {@code --allow-empty}: commits even if the tree is HEAD's. */
  public CommitOptions allowEmpty() {
    allowEmpty = true;
    return this;
  }

  /** {@code --author}: the author, as given, time included; the committer stays the context's identity. */
  public CommitOptions author(Signature author) {
    this.author = Objects.requireNonNull(author, "author");
    return this;
  }

  boolean isAll() {
    return all;
  }

  boolean isSigned() {
    return signed;
  }

  boolean isSignOff() {
    return signOff;
  }

  boolean isAmend() {
    return amend;
  }

  boolean isAllowEmpty() {
    return allowEmpty;
  }

  Signature author() {
    return author;
  }
}
