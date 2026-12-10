package org.eclipse.jgit.lib;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import org.eclipse.jgit.internal.libgit4j.ConfigAccess;
import org.eclipse.jgit.internal.libgit4j.ConfigAccess.Line;

public class Config {

  private static final String MISSING_ENTRY = new String();

  static {
    ConfigAccess.install(
        new ConfigAccess.Accessor() {
          @Override
          public List<Line> lines(Config config) {
            synchronized (config.lines) {
              return config.lines.stream()
                  .map(line -> isMissing(line.value()) ? withValue(line, null) : line)
                  .toList();
            }
          }

          @Override
          public void replace(Config config, List<Line> lines) {
            synchronized (config.lines) {
              config.lines.clear();
              for (Line line : lines) {
                config.lines.add(
                    line.isHeader() || line.value() != null ? line : withValue(line, MISSING_ENTRY));
              }
            }
          }
        });
  }

  private final Config baseConfig;

  private final List<Line> lines = new ArrayList<>();

  public Config() {
    this(null);
  }

  public Config(Config defaultConfig) {
    baseConfig = defaultConfig;
  }

  public Config getBaseConfig() {
    return baseConfig;
  }

  public static boolean isMissing(String value) {
    return value == MISSING_ENTRY;
  }

  public int getInt(String section, String name, int defaultValue) {
    return getInt(section, null, name, defaultValue);
  }

  public int getInt(String section, String subsection, String name, int defaultValue) {
    long value = getLong(section, subsection, name, defaultValue);
    if (value < Integer.MIN_VALUE || value > Integer.MAX_VALUE) {
      throw new IllegalArgumentException("Integer value " + section + "." + name + " out of range");
    }
    return (int) value;
  }

  public long getLong(String section, String name, long defaultValue) {
    return getLong(section, null, name, defaultValue);
  }

  public long getLong(String section, String subsection, String name, long defaultValue) {
    String value = getString(section, subsection, name);
    if (value == null) {
      return defaultValue;
    }
    String trimmed = value.trim();
    if (trimmed.isEmpty()) {
      return defaultValue;
    }
    long multiplier =
        switch (Character.toLowerCase(trimmed.charAt(trimmed.length() - 1))) {
          case 'g' -> 1024L * 1024 * 1024;
          case 'm' -> 1024L * 1024;
          case 'k' -> 1024L;
          default -> 1L;
        };
    String digits = multiplier == 1 ? trimmed : trimmed.substring(0, trimmed.length() - 1).trim();
    try {
      return Math.multiplyExact(Long.parseLong(digits), multiplier);
    } catch (NumberFormatException | ArithmeticException e) {
      throw new IllegalArgumentException(
          "Invalid integer value: " + section + "." + name + "=" + value, e);
    }
  }

  public boolean getBoolean(String section, String name, boolean defaultValue) {
    return getBoolean(section, null, name, defaultValue);
  }

  public Boolean getBoolean(String section, String name) {
    return getBoolean(section, null, name);
  }

  public boolean getBoolean(String section, String subsection, String name, boolean defaultValue) {
    Boolean value = getBoolean(section, subsection, name);
    return value != null ? value : defaultValue;
  }

  public Boolean getBoolean(String section, String subsection, String name) {
    String value = getString(section, subsection, name);
    if (value == null) {
      return null;
    }
    if (isMissing(value)) {
      return Boolean.TRUE;
    }
    return switch (value.toLowerCase(Locale.ROOT)) {
      case "yes", "true", "1", "on" -> Boolean.TRUE;
      case "no", "false", "0", "off" -> Boolean.FALSE;
      default ->
          throw new IllegalArgumentException(
              "Invalid boolean value: " + section + "." + name + "=" + value);
    };
  }

  public String getString(String section, String subsection, String name) {
    List<String> own = ownValues(section, subsection, name);
    if (!own.isEmpty()) {
      return own.getLast();
    }
    return baseConfig != null ? baseConfig.getString(section, subsection, name) : null;
  }

  public String[] getStringList(String section, String subsection, String name) {
    List<String> values = new ArrayList<>();
    if (baseConfig != null) {
      values.addAll(Arrays.asList(baseConfig.getStringList(section, subsection, name)));
    }
    values.addAll(ownValues(section, subsection, name));
    return values.toArray(String[]::new);
  }

  public Set<String> getSubsections(String section) {
    Set<String> subsections = new LinkedHashSet<>();
    for (Config config = this; config != null; config = config.baseConfig) {
      for (Line line : config.snapshot()) {
        if (line.section().equalsIgnoreCase(section) && line.subsection() != null) {
          subsections.add(line.subsection());
        }
      }
    }
    return Collections.unmodifiableSet(subsections);
  }

  public Set<String> getSections() {
    Map<String, String> sections = new LinkedHashMap<>();
    for (Config config = this; config != null; config = config.baseConfig) {
      for (Line line : config.snapshot()) {
        sections.putIfAbsent(line.section().toLowerCase(Locale.ROOT), line.section());
      }
    }
    return new CaseFoldingSet(sections);
  }

  public Set<String> getNames(String section) {
    return getNames(section, null);
  }

  public Set<String> getNames(String section, String subsection) {
    Map<String, String> names = new TreeMap<>();
    for (Line line : snapshot()) {
      if (!line.isHeader() && matches(line, section, subsection)) {
        names.putIfAbsent(line.name().toLowerCase(Locale.ROOT), line.name());
      }
    }
    return new CaseFoldingSet(names);
  }

  public void setInt(String section, String subsection, String name, int value) {
    setLong(section, subsection, name, value);
  }

  public void setLong(String section, String subsection, String name, long value) {
    setString(section, subsection, name, Long.toString(value));
  }

  public void setBoolean(String section, String subsection, String name, boolean value) {
    setString(section, subsection, name, value ? "true" : "false");
  }

  public void setString(String section, String subsection, String name, String value) {
    setStringList(section, subsection, name, List.of(value));
  }

  public void unset(String section, String subsection, String name) {
    setStringList(section, subsection, name, List.of());
  }

  public void unsetSection(String section, String subsection) {
    synchronized (lines) {
      lines.removeIf(line -> matches(line, section, subsection));
    }
  }

  public void setStringList(String section, String subsection, String name, List<String> values) {
    synchronized (lines) {
      int insertAt = -1;
      int sectionEnd = -1;
      for (int i = lines.size() - 1; i >= 0; i--) {
        Line line = lines.get(i);
        if (!matches(line, section, subsection)) {
          continue;
        }
        if (sectionEnd < 0) {
          sectionEnd = i + 1;
        }
        if (!line.isHeader() && line.name().equalsIgnoreCase(name)) {
          lines.remove(i);
          sectionEnd--;
          insertAt = i;
        }
      }
      if (values.isEmpty()) {
        return;
      }
      if (insertAt < 0 && sectionEnd >= 0) {
        insertAt = sectionEnd;
      }
      if (insertAt < 0) {
        lines.add(new Line(section, subsection, null, null));
        insertAt = lines.size();
      }
      List<Line> added = new ArrayList<>();
      for (String value : values) {
        added.add(new Line(section, subsection, name, value));
      }
      lines.addAll(insertAt, added);
    }
  }

  protected void clear() {
    synchronized (lines) {
      lines.clear();
    }
  }

  private List<String> ownValues(String section, String subsection, String name) {
    List<String> values = new ArrayList<>();
    for (Line line : snapshot()) {
      if (!line.isHeader()
          && matches(line, section, subsection)
          && line.name().equalsIgnoreCase(name)) {
        values.add(line.value());
      }
    }
    return values;
  }

  private List<Line> snapshot() {
    synchronized (lines) {
      return List.copyOf(lines);
    }
  }

  private static boolean matches(Line line, String section, String subsection) {
    return line.section().equalsIgnoreCase(section)
        && Objects.equals(line.subsection(), subsection);
  }

  private static Line withValue(Line line, String value) {
    return new Line(line.section(), line.subsection(), line.name(), value);
  }
}
