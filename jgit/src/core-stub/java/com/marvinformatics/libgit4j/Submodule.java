package com.marvinformatics.libgit4j;

import java.util.Optional;

public final class Submodule implements AutoCloseable {

  private Submodule() {}

  public String name() {
    throw CoreStub.missing("Submodule.name()");
  }

  public String path() {
    throw CoreStub.missing("Submodule.path()");
  }

  public Optional<String> url() {
    throw CoreStub.missing("Submodule.url()");
  }

  public Optional<Oid> indexId() {
    throw CoreStub.missing("Submodule.indexId()");
  }

  public Optional<Oid> workdirId() {
    throw CoreStub.missing("Submodule.workdirId()");
  }

  public void init(boolean overwrite) {
    throw CoreStub.missing("Submodule.init(boolean)");
  }

  public void update(boolean init, SubmoduleUpdateOptions options) {
    throw CoreStub.missing("Submodule.update(boolean, SubmoduleUpdateOptions)");
  }

  public Repository open() {
    throw CoreStub.missing("Submodule.open()");
  }

  public Repository clone(SubmoduleUpdateOptions options) {
    throw CoreStub.missing("Submodule.clone(SubmoduleUpdateOptions)");
  }

  public void addFinalize() {
    throw CoreStub.missing("Submodule.addFinalize()");
  }

  @Override
  public void close() {}
}
