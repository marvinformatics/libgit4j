package com.marvinformatics.libgit4j;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

public final class Config implements AutoCloseable {

  private Config() {}

  public static Config openOndisk(Path path) {
    throw CoreStub.missing("Config.openOndisk(Path)");
  }

  public List<ConfigEntry> entries() {
    throw CoreStub.missing("Config.entries()");
  }

  public Optional<String> getString(String name) {
    throw CoreStub.missing("Config.getString(String)");
  }

  public void setStr(String name, String value) {
    throw CoreStub.missing("Config.setStr(String, String)");
  }

  public void setMultivar(String name, String regexp, String value) {
    throw CoreStub.missing("Config.setMultivar(String, String, String)");
  }

  public void removeMultivar(String name, String regexp) {
    throw CoreStub.missing("Config.removeMultivar(String, String)");
  }

  @Override
  public void close() {}
}
