package com.marvinformatics.libgit4j.jgit.compat.scenario;

import static com.marvinformatics.libgit4j.jgit.compat.scenario.Observe.attempt;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.StringWriter;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.eclipse.jgit.lib.AbbreviatedObjectId;
import org.eclipse.jgit.lib.ObjectId;

public final class ObjectIdScenarios {

  private ObjectIdScenarios() {}

  public static Map<String, Object> describe(String hex) {
    Map<String, Object> observed = new LinkedHashMap<>();
    observed.put("isId", attempt(() -> ObjectId.isId(hex)));
    observed.put("abbreviatedIsId", attempt(() -> AbbreviatedObjectId.isId(hex)));
    Object parsed = attempt(() -> ObjectId.fromString(hex));
    if (!(parsed instanceof ObjectId id)) {
      observed.put("fromString", parsed);
      return observed;
    }
    observed.put("name", id.name());
    observed.put("getName", id.getName());
    observed.put("toString", id.toString());
    observed.put("staticToString", ObjectId.toString(id));
    observed.put("hashCode", id.hashCode());
    observed.put("firstByte", id.getFirstByte());
    observed.put("byte19", id.getByte(19));
    observed.put("byte20", attempt(() -> id.getByte(20)));
    observed.put("abbreviate7", id.abbreviate(7).name());
    observed.put("abbreviate7String", id.abbreviate(7).toString());
    observed.put("abbreviate0", id.abbreviate(0).name());
    observed.put("abbreviate40Complete", id.abbreviate(40).isComplete());
    observed.put("equalsLowercase", id.equals(ObjectId.fromString(hex.toLowerCase())));
    observed.put("copySame", id.copy() == id);
    observed.put("toObjectIdSame", id.toObjectId() == id);
    observed.put("compareZero", id.compareTo(ObjectId.zeroId()));
    observed.put("startsWithOwnPrefix", id.startsWith(AbbreviatedObjectId.fromString(hex.substring(0, 7))));
    byte[] raw = new byte[20];
    id.copyRawTo(raw, 0);
    observed.put("raw", HexFormat.of().formatHex(raw));
    int[] words = new int[5];
    id.copyRawTo(words, 0);
    observed.put("words", Arrays.toString(words));
    observed.put("fromRawEquals", ObjectId.fromRaw(raw).equals(id));
    observed.put("fromRawWordsEquals", ObjectId.fromRaw(words).equals(id));
    observed.put("fromRawBufferEquals", ObjectId.fromRaw(ByteBuffer.wrap(raw)).equals(id));
    observed.put("compareRaw", id.compareTo(raw, 0));
    observed.put("compareWords", id.compareTo(words, 0));
    observed.put("staticEquals", ObjectId.equals(raw, 0, raw.clone(), 0));
    byte[] ascii = new byte[40];
    id.copyTo(ascii, 0);
    observed.put("asciiCopy", new String(ascii));
    observed.put("fromAscii", ObjectId.fromString(ascii, 0).name());
    StringBuilder builder = new StringBuilder();
    id.copyTo(new char[40], builder);
    observed.put("charCopy", builder.toString());
    observed.put("writerCopy", attempt(() -> writerCopy(id)));
    observed.put("serialRoundTrip", attempt(() -> serialRoundTrip(id).equals(id)));
    AbbreviatedObjectId full = AbbreviatedObjectId.fromObjectId(id);
    observed.put("fullComplete", full.isComplete());
    observed.put("fullToObjectId", full.toObjectId().name());
    observed.put("fullPrefixCompare", full.prefixCompare(id));
    return observed;
  }

  public static Map<String, Object> abbreviated(String hex, String against) {
    Map<String, Object> observed = new LinkedHashMap<>();
    Object parsed = attempt(() -> AbbreviatedObjectId.fromString(hex));
    if (!(parsed instanceof AbbreviatedObjectId abbr)) {
      observed.put("fromString", parsed);
      return observed;
    }
    ObjectId id = ObjectId.fromString(against);
    observed.put("name", abbr.name());
    observed.put("toString", abbr.toString());
    observed.put("length", abbr.length());
    observed.put("complete", abbr.isComplete());
    observed.put("toObjectId", String.valueOf(abbr.toObjectId()));
    observed.put("firstByte", abbr.getFirstByte());
    observed.put("hashCode", abbr.hashCode());
    observed.put("prefixCompare", abbr.prefixCompare(id));
    byte[] raw = new byte[20];
    id.copyRawTo(raw, 0);
    observed.put("prefixCompareRaw", abbr.prefixCompare(raw, 0));
    int[] words = new int[5];
    id.copyRawTo(words, 0);
    observed.put("prefixCompareWords", abbr.prefixCompare(words, 0));
    observed.put("startsWith", id.startsWith(abbr));
    observed.put("equalsReparsed", abbr.equals(AbbreviatedObjectId.fromString(hex)));
    return observed;
  }

  public static Object isIdAndParse(String hex) {
    return ObjectId.isId(hex) + "/" + attempt(() -> ObjectId.fromString(hex).name());
  }

  public static Map<String, Object> statics() {
    Map<String, Object> observed = new LinkedHashMap<>();
    observed.put("zeroId", ObjectId.zeroId().name());
    observed.put("toStringNull", ObjectId.toString(null));
    observed.put("fromWords", new ObjectId(1, 2, 3, -4, 0x7fffffff).name());
    observed.put("isIdNull", attempt(() -> ObjectId.isId(null)));
    observed.put("fromStringNull", attempt(() -> ObjectId.fromString((String) null)));
    observed.put("fromRawShort", attempt(() -> ObjectId.fromRaw(new byte[19])));
    observed.put("fromAsciiShort", attempt(() -> ObjectId.fromString(new byte[39], 0)));
    observed.put("abbreviatedTooLong", attempt(() -> AbbreviatedObjectId.fromString("0".repeat(65))));
    return observed;
  }

  public static List<String> sorted(List<String> hexes) {
    List<ObjectId> ids = new ArrayList<>();
    for (String hex : hexes) {
      ids.add(ObjectId.fromString(hex));
    }
    ids.sort(null);
    return ids.stream().map(ObjectId::name).toList();
  }

  private static String writerCopy(ObjectId id) throws Exception {
    StringWriter writer = new StringWriter();
    id.copyTo(writer);
    ByteArrayOutputStream stream = new ByteArrayOutputStream();
    id.copyTo(stream);
    return writer + "|" + stream;
  }

  private static ObjectId serialRoundTrip(ObjectId id) throws Exception {
    ByteArrayOutputStream bytes = new ByteArrayOutputStream();
    try (ObjectOutputStream out = new ObjectOutputStream(bytes)) {
      out.writeObject(id);
    }
    try (ObjectInputStream in = new ObjectInputStream(new ByteArrayInputStream(bytes.toByteArray()))) {
      return (ObjectId) in.readObject();
    }
  }
}
