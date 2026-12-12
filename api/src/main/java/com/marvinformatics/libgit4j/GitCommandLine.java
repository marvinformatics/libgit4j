package com.marvinformatics.libgit4j;

import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * The git command lines and text a {@link GitResult} shows: each argument quoted only if a POSIX
 * shell needs it, as git quotes them, arguments that are URLs without their passwords or tokens,
 * other arguments such as commit messages as written, and {@code describe}
 * as {@code $ <command>} with any output below.
 */
final class GitCommandLine {

  private static final Pattern SAFE_FOR_SHELL = Pattern.compile("[A-Za-z0-9+,\\-./:=@_^]+");
  private static final Pattern URL = Pattern.compile("[A-Za-z][A-Za-z0-9+.\\-]*://\\S*");

  private GitCommandLine() {}

  static String git(List<String> arguments) {
    return Stream.concat(Stream.of("git"), arguments.stream())
        .map(argument -> quote(URL.matcher(argument).matches() ? Urls.redact(argument) : argument))
        .collect(Collectors.joining(" "));
  }

  static String quote(String text) {
    if (SAFE_FOR_SHELL.matcher(text).matches()) {
      return text;
    }
    return "'" + text.replace("'", "'\\''").replace("!", "'\\!'") + "'";
  }

  static String shortId(Oid id) {
    return id.toString().substring(0, 7);
  }

  static String shortName(String reference) {
    for (String prefix : List.of("refs/heads/", "refs/remotes/", "refs/tags/")) {
      if (reference.startsWith(prefix)) {
        return reference.substring(prefix.length());
      }
    }
    return reference;
  }

  static String describe(GitResult result) {
    return "$ " + result.command() + (result.output().isEmpty() ? "" : "\n" + result.output());
  }
}
