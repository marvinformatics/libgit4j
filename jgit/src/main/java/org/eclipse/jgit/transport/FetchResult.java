package org.eclipse.jgit.transport;

public class FetchResult {

  private final URIish uri;

  public FetchResult(URIish uri) {
    this.uri = uri;
  }

  public URIish getURI() {
    return uri;
  }

  public String getMessages() {
    return "";
  }
}
