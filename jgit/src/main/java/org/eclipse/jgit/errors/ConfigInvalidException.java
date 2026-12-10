package org.eclipse.jgit.errors;

public class ConfigInvalidException extends Exception {

  private static final long serialVersionUID = 1L;

  public ConfigInvalidException(String message) {
    super(message);
  }

  public ConfigInvalidException(String message, Throwable cause) {
    super(message, cause);
  }
}
