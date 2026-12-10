package org.eclipse.jgit.transport;

import java.io.Serializable;
import java.util.Objects;

public class RefSpec implements Serializable {

  private static final long serialVersionUID = 1L;

  public static final String WILDCARD_SUFFIX = "/*";

  public enum WildcardMode {
    REQUIRE_MATCH,
    ALLOW_MISMATCH
  }

  private boolean force;
  private boolean wildcard;
  private boolean matching;
  private boolean negative;
  private String srcName;
  private String dstName;

  public static boolean isWildcard(String s) {
    return s != null && s.contains("*");
  }

  public RefSpec() {
    srcName = "HEAD";
  }

  public RefSpec(String spec) {
    this(spec, spec.startsWith("^") ? WildcardMode.ALLOW_MISMATCH : WildcardMode.REQUIRE_MATCH);
  }

  public RefSpec(String spec, WildcardMode mode) {
    String s = spec;
    if (s.startsWith("^+") || s.startsWith("+^")) {
      throw new IllegalArgumentException("Invalid refspec " + spec);
    }
    if (s.startsWith("+")) {
      force = true;
      s = s.substring(1);
    }
    if (s.startsWith("^")) {
      negative = true;
      s = s.substring(1);
    }
    int c = s.lastIndexOf(':');
    if (c == 0) {
      s = s.substring(1);
      if (s.isEmpty()) {
        matching = true;
        wildcard = true;
        srcName = "refs/heads/*";
        dstName = srcName;
      } else {
        wildcard = isWildcard(s);
        requireMatchedWildcards(wildcard, mode, spec);
        dstName = checkValid(s, spec);
      }
    } else if (c > 0) {
      String src = s.substring(0, c);
      String dst = s.substring(c + 1);
      wildcard = isWildcard(src) || isWildcard(dst);
      requireMatchedWildcards(isWildcard(src) != isWildcard(dst), mode, spec);
      srcName = checkValid(src, spec);
      dstName = checkValid(dst, spec);
    } else {
      wildcard = isWildcard(s);
      requireMatchedWildcards(wildcard, mode, spec);
      srcName = checkValid(s, spec);
    }
    if (negative) {
      boolean hasSource = srcName != null && !srcName.isEmpty();
      boolean hasDestination = dstName != null && !dstName.isEmpty();
      if (hasSource == hasDestination || (wildcard && mode == WildcardMode.REQUIRE_MATCH)) {
        throw new IllegalArgumentException("Invalid refspec " + spec);
      }
    }
  }

  public boolean isMatching() {
    return matching;
  }

  public boolean isForceUpdate() {
    return force;
  }

  public RefSpec setForceUpdate(boolean forceUpdate) {
    if (forceUpdate && negative) {
      throw new IllegalArgumentException("RefSpec can't be negative and forceful.");
    }
    RefSpec r = copy();
    r.force = forceUpdate;
    return r;
  }

  public boolean isWildcard() {
    return wildcard;
  }

  public boolean isNegative() {
    return negative;
  }

  public String getSource() {
    return srcName;
  }

  public RefSpec setSource(String source) {
    RefSpec r = copy();
    r.srcName = checkValid(source, source);
    r.wildcard = isWildcard(r.srcName) || isWildcard(r.dstName);
    return r;
  }

  public String getDestination() {
    return dstName;
  }

  public RefSpec setDestination(String destination) {
    RefSpec r = copy();
    r.dstName = checkValid(destination, destination);
    r.wildcard = isWildcard(r.srcName) || isWildcard(r.dstName);
    return r;
  }

  public RefSpec setSourceDestination(String source, String destination) {
    if (isWildcard(source) != isWildcard(destination)) {
      throw new IllegalStateException("Invalid wildcards " + source + ":" + destination);
    }
    RefSpec r = copy();
    r.srcName = checkValid(source, source);
    r.dstName = checkValid(destination, destination);
    r.wildcard = isWildcard(source);
    return r;
  }

  @Override
  public int hashCode() {
    return Objects.hash(srcName, dstName);
  }

  @Override
  public boolean equals(Object obj) {
    return obj instanceof RefSpec b
        && force == b.force
        && negative == b.negative
        && matching == b.matching
        && wildcard == b.wildcard
        && Objects.equals(srcName, b.srcName)
        && Objects.equals(dstName, b.dstName);
  }

  @Override
  public String toString() {
    StringBuilder r = new StringBuilder();
    if (force) {
      r.append('+');
    }
    if (negative) {
      r.append('^');
    }
    if (matching) {
      r.append(':');
    } else {
      if (srcName != null) {
        r.append(srcName);
      }
      if (dstName != null) {
        r.append(':').append(dstName);
      }
    }
    return r.toString();
  }

  private RefSpec copy() {
    RefSpec r = new RefSpec();
    r.force = force;
    r.wildcard = wildcard;
    r.matching = matching;
    r.negative = negative;
    r.srcName = srcName;
    r.dstName = dstName;
    return r;
  }

  private static void requireMatchedWildcards(boolean mismatch, WildcardMode mode, String spec) {
    if (mismatch && mode == WildcardMode.REQUIRE_MATCH) {
      throw new IllegalArgumentException("Invalid wildcards " + spec);
    }
  }

  private static String checkValid(String s, String spec) {
    if (s == null || s.isEmpty()) {
      return s;
    }
    int star = s.indexOf('*');
    if (s.startsWith("/")
        || s.contains("//")
        || s.endsWith("/")
        || (star >= 0 && s.indexOf('*', star + 1) > star)) {
      throw new IllegalArgumentException("Invalid refspec " + spec);
    }
    return s;
  }
}
