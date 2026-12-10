package org.eclipse.jgit.errors;

import java.io.File;

public class RepositoryNotFoundException extends TransportException {

  private static final long serialVersionUID = 1L;

  public RepositoryNotFoundException(File location) {
    this(location.getPath());
  }

  public RepositoryNotFoundException(File location, Throwable why) {
    this(location.getPath(), why);
  }

  public RepositoryNotFoundException(String location) {
    super("repository not found: " + location);
  }

  public RepositoryNotFoundException(String location, Throwable why) {
    super("repository not found: " + location, why);
  }
}
