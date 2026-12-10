package com.marvinformatics.libgit4j.jgit.compat.scenario;

import java.nio.file.Path;
import org.eclipse.jgit.api.Git;
import org.eclipse.jgit.lib.ObjectId;

public final class IsolationScenarios {

  private IsolationScenarios() {}

  public static String origin() throws Exception {
    Path objectId = Path.of(ObjectId.class.getProtectionDomain().getCodeSource().getLocation().toURI());
    Path git = Path.of(Git.class.getProtectionDomain().getCodeSource().getLocation().toURI());
    return objectId.getFileName() + "|" + git.getFileName();
  }
}
