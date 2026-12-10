package org.eclipse.jgit.internal.libgit4j;

import java.util.List;
import org.eclipse.jgit.lib.Config;

public final class ConfigAccess {

  public record Line(String section, String subsection, String name, String value) {

    public boolean isHeader() {
      return name == null;
    }
  }

  public interface Accessor {

    List<Line> lines(Config config);

    void replace(Config config, List<Line> lines);
  }

  private static volatile Accessor accessor;

  private ConfigAccess() {}

  public static void install(Accessor installed) {
    if (accessor == null) {
      accessor = installed;
    }
  }

  public static List<Line> lines(Config config) {
    return accessor.lines(config);
  }

  public static void replace(Config config, List<Line> lines) {
    accessor.replace(config, lines);
  }
}
