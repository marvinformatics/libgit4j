package com.marvinformatics.libgit4j.jgit.compat.scenario;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import org.eclipse.jgit.lib.ObjectId;
import org.eclipse.jgit.submodule.SubmoduleStatus;
import org.eclipse.jgit.submodule.SubmoduleStatusType;

public final class SubmoduleScenarios {

  private SubmoduleScenarios() {}

  public static Map<String, Object> status(String indexHex, String headHex) {
    ObjectId index = ObjectId.fromString(indexHex);
    SubmoduleStatus initialized =
        new SubmoduleStatus(SubmoduleStatusType.INITIALIZED, "vendor/lib", index, ObjectId.fromString(headHex));
    SubmoduleStatus missing = new SubmoduleStatus(SubmoduleStatusType.MISSING, "lib/gone", index);
    Map<String, Object> observed = new LinkedHashMap<>();
    observed.put("types", Arrays.stream(SubmoduleStatusType.values()).map(Enum::name).toList());
    observed.put("type", initialized.getType().name());
    observed.put("path", initialized.getPath());
    observed.put("index", initialized.getIndexId().name());
    observed.put("head", initialized.getHeadId().abbreviate(7).name());
    observed.put("missingHead", String.valueOf(missing.getHeadId()));
    observed.put("missingType", missing.getType() + "/" + missing.getPath());
    return observed;
  }
}
