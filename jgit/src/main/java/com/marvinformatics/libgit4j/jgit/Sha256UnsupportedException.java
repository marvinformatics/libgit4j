package com.marvinformatics.libgit4j.jgit;

public class Sha256UnsupportedException extends UnsupportedOperationException {

  private static final long serialVersionUID = 1L;

  public Sha256UnsupportedException(String method, String id) {
    super(method + " has a 20-byte SHA-1 contract and cannot carry SHA-256 object id " + id);
  }
}
