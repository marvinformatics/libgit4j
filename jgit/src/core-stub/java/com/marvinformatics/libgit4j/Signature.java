package com.marvinformatics.libgit4j;

import java.time.Instant;
import java.time.ZoneOffset;

public final class Signature implements AutoCloseable {

  private Signature() {}

  public static Signature now(String name, String email) {
    throw CoreStub.missing("Signature.now(String, String)");
  }

  public static Signature of(String name, String email, Instant when, ZoneOffset offset) {
    throw CoreStub.missing("Signature.of(String, String, Instant, ZoneOffset)");
  }

  @Override
  public void close() {}
}
