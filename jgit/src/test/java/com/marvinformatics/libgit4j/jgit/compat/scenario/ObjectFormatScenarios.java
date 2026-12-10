package com.marvinformatics.libgit4j.jgit.compat.scenario;

import static com.marvinformatics.libgit4j.jgit.compat.scenario.Observe.attempt;

import java.util.Arrays;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;
import org.eclipse.jgit.lib.ObjectFormat;

public final class ObjectFormatScenarios {

  private ObjectFormatScenarios() {}

  public static Map<String, Object> describe(String name) {
    ObjectFormat format = ObjectFormat.valueOf(name);
    Map<String, Object> observed = new LinkedHashMap<>();
    observed.put("key", format.getKey());
    observed.put("numBytes", format.getNumBytes());
    observed.put("stringLength", format.getStringLength());
    observed.put("algorithmIndex", format.getAlgorithmIndex());
    observed.put("digest", format.newMessageDigest().getAlgorithm());
    observed.put("objectDigest", format.newObjectDigest().getAlgorithm());
    observed.put("emptyDigest", HexFormat.of().formatHex(format.newMessageDigest().digest()));
    observed.put("forStringLength", String.valueOf(ObjectFormat.forStringLength(format.getStringLength())));
    observed.put("fromKey", ObjectFormat.fromKey(format.getKey()).name());
    return observed;
  }

  public static Map<String, Object> sha1Ids() {
    Map<String, Object> observed = new LinkedHashMap<>();
    observed.put("zeroId", ObjectFormat.SHA1.zeroId().name());
    observed.put("emptyBlob", ObjectFormat.SHA1.getEmptyBlobId().name());
    observed.put("emptyTree", ObjectFormat.SHA1.getEmptyTreeId().name());
    return observed;
  }

  public static Map<String, Object> statics() {
    Map<String, Object> observed = new LinkedHashMap<>();
    observed.put("values", Arrays.stream(ObjectFormat.values()).map(Enum::name).toList());
    observed.put("fromUpperCase", attempt(() -> ObjectFormat.fromKey("SHA256").name()));
    observed.put("fromUnknown", attempt(() -> ObjectFormat.fromKey("md5")));
    observed.put("fromNull", attempt(() -> ObjectFormat.fromKey(null)));
    observed.put("forLength7", String.valueOf(ObjectFormat.forStringLength(7)));
    return observed;
  }
}
