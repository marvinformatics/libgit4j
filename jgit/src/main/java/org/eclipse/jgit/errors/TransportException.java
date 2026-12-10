package org.eclipse.jgit.errors;

import java.io.IOException;
import org.eclipse.jgit.transport.URIish;

public class TransportException extends IOException {

  private static final long serialVersionUID = 1L;

  public TransportException(URIish uri, String s) {
    super(uri.setPass(null) + ": " + s);
  }

  public TransportException(URIish uri, String s, Throwable cause) {
    this(uri.setPass(null) + ": " + s, cause);
  }

  public TransportException(String s) {
    super(s);
  }

  public TransportException(String s, Throwable cause) {
    super(s);
    initCause(cause);
  }
}
