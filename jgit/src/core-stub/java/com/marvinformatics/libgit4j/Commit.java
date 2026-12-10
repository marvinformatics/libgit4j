package com.marvinformatics.libgit4j;

public final class Commit implements AutoCloseable {

  private Commit() {}

  public Oid id() {
    throw CoreStub.missing("Commit.id()");
  }

  public String message() {
    throw CoreStub.missing("Commit.message()");
  }

  @Override
  public void close() {}
}
