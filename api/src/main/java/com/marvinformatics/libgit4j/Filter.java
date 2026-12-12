package com.marvinformatics.libgit4j;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

/**
 * A content filter, git's {@code filter.<name>.clean} and {@code smudge} written in Java, for the
 * files whose gitattributes say {@code filter=<name>}; register it with {@link
 * Libgit4j#registerFilter}. libgit2 runs it on every operation that converts between the work tree
 * and the repository, as git does: add, checkout, clone, status, diff against the work tree and
 * {@code git_blob_filter}. It never runs the external commands of {@code filter.<name>.*} config.
 * LibGit2Sharp {@code Filter}, pygit2 {@code Filter}; git2-rs has none.
 *
 * <p>Filters are process-wide, so one may run on any thread, and on several at once. The streams
 * are valid only during the call and only on the thread that made it: hand them to another thread
 * and it fails with {@link WrongThreadException}; once the call returns, they throw {@link
 * IOException}.
 */
public interface Filter {

  /**
   * Turns the work tree's {@code input} into what is stored in the repository, on {@code git add}.
   *
   * @throws IOException to fail the add, which then throws a {@link GitException} of class {@link
   *     ErrorClass#FILTER} with this exception as its cause
   */
  void clean(FilterSource source, InputStream input, OutputStream output) throws IOException;

  /**
   * Turns the repository's {@code input} into what is written to the work tree, on checkout.
   *
   * @throws IOException to fail the checkout, which then throws a {@link GitException} of class
   *     {@link ErrorClass#FILTER} with this exception as its cause
   */
  void smudge(FilterSource source, InputStream input, OutputStream output) throws IOException;
}
