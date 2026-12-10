package com.marvinformatics.libgit4j;

import java.util.List;

public final class Index implements AutoCloseable {

  private Index() {}

  public void addAll(List<String> pathspecs) {
    throw CoreStub.missing("Index.addAll(List)");
  }

  public void write() {
    throw CoreStub.missing("Index.write()");
  }

  public Oid writeTree() {
    throw CoreStub.missing("Index.writeTree()");
  }

  public int len() {
    throw CoreStub.missing("Index.len()");
  }

  @Override
  public void close() {}
}
