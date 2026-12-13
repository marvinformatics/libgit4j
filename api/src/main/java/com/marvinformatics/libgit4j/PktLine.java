package com.marvinformatics.libgit4j;

/** Limits of git's pkt-line framing, which carries push options and sideband messages. */
final class PktLine {

  static final int PAYLOAD_LIMIT = 65516;

  private PktLine() {}
}
