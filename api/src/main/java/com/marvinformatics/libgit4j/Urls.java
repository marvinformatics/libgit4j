package com.marvinformatics.libgit4j;

import java.util.Locale;

/**
 * Reads the security-relevant parts of a remote URL by scanning the string, never with {@code
 * java.net.URI}: libgit2 hands its callbacks URLs whose userinfo is percent-decoded, so a password
 * may hold a raw {@code @}, {@code /}, {@code ?} or {@code #}. Every answer fails closed: when in
 * doubt, more is masked and no origin matches.
 */
final class Urls {

  private static final String SCHEME_END = "://";
  private static final String AUTHORITY_END = "/?#";

  private Urls() {}

  /**
   * Masks the userinfo of {@code url} as {@code user:***@} or {@code ***@}. Everything up to the
   * last {@code @} is userinfo, so a URL with {@code @} in its path is masked too much rather than
   * a password too little. A URL without {@code ://}, such as {@code git@host:repo}, is returned
   * unchanged.
   */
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

  /**
   * Returns whether both URLs name the same scheme, host and port, with the scheme's default port
   * filled in. False when either has no origin.
   */
  static boolean sameOrigin(String expected, String actual) {
    String origin = origin(expected);
    return origin != null && origin.equals(origin(actual));
  }

  /**
   * Returns {@code scheme://host:port} in lower case, or {@code null} if it cannot be told for
   * sure. A decoded password can make a URL ambiguous: {@code https://a@good/@evil/x} may be user
   * {@code a@good/} on {@code evil}. So a URL with more than one {@code @}, or one {@code @} after
   * the first {@code /}, {@code ?} or {@code #}, has no origin.
   */
  static String origin(String url) {
    int scheme = url == null ? -1 : url.indexOf(SCHEME_END);
    if (scheme <= 0) {
      return null;
    }
    String name = url.substring(0, scheme).toLowerCase(Locale.ROOT);
    String rest = url.substring(scheme + SCHEME_END.length());
    int end = 0;
    while (end < rest.length() && AUTHORITY_END.indexOf(rest.charAt(end)) < 0) {
      end++;
    }
    int at = rest.indexOf('@');
    if (at != rest.lastIndexOf('@') || at > end) {
      return null;
    }
    String hostPort = rest.substring(at + 1, end).toLowerCase(Locale.ROOT);
    int portColon = hostPort.lastIndexOf(':');
    boolean explicitPort = portColon > hostPort.lastIndexOf(']');
    String host = explicitPort ? hostPort.substring(0, portColon) : hostPort;
    int port = explicitPort ? parsePort(hostPort.substring(portColon + 1)) : defaultPort(name);
    return host.isEmpty() || port < 0 ? null : name + SCHEME_END + host + ":" + port;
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
