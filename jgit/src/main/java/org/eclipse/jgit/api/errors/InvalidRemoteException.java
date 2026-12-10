package org.eclipse.jgit.api.errors;

public class InvalidRemoteException extends GitAPIException {

  private static final long serialVersionUID = 1L;

  public InvalidRemoteException(String msg) {
    super(msg);
  }

  public InvalidRemoteException(String msg, Throwable cause) {
    super(msg, cause);
  }
}
