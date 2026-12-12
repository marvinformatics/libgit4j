package com.marvinformatics.libgit4j;

import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** The git command lines and text a {@link GitResult} shows: quoted for a POSIX shell, URLs redacted. */
final class GitCommandLine {

  private static final Pattern SAFE_FOR_SHELL = Pattern.compile("[A-Za-z0-9+,\\-./:=@_^]+");

  private GitCommandLine() {}

  /**
   * {@code git} and {@code arguments}, each quoted only if a POSIX shell needs it, as git quotes
   * them, and URLs without their passwords or tokens.
   */
  static String git(List<String> arguments) {
    return Stream.concat(Stream.of("git"), arguments.stream())
        .map(argument -> quote(Urls.redact(argument)))
        .collect(Collectors.joining(" "));
  }

  static String quote(String text) {
    if (SAFE_FOR_SHELL.matcher(text).matches()) {
      return text;
    }
    return "'" + text.replace("'", "'\\''").replace("!", "'\\!'") + "'";
  }

  /** {@code url} without its user info's password or token. */
  static String url(String url) {
    return Urls.redact(url);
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

  /** {@code $ <command>}, then the output on the lines below it if there is any. */
  static String describe(GitResult result) {
    return "$ " + result.command() + (result.output().isEmpty() ? "" : "\n" + result.output());
  }
}
