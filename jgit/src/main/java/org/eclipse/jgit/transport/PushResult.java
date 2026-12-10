package org.eclipse.jgit.transport;

public class PushResult {

  private final URIish uri;

  public PushResult(URIish uri) {
    this.uri = uri;
  }

  public URIish getURI() {
    return uri;
  }

  public String getMessages() {
    return "";
  }
}
