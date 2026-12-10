package org.eclipse.jgit.api;

import org.eclipse.jgit.api.errors.GitAPIException;
import org.eclipse.jgit.api.errors.NoMessageException;
import org.eclipse.jgit.internal.libgit4j.RepositoryAccess;
import org.eclipse.jgit.lib.PersonIdent;
import org.eclipse.jgit.lib.Repository;
import org.eclipse.jgit.revwalk.RevCommit;

public class CommitCommand extends GitCommand<RevCommit> {

  private String message;

  private PersonIdent author;

  private PersonIdent committer;

  private Boolean signCommit;

  protected CommitCommand(Repository repo) {
    super(repo);
  }

  @Override
  public RevCommit call() throws GitAPIException {
    checkCallable();
    if (message == null) {
      throw new NoMessageException("Commit message is not specified");
    }
    if (Boolean.TRUE.equals(signCommit)) {
      throw new UnsupportedOperationException("Signed commits are not supported by libgit4j-jgit");
    }
    RevCommit commit = RepositoryAccess.nativeRepo(repo).commit(message, author, committer);
    setCallable(false);
    return commit;
  }

  public CommitCommand setMessage(String message) {
    checkCallable();
    this.message = message;
    return this;
  }

  public String getMessage() {
    return message;
  }

  public CommitCommand setCommitter(PersonIdent committer) {
    checkCallable();
    this.committer = committer;
    return this;
  }

  public CommitCommand setCommitter(String name, String email) {
    return setCommitter(new PersonIdent(name, email));
  }

  public PersonIdent getCommitter() {
    return committer;
  }

  public CommitCommand setAuthor(PersonIdent author) {
    checkCallable();
    this.author = author;
    return this;
  }

  public CommitCommand setAuthor(String name, String email) {
    return setAuthor(new PersonIdent(name, email));
  }

  public PersonIdent getAuthor() {
    return author;
  }

  public CommitCommand setNoVerify(boolean noVerify) {
    checkCallable();
    return this;
  }

  public CommitCommand setSign(Boolean sign) {
    checkCallable();
    signCommit = sign;
    return this;
  }
}
