package org.eclipse.jgit.api.errors;

public class NoFilepatternException extends GitAPIException {

  private static final long serialVersionUID = 1L;

  public NoFilepatternException(String message) {
    super(message);
  }

  public NoFilepatternException(String message, Throwable cause) {
    super(message, cause);
  }
}
