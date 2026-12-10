package org.eclipse.jgit.storage.file;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.attribute.FileTime;
import java.util.List;
import java.util.Objects;
import org.eclipse.jgit.errors.ConfigInvalidException;
import org.eclipse.jgit.internal.libgit4j.ConfigAccess;
import org.eclipse.jgit.internal.libgit4j.ConfigAccess.Line;
import org.eclipse.jgit.internal.libgit4j.NativeConfigFile;
import org.eclipse.jgit.lib.Config;
import org.eclipse.jgit.lib.StoredConfig;
import org.eclipse.jgit.util.FS;

public class FileBasedConfig extends StoredConfig {

  private record Snapshot(FileTime modified, long size, Object fileKey) {}

  private final File configFile;

  private List<Line> loaded = List.of();

  private Snapshot snapshot;

  public FileBasedConfig(File cfgLocation, FS fs) {
    this(null, cfgLocation, fs);
  }

  public FileBasedConfig(Config base, File cfgLocation, FS fs) {
    super(base);
    this.configFile = cfgLocation;
  }

  public final File getFile() {
    return configFile;
  }

  @Override
  public void load() throws IOException, ConfigInvalidException {
    snapshot = snapshot();
    loaded = NativeConfigFile.read(configFile == null ? null : configFile.toPath());
    ConfigAccess.replace(this, loaded);
  }

  @Override
  public void save() throws IOException {
    if (configFile == null) {
      throw new IOException("No file backs this configuration");
    }
    List<Line> current = ConfigAccess.lines(this);
    NativeConfigFile.write(configFile.toPath(), loaded, current);
    loaded = current;
    snapshot = snapshot();
  }

  @Override
  public void clear() {
    super.clear();
  }

  public boolean isOutdated() {
    try {
      return !Objects.equals(snapshot(), snapshot);
    } catch (IOException e) {
      return true;
    }
  }

  @Override
  public String toString() {
    return getClass().getSimpleName() + "[" + (configFile == null ? "" : configFile.getPath()) + "]";
  }

  private Snapshot snapshot() throws IOException {
    if (configFile == null || !Files.exists(configFile.toPath())) {
      return null;
    }
    BasicFileAttributes attributes =
        Files.readAttributes(configFile.toPath(), BasicFileAttributes.class);
    return new Snapshot(attributes.lastModifiedTime(), attributes.size(), attributes.fileKey());
  }
}
