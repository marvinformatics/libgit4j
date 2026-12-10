package org.eclipse.jgit.util;

import java.io.File;
import java.io.IOException;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Locale;
import java.util.TimeZone;
import org.eclipse.jgit.errors.ConfigInvalidException;
import org.eclipse.jgit.lib.Config;
import org.eclipse.jgit.lib.StoredConfig;
import org.eclipse.jgit.storage.file.FileBasedConfig;

public abstract class SystemReader {

  private static final SystemReader DEFAULT = new Default();

  private static volatile SystemReader instance = DEFAULT;

  public static SystemReader getInstance() {
    return instance;
  }

  public static void setInstance(SystemReader newReader) {
    instance = newReader == null ? DEFAULT : newReader;
  }

  public abstract String getHostname();

  public abstract String getenv(String variable);

  public abstract String getProperty(String key);

  public abstract FileBasedConfig openUserConfig(Config parent, FS fs);

  public abstract FileBasedConfig openSystemConfig(Config parent, FS fs);

  public abstract FileBasedConfig openJGitConfig(Config parent, FS fs);

  public abstract long getCurrentTime();

  public abstract int getTimezone(long when);

  public StoredConfig getUserConfig() throws ConfigInvalidException, IOException {
    return loaded(openUserConfig(getSystemConfig(), FS.DETECTED));
  }

  public StoredConfig getJGitConfig() throws ConfigInvalidException, IOException {
    return loaded(openJGitConfig(null, FS.DETECTED));
  }

  public StoredConfig getSystemConfig() throws ConfigInvalidException, IOException {
    return loaded(openSystemConfig(getJGitConfig(), FS.DETECTED));
  }

  public Instant now() {
    return Instant.ofEpochMilli(getCurrentTime());
  }

  public ZoneOffset getTimeZoneAt(Instant when) {
    return ZoneOffset.ofTotalSeconds(getTimezone(when.toEpochMilli()) * 60);
  }

  public TimeZone getTimeZone() {
    return TimeZone.getDefault();
  }

  public ZoneId getTimeZoneId() {
    return getTimeZone().toZoneId();
  }

  public Locale getLocale() {
    return Locale.getDefault();
  }

  public boolean isWindows() {
    return osName().startsWith("windows");
  }

  public boolean isMacOS() {
    String os = osName();
    return os.equals("mac os x") || os.equals("darwin");
  }

  public boolean isLinux() {
    return osName().startsWith("linux");
  }

  private String osName() {
    String os = getProperty("os.name");
    return os == null ? "" : os.toLowerCase(Locale.ROOT);
  }

  private static StoredConfig loaded(FileBasedConfig config)
      throws ConfigInvalidException, IOException {
    config.load();
    return config;
  }

  public static class Delegate extends SystemReader {

    private final SystemReader delegate;

    public Delegate(SystemReader delegate) {
      this.delegate = delegate;
    }

    @Override
    public String getHostname() {
      return delegate.getHostname();
    }

    @Override
    public String getenv(String variable) {
      return delegate.getenv(variable);
    }

    @Override
    public String getProperty(String key) {
      return delegate.getProperty(key);
    }

    @Override
    public FileBasedConfig openUserConfig(Config parent, FS fs) {
      return delegate.openUserConfig(parent, fs);
    }

    @Override
    public FileBasedConfig openSystemConfig(Config parent, FS fs) {
      return delegate.openSystemConfig(parent, fs);
    }

    @Override
    public FileBasedConfig openJGitConfig(Config parent, FS fs) {
      return delegate.openJGitConfig(parent, fs);
    }

    @Override
    public long getCurrentTime() {
      return delegate.getCurrentTime();
    }

    @Override
    public Instant now() {
      return delegate.now();
    }

    @Override
    public int getTimezone(long when) {
      return delegate.getTimezone(when);
    }

    @Override
    public ZoneOffset getTimeZoneAt(Instant when) {
      return delegate.getTimeZoneAt(when);
    }
  }

  private static final class Default extends SystemReader {

    @Override
    public String getHostname() {
      try {
        return InetAddress.getLocalHost().getCanonicalHostName();
      } catch (UnknownHostException e) {
        return "localhost";
      }
    }

    @Override
    public String getenv(String variable) {
      return System.getenv(variable);
    }

    @Override
    public String getProperty(String key) {
      return System.getProperty(key);
    }

    @Override
    public FileBasedConfig openUserConfig(Config parent, FS fs) {
      return new FileBasedConfig(parent, new File(fs.userHome(), ".gitconfig"), fs);
    }

    @Override
    public FileBasedConfig openSystemConfig(Config parent, FS fs) {
      if (getenv("GIT_CONFIG_NOSYSTEM") != null) {
        return new FileBasedConfig(parent, null, fs);
      }
      return new FileBasedConfig(parent, new File("/etc/gitconfig"), fs);
    }

    @Override
    public FileBasedConfig openJGitConfig(Config parent, FS fs) {
      String xdg = getenv("XDG_CONFIG_HOME");
      File base = xdg == null || xdg.isEmpty() ? new File(fs.userHome(), ".config") : new File(xdg);
      return new FileBasedConfig(parent, new File(new File(base, "jgit"), "config"), fs);
    }

    @Override
    public long getCurrentTime() {
      return System.currentTimeMillis();
    }

    @Override
    public int getTimezone(long when) {
      return TimeZone.getDefault().getOffset(when) / (60 * 1000);
    }
  }
}
