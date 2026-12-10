package com.marvinformatics.libgit4j;

import java.util.Optional;

public final class Reference implements AutoCloseable {

  private Reference() {}

  public String name() {
    throw CoreStub.missing("Reference.name()");
  }

  public Optional<Oid> target() {
    throw CoreStub.missing("Reference.target()");
  }

  @Override
  public void close() {}
}
