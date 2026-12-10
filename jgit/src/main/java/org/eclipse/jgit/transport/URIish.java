package org.eclipse.jgit.transport;

import static java.nio.charset.StandardCharsets.UTF_8;

import java.io.ByteArrayOutputStream;
import java.io.Serializable;
import java.net.URISyntaxException;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class URIish implements Serializable {

  private static final long serialVersionUID = 1L;

  private static final String SCHEME = "([a-z][a-z0-9+-]+)://";
  private static final String USER_AND_PASSWORD = "(?:([^/:]+)(?::([^\\\\/]+))?@)?";
  private static final String HOST = "((?:[^\\\\/:]+)|(?:\\[[0-9a-f:]+\\]))";
  private static final String PORT = "(?::(\\d*))?";
  private static final String USER_HOME = "(?:/~(?:[^\\\\/]+))";
  private static final String DRIVE_LETTER = "(?:[A-Za-z]:)?";
  private static final String RELATIVE_PATH = "(?:(?:[^\\\\/]+[\\\\/]+)*+[^\\\\/]*)";
  private static final String PATH = "(" + DRIVE_LETTER + "[\\\\/]?" + RELATIVE_PATH + ")";

  private static final Pattern FULL_URI =
      Pattern.compile(
          "^"
              + SCHEME
              + "(?:"
              + USER_AND_PASSWORD
              + HOST
              + PORT
              + "("
              + USER_HOME
              + "?(?:[\\\\/])|$))?(.+)?$");
  private static final Pattern LOCAL_FILE = Pattern.compile("^([\\\\/]?+" + PATH + ")$");
  private static final Pattern SINGLE_SLASH_FILE_URI =
      Pattern.compile("^(file):([\\\\/](?![\\\\/])" + PATH + ")$");
  private static final Pattern RELATIVE_SCP_URI =
      Pattern.compile(
          "^"
              + USER_AND_PASSWORD
              + HOST
              + ":((?:"
              + USER_HOME
              + "[\\\\/])?"
              + RELATIVE_PATH
              + ")$");
  private static final Pattern ABSOLUTE_SCP_URI =
      Pattern.compile(
          "^" + USER_AND_PASSWORD + "([^\\\\/:]{2,}):([\\\\/]" + RELATIVE_PATH + ")$");

  private static final String RESERVED = "!*'();:@&=+$,/?#[]";

  private String scheme;
  private String path;
  private String rawPath;
  private String user;
  private String pass;
  private int port = -1;
  private String host;

  public URIish(String s) throws URISyntaxException {
    if (s == null || s.isEmpty()) {
      throw new URISyntaxException("The uri was empty or null", "Cannot parse Git URI-ish");
    }
    Matcher matcher = SINGLE_SLASH_FILE_URI.matcher(s);
    if (matcher.matches()) {
      scheme = matcher.group(1);
      rawPath = cleanLeadingSlashes(matcher.group(2), scheme);
      path = unescape(rawPath);
      return;
    }
    matcher = FULL_URI.matcher(s);
    if (matcher.matches()) {
      scheme = matcher.group(1);
      user = unescape(matcher.group(2));
      pass = unescape(matcher.group(3));
      String portString = matcher.group(5);
      if ("file".equals(scheme) && "".equals(portString)) {
        rawPath =
            cleanLeadingSlashes(
                nullToEmpty(matcher.group(4))
                    + ":"
                    + nullToEmpty(matcher.group(6))
                    + nullToEmpty(matcher.group(7)),
                scheme);
      } else {
        host = unescape(matcher.group(4));
        if (portString != null && !portString.isEmpty()) {
          port = Integer.parseInt(portString);
        }
        rawPath =
            cleanLeadingSlashes(
                nullToEmpty(matcher.group(6)) + nullToEmpty(matcher.group(7)), scheme);
      }
      path = unescape(rawPath);
      return;
    }
    for (Pattern scp : new Pattern[] {RELATIVE_SCP_URI, ABSOLUTE_SCP_URI}) {
      matcher = scp.matcher(s);
      if (matcher.matches()) {
        user = matcher.group(1);
        pass = matcher.group(2);
        host = matcher.group(3);
        rawPath = matcher.group(4);
        path = rawPath;
        return;
      }
    }
    matcher = LOCAL_FILE.matcher(s);
    if (matcher.matches()) {
      rawPath = matcher.group(1);
      path = rawPath;
      return;
    }
    throw new URISyntaxException(s, "Cannot parse Git URI-ish");
  }

  public URIish() {}

  public boolean isRemote() {
    return getHost() != null;
  }

  public String getHost() {
    return host;
  }

  public URIish setHost(String n) {
    URIish r = copy();
    r.host = n;
    return r;
  }

  public String getScheme() {
    return scheme;
  }

  public URIish setScheme(String n) {
    URIish r = copy();
    r.scheme = n;
    return r;
  }

  public String getPath() {
    return path;
  }

  public String getRawPath() {
    return rawPath;
  }

  public URIish setPath(String n) {
    URIish r = copy();
    r.path = n;
    r.rawPath = n;
    return r;
  }

  public String getUser() {
    return user;
  }

  public URIish setUser(String n) {
    URIish r = copy();
    r.user = n;
    return r;
  }

  public String getPass() {
    return pass;
  }

  public URIish setPass(String n) {
    URIish r = copy();
    r.pass = n;
    return r;
  }

  public int getPort() {
    return port;
  }

  public URIish setPort(int n) {
    URIish r = copy();
    r.port = n > 0 ? n : -1;
    return r;
  }

  @Override
  public int hashCode() {
    int hc = 0;
    for (String part : new String[] {scheme, user, pass, host}) {
      if (part != null) {
        hc = hc * 31 + part.hashCode();
      }
    }
    if (port > 0) {
      hc = hc * 31 + port;
    }
    if (path != null) {
      hc = hc * 31 + path.hashCode();
    }
    return hc;
  }

  @Override
  public boolean equals(Object obj) {
    return obj instanceof URIish b
        && Objects.equals(scheme, b.scheme)
        && Objects.equals(user, b.user)
        && Objects.equals(pass, b.pass)
        && Objects.equals(host, b.host)
        && port == b.port
        && Objects.equals(path, b.path);
  }

  @Override
  public String toString() {
    return format(false, false);
  }

  public String toPrivateString() {
    return format(true, false);
  }

  public String toASCIIString() {
    return format(false, true);
  }

  public String toPrivateASCIIString() {
    return format(true, true);
  }

  public String getHumanishName() {
    String s = getPath();
    if ("/".equals(s) || "".equals(s)) {
      s = getHost();
    }
    if (s == null) {
      throw new IllegalArgumentException();
    }
    String[] elements =
        "file".equals(scheme) || LOCAL_FILE.matcher(s).matches()
            ? s.split("[\\\\/]")
            : s.split("/+");
    if (elements.length == 0) {
      throw new IllegalArgumentException();
    }
    String result = elements[elements.length - 1];
    if (".git".equals(result)) {
      result = elements[elements.length - 2];
    } else if (result.endsWith(".git")) {
      result = result.substring(0, result.length() - ".git".length());
    }
    return result;
  }

  private String format(boolean includePassword, boolean escapeNonAscii) {
    StringBuilder r = new StringBuilder();
    if (scheme != null) {
      r.append(scheme).append("://");
    }
    if (user != null) {
      r.append(escape(user, true, escapeNonAscii));
      if (includePassword && pass != null) {
        r.append(':').append(escape(pass, true, escapeNonAscii));
      }
    }
    if (host != null) {
      if (user != null && !user.isEmpty()) {
        r.append('@');
      }
      r.append(escape(host, false, escapeNonAscii));
      if (scheme != null && port > 0) {
        r.append(':').append(port);
      }
    }
    if (path != null) {
      if (scheme != null) {
        if (!path.startsWith("/") && !path.isEmpty()) {
          r.append('/');
        }
        r.append(escapeNonAscii ? escape(path, false, true) : rawPath);
      } else {
        if (host != null) {
          r.append(':');
        }
        r.append(path);
      }
    }
    return r.toString();
  }

  private URIish copy() {
    URIish r = new URIish();
    r.scheme = scheme;
    r.path = path;
    r.rawPath = rawPath;
    r.user = user;
    r.pass = pass;
    r.port = port;
    r.host = host;
    return r;
  }

  private static String nullToEmpty(String s) {
    return s == null ? "" : s;
  }

  private static String cleanLeadingSlashes(String p, String s) {
    if (p.length() >= 3
        && p.charAt(0) == '/'
        && p.charAt(2) == ':'
        && Character.isLetter(p.charAt(1))
        && p.charAt(1) < 128) {
      return p.substring(1);
    }
    if (s != null && p.length() >= 2 && p.charAt(0) == '/' && p.charAt(1) == '~') {
      return p.substring(1);
    }
    return p;
  }

  private static String unescape(String s) throws URISyntaxException {
    if (s == null || s.indexOf('%') < 0) {
      return s;
    }
    byte[] bytes = s.getBytes(UTF_8);
    ByteArrayOutputStream os = new ByteArrayOutputStream(bytes.length);
    for (int i = 0; i < bytes.length; i++) {
      if (bytes[i] != '%') {
        os.write(bytes[i]);
        continue;
      }
      if (i + 2 >= bytes.length) {
        throw new URISyntaxException(s, "Cannot parse Git URI-ish");
      }
      int high = Character.digit(bytes[i + 1], 16);
      int low = Character.digit(bytes[i + 2], 16);
      if (high < 0 || low < 0) {
        throw new URISyntaxException(s, "Cannot parse Git URI-ish");
      }
      os.write((high << 4) | low);
      i += 2;
    }
    return os.toString(UTF_8);
  }

  private static String escape(String s, boolean escapeReservedChars, boolean encodeNonAscii) {
    StringBuilder out = new StringBuilder(s.length());
    for (byte c : s.getBytes(UTF_8)) {
      int b = c & 0xff;
      if (b <= 32
          || (encodeNonAscii && b > 127)
          || b == '%'
          || (escapeReservedChars && b < 128 && RESERVED.indexOf(b) >= 0)) {
        out.append('%').append(String.format("%02x", b));
      } else {
        out.append((char) b);
      }
    }
    return encodeNonAscii ? out.toString() : new String(rawBytes(out), UTF_8);
  }

  private static byte[] rawBytes(StringBuilder latin1) {
    byte[] bytes = new byte[latin1.length()];
    for (int i = 0; i < bytes.length; i++) {
      bytes[i] = (byte) latin1.charAt(i);
    }
    return bytes;
  }
}
