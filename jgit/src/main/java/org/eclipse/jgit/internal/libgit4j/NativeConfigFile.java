package org.eclipse.jgit.internal.libgit4j;

import com.marvinformatics.libgit4j.Config;
import com.marvinformatics.libgit4j.ConfigEntry;
import com.marvinformatics.libgit4j.ErrorCode;
import com.marvinformatics.libgit4j.GitException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import org.eclipse.jgit.errors.ConfigInvalidException;
import org.eclipse.jgit.internal.libgit4j.ConfigAccess.Line;

public final class NativeConfigFile {

  private static final String APPEND_ONLY = "a^";
  private static final String ANY_VALUE = ".*";

  private NativeConfigFile() {}

  public static List<Line> read(Path file) throws IOException, ConfigInvalidException {
    if (file == null || !Files.isRegularFile(file)) {
      return List.of();
    }
    try (Config config = Config.openOndisk(file)) {
      List<Line> lines = new ArrayList<>();
      String lastSection = null;
      String lastSubsection = null;
      for (ConfigEntry entry : config.entries()) {
        Line line = parse(entry);
        if (!line.section().equals(lastSection)
            || !Objects.equals(line.subsection(), lastSubsection)) {
          lines.add(new Line(line.section(), line.subsection(), null, null));
          lastSection = line.section();
          lastSubsection = line.subsection();
        }
        lines.add(line);
      }
      return lines;
    } catch (GitException e) {
      throw new ConfigInvalidException("Cannot read " + file + ": " + e.getMessage(), e);
    }
  }

  public static void write(Path file, List<Line> before, List<Line> after) throws IOException {
    Map<String, List<String>> previous = valuesByKey(before);
    Map<String, List<String>> current = valuesByKey(after);
    if (previous.equals(current)) {
      return;
    }
    try (Config config = Config.openOndisk(file)) {
      for (String key : previous.keySet()) {
        if (!current.containsKey(key)) {
          removeAll(config, key);
        }
      }
      for (Map.Entry<String, List<String>> entry : current.entrySet()) {
        if (entry.getValue().equals(previous.get(entry.getKey()))) {
          continue;
        }
        if (previous.containsKey(entry.getKey())) {
          removeAll(config, entry.getKey());
        }
        for (String value : entry.getValue()) {
          config.setMultivar(entry.getKey(), APPEND_ONLY, value);
        }
      }
    } catch (GitException e) {
      throw new IOException("Cannot write " + file + ": " + e.getMessage(), e);
    }
  }

  private static void removeAll(Config config, String key) {
    try {
      config.removeMultivar(key, ANY_VALUE);
    } catch (GitException e) {
      if (e.code() != ErrorCode.NOT_FOUND) {
        throw e;
      }
    }
  }

  private static Map<String, List<String>> valuesByKey(List<Line> lines) {
    Map<String, List<String>> values = new LinkedHashMap<>();
    for (Line line : lines) {
      if (line.isHeader()) {
        continue;
      }
      values
          .computeIfAbsent(key(line), k -> new ArrayList<>())
          .add(line.value() == null ? "true" : line.value());
    }
    return values;
  }

  private static String key(Line line) {
    String section = line.section().toLowerCase(Locale.ROOT);
    String name = line.name().toLowerCase(Locale.ROOT);
    return line.subsection() == null
        ? section + "." + name
        : section + "." + line.subsection() + "." + name;
  }

  private static Line parse(ConfigEntry entry) {
    String key = entry.name();
    int first = key.indexOf('.');
    int last = key.lastIndexOf('.');
    String section = key.substring(0, first);
    String name = key.substring(last + 1);
    String subsection = first == last ? null : key.substring(first + 1, last);
    return new Line(section, subsection, name, entry.value());
  }
}
