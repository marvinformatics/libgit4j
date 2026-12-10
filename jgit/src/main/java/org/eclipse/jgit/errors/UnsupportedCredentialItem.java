package org.eclipse.jgit.errors;

import org.eclipse.jgit.transport.URIish;

public class UnsupportedCredentialItem extends RuntimeException {

  private static final long serialVersionUID = 1L;

  public UnsupportedCredentialItem(URIish uri, String message) {
    super(uri.setPass(null) + ": " + message);
  }
}
