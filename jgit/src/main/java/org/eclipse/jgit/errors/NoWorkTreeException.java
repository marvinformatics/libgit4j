package org.eclipse.jgit.errors;

public class NoWorkTreeException extends IllegalStateException {

  private static final long serialVersionUID = 1L;

  public NoWorkTreeException() {
    super("Bare Repository has neither a working tree, nor an index");
  }
}
