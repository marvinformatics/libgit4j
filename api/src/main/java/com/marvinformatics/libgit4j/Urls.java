package com.marvinformatics.libgit4j;

import java.util.Locale;
import java.util.regex.Pattern;

/** Redacts remote URLs and reads their origin, failing closed when a URL is ambiguous. */
final class Urls {

  private static final String SCHEME_END = "://";
  private static final String AUTHORITY_END = "/?#";
  private static final Pattern WINDOWS_DRIVE = Pattern.compile("^[A-Za-z]:[\\\\/].*");

  private Urls() {}

  static String redact(String url) {
    int scheme = url == null ? -1 : url.indexOf(SCHEME_END);
    if (scheme < 0) {
      return url;
    }
    int start = scheme + SCHEME_END.length();
    int at = url.lastIndexOf('@');
    if (at < start) {
      return url;
    }
    String userInfo = url.substring(start, at);
    int colon = userInfo.indexOf(':');
    String user = colon < 0 ? "" : userInfo.substring(0, colon);
    boolean keepUser = !user.isEmpty() && user.chars().noneMatch(c -> AUTHORITY_END.indexOf(c) >= 0);
    return url.substring(0, start) + (keepUser ? user + ":***" : "***") + url.substring(at);
  }

  static boolean sameOrigin(String expected, String actual) {
    String origin = origin(expected);
    return origin != null && origin.equals(origin(actual));
  }

  static boolean isLocal(String url) {
    if (url.toLowerCase(Locale.ROOT).startsWith("file:")) {
      return true;
    }
    if (url.contains(SCHEME_END)) {
      return false;
    }
    if (WINDOWS_DRIVE.matcher(url).matches()) {
      return true;
    }
    int colon = url.indexOf(':');
    int slash = url.indexOf('/');
    boolean scpLike = colon > 0 && (slash < 0 || colon < slash);
    return !scpLike;
  }

  static boolean isLocalPath(String url) {
    return isLocal(url) && !url.toLowerCase(Locale.ROOT).startsWith("file:");
  }

  static boolean hasPassword(String url) {
    String authority = authorityOrNull(url);
    int at = authority == null ? -1 : authority.lastIndexOf('@');
    return at > 0 && authority.substring(0, at).indexOf(':') >= 0;
  }

  static String origin(String url) {
    String authority = authorityOrNull(url);
    int scheme = authority == null ? -1 : url.indexOf(SCHEME_END);
    if (scheme <= 0) {
      return null;
    }
    String name = url.substring(0, scheme).toLowerCase(Locale.ROOT);
    String rest = url.substring(scheme + SCHEME_END.length());
    int at = rest.indexOf('@');
    if (at != rest.lastIndexOf('@') || at > authority.length()) {
      return null;
    }
    String hostPort = authority.substring(at + 1).toLowerCase(Locale.ROOT);
    int portColon = hostPort.lastIndexOf(':');
    boolean explicitPort = portColon > hostPort.lastIndexOf(']');
    String host = explicitPort ? hostPort.substring(0, portColon) : hostPort;
    int port = explicitPort ? parsePort(hostPort.substring(portColon + 1)) : defaultPort(name);
    return host.isEmpty() || port < 0 ? null : name + SCHEME_END + host + ":" + port;
  }

  private static String authorityOrNull(String url) {
    int scheme = url == null ? -1 : url.indexOf(SCHEME_END);
    if (scheme < 0) {
      return null;
    }
    String rest = url.substring(scheme + SCHEME_END.length());
    int end = 0;
    while (end < rest.length() && AUTHORITY_END.indexOf(rest.charAt(end)) < 0) {
      end++;
    }
    return rest.substring(0, end);
  }

  private static int parsePort(String port) {
    if (port.isEmpty() || port.length() > 5 || !port.chars().allMatch(c -> c >= '0' && c <= '9')) {
      return -1;
    }
    return Integer.parseInt(port);
  }

  private static int defaultPort(String scheme) {
    return switch (scheme) {
      case "http" -> 80;
      case "https" -> 443;
      default -> -1;
    };
  }
}
