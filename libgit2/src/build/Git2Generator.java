import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

public final class Git2Generator {

  private static final String PACKAGE = "com.marvinformatics.libgit4j.internal.ffi";
  private static final List<String> OS_FAMILIES = List.of("linux", "macos", "windows");
  private static final Pattern METHOD =
      Pattern.compile("^    public static (?:final )?(.+?) ([A-Za-z_][A-Za-z0-9_]*)\\((.*)\\) \\{.*");
  private static final Pattern NESTED_CLASS = Pattern.compile("^    public static class ([A-Za-z_][A-Za-z0-9_]*) \\{");
  private static final Pattern NESTED_APPLY = Pattern.compile("^        public (.+?) apply\\((.*)\\) \\{");
  private static final Pattern FUNCTION_APPLY = Pattern.compile("^        (.+?) apply\\((.*)\\);");
  private static final Pattern FIELD_CALLBACK_CLASS =
      Pattern.compile("^    public final static class ([A-Za-z_][A-Za-z0-9_]*) \\{");
  private static final Pattern FIELD_CALLBACK_METHOD =
      Pattern.compile("^        public static (.+?) ([A-Za-z_][A-Za-z0-9_]*)\\((.*)\\) \\{");
  private static final Pattern FIELD_CALLBACK_APPLY = Pattern.compile("^            (\\S.*?) apply\\((.*)\\);");
  private static final Pattern FUNCTION_INTERFACE = Pattern.compile("^\\s+public interface Function \\{");
  private static final Pattern FIELD_C_SIGNATURE =
      Pattern.compile("^     \\* .*?\\(\\*([A-Za-z_][A-Za-z0-9_]*)\\)\\((.*)\\)$");
  private static final Map<Pattern, String> PLATFORM_WIDTH_TYPES =
      Map.of(Pattern.compile("(?:const\\s+)?mode_t(?:\\s+[A-Za-z_][A-Za-z0-9_]*)?"), "int");
  private static final Predicate<String> ALIAS =
      Pattern.compile("^public (?:final )?class \\w+ extends \\w+ \\{").asMatchPredicate();
  private static final String IMPORTS =
      """
      import java.lang.foreign.*;
      import java.lang.invoke.*;
      import java.util.function.*;

      import static java.lang.foreign.ValueLayout.*;
      """;

  private static final List<String> INTEGER_WIDTHS = List.of("byte", "short", "int", "long");

  record Param(String type, String name, String nativeType) {

    Param(String type, String name) {
      this(type, name, type);
    }
  }

  record Member(String owner, String method, String returnType, List<Param> params, boolean variadic) {

    String facadeName() {
      return owner.equals("git2_h") ? method : owner + "$" + method;
    }

    String widthErasedKey() {
      return facadeName()
          + params.stream().map(p -> INTEGER_WIDTHS.contains(p.type) ? "integer" : p.type).toList();
    }

    Member widenedTo(List<Param> facadeParams) {
      List<Param> widened = new ArrayList<>();
      for (int i = 0; i < params.size(); i++) {
        Param own = params.get(i);
        String facadeType = facadeParams.get(i).type;
        widened.add(
            isWider(facadeType, own.type) ? new Param(facadeType, own.name, own.nativeType) : own);
      }
      return new Member(owner, method, returnType, widened, variadic);
    }

    String key() {
      return facadeName() + params.stream().map(Param::type).toList();
    }

    Member withParamsOf(Member callback) {
      Map<String, Param> widened = new HashMap<>();
      callback.params.stream().filter(p -> !p.type.equals(p.nativeType)).forEach(p -> widened.put(p.name, p));
      List<Param> own =
          params.stream()
              .map(p -> widened.containsKey(p.name) ? new Param(widened.get(p.name).type, p.name, p.type) : p)
              .toList();
      return new Member(owner, method, returnType, own, variadic);
    }
  }

  record Bindings(String os, Map<String, Member> members, Map<String, Member> callbacks) {}

  public static void main(String[] args) throws IOException {
    if (args.length != 3) {
      throw new IllegalArgumentException(
          "usage: java Git2Generator.java <dir with <os>/com/marvinformatics/libgit4j/internal/ffi/<os>/*.java>"
              + " <includes.txt> <output dir>");
    }
    Path root = Path.of(args[0]);
    AllowList allowList = AllowList.read(Path.of(args[1]));
    Path output = Path.of(args[2]);

    List<Bindings> families = new ArrayList<>();
    for (String os : OS_FAMILIES) {
      Path dir = root.resolve(os).resolve(PACKAGE.replace('.', '/')).resolve(os);
      if (Files.isDirectory(dir)) {
        families.add(parse(os, dir));
      }
    }
    if (families.isEmpty()) {
      throw new IllegalStateException("No jextract output under " + root);
    }
    widenIntegersThatDifferBetweenFamilies(families);

    List<String> problems = new ArrayList<>();
    Bindings reference = families.getFirst();
    for (Bindings family : families) {
      for (String function : allowList.functions) {
        if (family.members.values().stream().noneMatch(m -> m.facadeName().equals(function))) {
          problems.add("function " + function + " is allow-listed but has no binding on " + family.os);
        }
      }
      for (String struct : allowList.structs) {
        if (family.members.values().stream().noneMatch(m -> m.owner.equals(struct))) {
          problems.add("struct " + struct + " is allow-listed but has no binding on " + family.os);
        }
      }
      if (family == reference) {
        continue;
      }
      compare(reference, family, problems);
      compare(family, reference, problems);
    }
    if (!problems.isEmpty()) {
      problems.forEach(System.err::println);
      throw new IllegalStateException(problems.size() + " binding problems; see above");
    }

    Path facadeDir = output.resolve(PACKAGE.replace('.', '/'));
    Files.createDirectories(facadeDir);
    Files.writeString(facadeDir.resolve("Git2.java"), facade(reference));
    Files.writeString(facadeDir.resolve("Git2Callbacks.java"), callbacks(reference));
    for (Bindings family : families) {
      Path implDir = facadeDir.resolve(family.os);
      Files.createDirectories(implDir);
      Files.writeString(implDir.resolve("Git2Impl.java"), implementation(family));
    }
  }

  private static void widenIntegersThatDifferBetweenFamilies(List<Bindings> families) {
    Map<String, List<Param>> facadeParams = new HashMap<>();
    for (Bindings family : families) {
      family.members.values().forEach(member -> widenInto(facadeParams, member.widthErasedKey(), member));
      family.callbacks.forEach((name, apply) -> widenInto(facadeParams, "callback " + name, apply));
    }
    for (Bindings family : families) {
      List<Member> widened =
          family.members.values().stream().map(m -> m.widenedTo(facadeParams.get(m.widthErasedKey()))).toList();
      family.members.clear();
      widened.forEach(member -> add(family.members, member));
      family.callbacks.replaceAll((name, apply) -> apply.widenedTo(facadeParams.get("callback " + name)));
    }
  }

  private static void widenInto(Map<String, List<Param>> facadeParams, String key, Member member) {
    List<Param> seen = facadeParams.get(key);
    if (seen == null || seen.size() != member.params.size()) {
      facadeParams.putIfAbsent(key, member.params);
      return;
    }
    List<Param> widest = new ArrayList<>(seen);
    for (int i = 0; i < widest.size(); i++) {
      if (isWider(member.params.get(i).type, widest.get(i).type)) {
        widest.set(i, member.params.get(i));
      }
    }
    facadeParams.put(key, widest);
  }

  private static boolean isWider(String type, String than) {
    return INTEGER_WIDTHS.contains(type)
        && INTEGER_WIDTHS.contains(than)
        && INTEGER_WIDTHS.indexOf(type) > INTEGER_WIDTHS.indexOf(than);
  }

  private static void compare(Bindings expected, Bindings actual, List<String> problems) {
    expected.members.forEach(
        (key, member) -> {
          Member other = actual.members.get(key);
          if (other == null) {
            problems.add(member.facadeName() + " is bound on " + expected.os + " but missing on " + actual.os);
          } else if (!other.returnType.equals(member.returnType)) {
            problems.add(
                member.facadeName() + " returns " + member.returnType + " on " + expected.os + " but "
                    + other.returnType + " on " + actual.os);
          }
        });
    expected.callbacks.forEach(
        (name, apply) -> {
          Member other = actual.callbacks.get(name);
          if (other == null || !other.key().equals(apply.key()) || !other.returnType.equals(apply.returnType)) {
            problems.add("callback " + name + " differs between " + expected.os + " and " + actual.os);
          }
        });
  }

  private static Bindings parse(String os, Path dir) throws IOException {
    Map<String, Member> members = new TreeMap<>();
    Map<String, Member> callbacks = new TreeMap<>();
    try (Stream<Path> files = Files.list(dir)) {
      for (Path file : files.filter(f -> f.toString().endsWith(".java")).sorted().toList()) {
        String className = file.getFileName().toString().replace(".java", "");
        if (className.contains("$") || className.equals("Git2Impl")) {
          continue;
        }
        String owner = className.startsWith("git2_h") ? "git2_h" : className;
        List<String> lines = Files.readAllLines(file);
        int before = members.size() + callbacks.size();
        int callbacksBefore = callbacks.size();
        parseClass(owner, lines, members, callbacks);
        long functionTypes = lines.stream().filter(FUNCTION_INTERFACE.asMatchPredicate()).count();
        if (callbacks.size() - callbacksBefore != functionTypes) {
          throw new IllegalStateException(
              file + " declares " + functionTypes + " function types but yields "
                  + (callbacks.size() - callbacksBefore) + " callbacks; update Git2Generator");
        }
        boolean alias = !owner.equals("git2_h") && lines.stream().anyMatch(ALIAS);
        if (members.size() + callbacks.size() == before && !alias) {
          throw new IllegalStateException(
              file + " yields no members; the jextract output format changed, update Git2Generator");
        }
      }
    }
    return new Bindings(os, members, callbacks);
  }

  private static void parseClass(
      String owner, List<String> lines, Map<String, Member> members, Map<String, Member> callbacks) {
    String nested = null;
    String field = null;
    String signatureField = null;
    List<String> signatureParams = List.of();
    Optional<List<String>> fieldCSignature = Optional.empty();
    Member fieldCallback = null;
    List<Member> fieldMembers = new ArrayList<>();
    for (String line : lines) {
      Matcher method = METHOD.matcher(line);
      if (method.matches() && !method.group(2).contains("$")) {
        add(members, new Member(owner, method.group(2), method.group(1), params(method.group(3)), false));
        continue;
      }
      Matcher signature = FIELD_C_SIGNATURE.matcher(line);
      if (field == null && signature.matches()) {
        signatureField = signature.group(1);
        signatureParams = cParams(signature.group(2));
        continue;
      }
      Matcher fieldClass = FIELD_CALLBACK_CLASS.matcher(line);
      if (fieldClass.matches() && !owner.equals("git2_h")) {
        field = fieldClass.group(1);
        fieldCSignature = field.equals(signatureField) ? Optional.of(signatureParams) : Optional.empty();
        continue;
      }
      if (field != null) {
        String qualified = owner + "$" + field;
        Matcher fieldMethod = FIELD_CALLBACK_METHOD.matcher(line);
        Matcher fieldApply = FIELD_CALLBACK_APPLY.matcher(line);
        if (fieldMethod.matches()) {
          String fieldName = field;
          List<Param> params =
              params(fieldMethod.group(3)).stream()
                  .map(p -> p.type.equals(fieldName + ".Function") ? new Param(qualified + ".Function", p.name) : p)
                  .toList();
          fieldMembers.add(new Member(owner, field + "$" + fieldMethod.group(2), fieldMethod.group(1), params, false));
        } else if (fieldApply.matches()) {
          List<Param> params = atPlatformWidth(qualified, params(fieldApply.group(2)), fieldCSignature);
          fieldCallback = new Member(owner, "apply", fieldApply.group(1), params, false);
        } else if (line.equals("    }")) {
          if (fieldCallback != null) {
            callbacks.put(qualified, fieldCallback);
            Member callback = fieldCallback;
            fieldMembers.forEach(member -> add(members, member.withParamsOf(callback)));
          }
          field = null;
          fieldCallback = null;
          fieldMembers.clear();
        }
        continue;
      }
      Matcher nestedClass = NESTED_CLASS.matcher(line);
      if (nestedClass.matches()) {
        nested = nestedClass.group(1);
        continue;
      }
      if (line.equals("    public interface Function {")) {
        nested = "Function";
        continue;
      }
      if (line.equals("    }")) {
        nested = null;
        continue;
      }
      Matcher apply = NESTED_APPLY.matcher(line);
      if (nested != null && !nested.equals("Function") && owner.equals("git2_h") && apply.matches()) {
        List<Param> fixed = params(apply.group(2)).stream().filter(p -> !p.type.endsWith("...")).toList();
        add(members, new Member(owner, nested, apply.group(1), fixed, true));
        continue;
      }
      Matcher function = FUNCTION_APPLY.matcher(line);
      if ("Function".equals(nested) && function.matches()) {
        Member callback = new Member(owner, "apply", function.group(1), params(function.group(2)), false);
        callbacks.put(owner, callback);
      }
    }
  }

  private static List<Param> atPlatformWidth(String callback, List<Param> params, Optional<List<String>> cSignature) {
    if (cSignature.isEmpty()) {
      return params;
    }
    List<String> cParams = cSignature.get();
    if (cParams.size() != params.size()) {
      throw new IllegalStateException(
          callback + " has " + cParams.size() + " parameters in its C signature but " + params.size()
              + " in Java; the jextract output format changed, update Git2Generator");
    }
    List<Param> widened = new ArrayList<>(params);
    for (int i = 0; i < params.size(); i++) {
      Param param = params.get(i);
      for (Map.Entry<Pattern, String> platformWidth : PLATFORM_WIDTH_TYPES.entrySet()) {
        if (platformWidth.getKey().matcher(cParams.get(i)).matches() && isWider(platformWidth.getValue(), param.type)) {
          widened.set(i, new Param(platformWidth.getValue(), param.name, param.type));
        }
      }
    }
    return widened;
  }

  private static List<String> cParams(String list) {
    List<String> params = new ArrayList<>();
    if (list.isBlank() || list.strip().equals("void")) {
      return params;
    }
    int depth = 0;
    int start = 0;
    for (int i = 0; i <= list.length(); i++) {
      char c = i == list.length() ? ',' : list.charAt(i);
      if (c == '(') {
        depth++;
      } else if (c == ')') {
        depth--;
      } else if (c == ',' && depth == 0) {
        params.add(list.substring(start, i).trim());
        start = i + 1;
      }
    }
    return params;
  }

  private static void add(Map<String, Member> members, Member member) {
    Member existing = members.putIfAbsent(member.key(), member);
    if (existing != null) {
      throw new IllegalStateException(
          "two bindings map to " + member.key() + ": " + existing + " and " + member + "; update Git2Generator");
    }
  }

  private static List<Param> params(String list) {
    List<Param> params = new ArrayList<>();
    if (list.isBlank()) {
      return params;
    }
    int depth = 0;
    int start = 0;
    for (int i = 0; i <= list.length(); i++) {
      char c = i == list.length() ? ',' : list.charAt(i);
      if (c == '<') {
        depth++;
      } else if (c == '>') {
        depth--;
      } else if (c == ',' && depth == 0) {
        String param = list.substring(start, i).trim();
        int space = param.lastIndexOf(' ');
        params.add(new Param(param.substring(0, space).trim(), param.substring(space + 1)));
        start = i + 1;
      }
    }
    return params;
  }

  private static String facade(Bindings reference) {
    StringBuilder out = new StringBuilder();
    out.append("package ").append(PACKAGE).append(";\n\n").append(IMPORTS);
    out.append(
        """

        /**
         * Every libgit2 function, constant, struct accessor and callback allocator, the same on every OS
         * family. Generated by {@code Git2Generator}; obtain the current OS's implementation from {@link
         * Git2Loader#git2()}.
         */
        public interface Git2 {
        """);
    for (Member member : reference.members.values()) {
      out.append("\n  ").append(member.returnType).append(' ').append(member.facadeName()).append('(');
      out.append(declare(member.params));
      if (member.variadic) {
        out.append(member.params.isEmpty() ? "" : ", ").append("MemoryLayout[] variadicLayouts, Object... variadicArgs");
      }
      out.append(");\n");
    }
    return out.append("}\n").toString();
  }

  private static String callbacks(Bindings reference) {
    StringBuilder out = new StringBuilder();
    out.append("package ").append(PACKAGE).append(";\n\n").append(IMPORTS);
    out.append("\n/** The libgit2 callback types, the same on every OS family. Generated by {@code Git2Generator}. */\n");
    out.append("public final class Git2Callbacks {\n");
    reference.callbacks.forEach(
        (name, apply) -> {
          out.append("\n  @FunctionalInterface\n  public interface ").append(name).append(" {\n    ");
          out.append(apply.returnType).append(" apply(").append(declare(apply.params)).append(");\n  }\n");
        });
    return out.append("\n  private Git2Callbacks() {}\n}\n").toString();
  }

  private static String implementation(Bindings family) {
    StringBuilder out = new StringBuilder();
    out.append("package ").append(PACKAGE).append('.').append(family.os).append(";\n\n").append(IMPORTS);
    out.append("\nimport ").append(PACKAGE).append(".Git2;\n");
    out.append("import ").append(PACKAGE).append(".Git2Callbacks;\n\n");
    out.append("/** {@link Git2} on ").append(family.os).append(", delegating to its jextract output. Generated. */\n");
    out.append("public final class Git2Impl implements Git2 {\n");
    for (Member member : family.members.values()) {
      out.append("\n  @Override\n  public ").append(member.returnType).append(' ').append(member.facadeName()).append('(');
      out.append(declare(member.params));
      if (member.variadic) {
        out.append(member.params.isEmpty() ? "" : ", ").append("MemoryLayout[] variadicLayouts, Object... variadicArgs");
      }
      out.append(") {\n    ");
      if (!member.returnType.equals("void")) {
        out.append("return ");
      }
      if (member.variadic) {
        out.append(member.owner).append('.').append(member.method).append(".makeInvoker(variadicLayouts).apply(");
        out.append(arguments(member.params));
        out.append(member.params.isEmpty() ? "" : ", ").append("variadicArgs");
      } else {
        out.append(member.owner).append('.').append(member.method.replace('$', '.')).append('(');
        out.append(arguments(member.params));
      }
      out.append(");\n  }\n");
    }
    return out.append("}\n").toString();
  }

  private static String declare(List<Param> params) {
    return String.join(
        ", ",
        params.stream()
            .map(p -> callbackType(p.type).map(t -> "Git2Callbacks." + t).orElse(p.type) + " " + p.name)
            .toList());
  }

  private static String arguments(List<Param> params) {
    return String.join(
        ", ",
        params.stream()
            .map(
                p ->
                    callbackType(p.type)
                        .map(t -> p.name + "::apply")
                        .orElse(p.type.equals(p.nativeType) ? p.name : "(" + p.nativeType + ") " + p.name))
            .toList());
  }

  private static Optional<String> callbackType(String type) {
    return type.endsWith(".Function")
        ? Optional.of(type.substring(0, type.length() - ".Function".length()))
        : Optional.empty();
  }

  record AllowList(TreeSet<String> functions, TreeSet<String> structs) {

    static AllowList read(Path argfile) {
      TreeSet<String> functions = new TreeSet<>();
      TreeSet<String> structs = new TreeSet<>();
      try {
        for (String line : Files.readAllLines(argfile)) {
          String[] parts = line.trim().split("\\s+");
          if (parts.length >= 2 && parts[0].equals("--include-function")) {
            functions.add(parts[1]);
          } else if (parts.length >= 2 && parts[0].equals("--include-struct")) {
            structs.add(parts[1]);
          }
        }
      } catch (IOException e) {
        throw new UncheckedIOException(e);
      }
      return new AllowList(functions, structs);
    }
  }

  private Git2Generator() {}
}
