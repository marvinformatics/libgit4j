package com.marvinformatics.libgit4j;

/**
 * What a {@link Git} command did, told the way git would: the equivalent command line and
 * text like git's output, broadly rather than verbatim. Each command's result adds typed accessors
 * for the details, and its {@code toString()} is {@code $ <command>} followed by the output. Neither
 * ever holds a secret: URLs lose their passwords and tokens, and credentials, keys and signatures
 * are left out.
 */
public interface GitResult {

  /** The git command line that does the same, quoted for a POSIX shell, such as {@code git commit -m ABC}. */
  String command();

  /** Text like git's output, such as {@code [main 1a2b3c4] ABC}; empty when git prints nothing. */
  String output();
}
