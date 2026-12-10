package com.marvinformatics.libgit4j;

import java.util.List;

public final class Remote implements AutoCloseable {

  private Remote() {}

  public String name() {
    throw CoreStub.missing("Remote.name()");
  }

  public String url() {
    throw CoreStub.missing("Remote.url()");
  }

  public void fetch(List<String> refspecs, FetchOptions options, String reflogMessage) {
    throw CoreStub.missing("Remote.fetch(List, FetchOptions, String)");
  }

  public void push(List<String> refspecs, PushOptions options) {
    throw CoreStub.missing("Remote.push(List, PushOptions)");
  }

  @Override
  public void close() {}
}
