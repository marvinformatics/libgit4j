package org.eclipse.jgit.errors;

import static java.nio.charset.StandardCharsets.US_ASCII;

public class InvalidObjectIdException extends IllegalArgumentException {

  private static final long serialVersionUID = 1L;

  public InvalidObjectIdException(byte[] bytes, int offset, int length) {
    this(new String(bytes, offset, Math.max(0, Math.min(length, bytes.length - offset)), US_ASCII));
  }

  public InvalidObjectIdException(String id) {
    super("Invalid id: " + id);
  }
}
