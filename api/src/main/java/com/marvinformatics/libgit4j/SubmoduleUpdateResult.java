package com.marvinformatics.libgit4j;

import java.util.List;
import java.util.stream.Collectors;

/**
 * The submodules {@code git submodule update --init} checked out.
 *
 * @param command such as {@code git submodule update --init}
 * @param updates one per submodule updated
 */
public record SubmoduleUpdateResult(String command, List<Update> updates) implements GitResult {

  /** Copies {@code updates}. */
  public SubmoduleUpdateResult {
    updates = List.copyOf(updates);
  }

  /**
   * One submodule the update checked out.
   *
   * @param name its key in {@code .gitmodules}
   * @param path where it is in the working tree
   * @param commit the commit checked out there
   */
  public record Update(String name, String path, Oid commit) {}

  /** {@code Submodule path '<path>': checked out '<id>'} per submodule, as git prints it. */
  @Override
  public String output() {
    return updates.stream()
        .map(update -> "Submodule path '" + update.path() + "': checked out '" + update.commit() + "'")
        .collect(Collectors.joining("\n"));
  }

  @Override
  public String toString() {
    return GitCommandLine.describe(this);
  }
}
