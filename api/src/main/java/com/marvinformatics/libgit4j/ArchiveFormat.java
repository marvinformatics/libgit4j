package com.marvinformatics.libgit4j;

/** The formats of {@link Repository#archive}, like {@code git archive --format}. */
public enum ArchiveFormat {
  /** {@code --format=tar}: a POSIX tar with git's pax headers. */
  TAR,
  /** {@code --format=tar.gz}: the tar, gzip-compressed. */
  TGZ,
  /** {@code --format=zip}: deflated where that makes an entry smaller, stored otherwise. */
  ZIP
}
