package com.marvinformatics.libgit4j.internal.ffi;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class Symbols {

  static final String FUNCTION = "function";
  static final String STRUCT = "struct";
  static final String CONSTANT = "constant";

  private static final Pattern LINE =
      Pattern.compile("^--include-(\\w+)\\s+(\\S+)\\s*(?:#\\s*(?:header:\\s*)?(.*))?$");
  private static final Pattern LIBGIT2_HEADER = Pattern.compile(".*[/\\\\]include[/\\\\]git2([/\\\\].*|\\.h)$");
  private static final Pattern WRAPPER_HEADER = Pattern.compile(".*[/\\\\]src[/\\\\]jextract[/\\\\]libgit2\\.h$");

  private Symbols() {}

  static Map<String, String> read(Path file) {
    Map<String, String> symbols = new TreeMap<>();
    try {
      for (String line : Files.readAllLines(file)) {
        Matcher matcher = LINE.matcher(line.strip());
        if (matcher.matches()) {
          String comment = matcher.group(3);
          symbols.put(matcher.group(1) + " " + matcher.group(2), comment == null ? "" : comment.strip());
        }
      }
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
    return symbols;
  }

  static Map<String, String> declaredByLibgit2() {
    Map<String, String> declared = new TreeMap<>();
    read(property("libgit2.headerSymbols"))
        .forEach(
            (symbol, header) -> {
              boolean declaredByHand =
                  List.of(FUNCTION, STRUCT).contains(kind(symbol)) && WRAPPER_HEADER.matcher(header).matches();
              if (declaredByHand || LIBGIT2_HEADER.matcher(header).matches()) {
                declared.put(symbol, header.replaceAll(".*[/\\\\]include[/\\\\]", ""));
              }
            });
    return declared;
  }

  static Map<String, String> bound() {
    return read(property("libgit2.includes"));
  }

  static Map<String, String> notBound() {
    return read(property("libgit2.notBound"));
  }

  static String kind(String symbol) {
    return symbol.substring(0, symbol.indexOf(' '));
  }

  static String name(String symbol) {
    return symbol.substring(symbol.indexOf(' ') + 1);
  }

  static String line(String symbol) {
    return "--include-" + kind(symbol) + " " + name(symbol);
  }

  private static Path property(String name) {
    String value = System.getProperty(name);
    if (value == null) {
      throw new IllegalStateException("System property " + name + " is not set; run the tests through Maven");
    }
    return Path.of(value);
  }
}
