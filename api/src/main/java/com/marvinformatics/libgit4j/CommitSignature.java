package com.marvinformatics.libgit4j;

import java.util.Arrays;
import java.util.Objects;

/**
 * A commit's signature and the bytes it signs, as {@link Repository#extractSignature} reads them
 * (git2-rs {@code Repository::extract_signature}). Verify them with the signer's tool, such as
 * {@code ssh-keygen -Y verify} or {@code gpg --verify}.
 *
 * @param signature the armored signature from the commit's signature header
 * @param signedData the commit object without its signature headers, byte for byte; a copy
 */
public record CommitSignature(String signature, byte[] signedData) {

  /** Copies {@code signedData}, so later changes to the array do not reach this signature. */
  public CommitSignature {
    Objects.requireNonNull(signature, "signature");
    signedData = Objects.requireNonNull(signedData, "signedData").clone();
  }

  /** A copy of the signed bytes. */
  @Override
  public byte[] signedData() {
    return signedData.clone();
  }

  @Override
  public boolean equals(Object other) {
    return other instanceof CommitSignature that
        && signature.equals(that.signature)
        && Arrays.equals(signedData, that.signedData);
  }

  @Override
  public int hashCode() {
    return 31 * signature.hashCode() + Arrays.hashCode(signedData);
  }

  @Override
  public String toString() {
    return "CommitSignature[signature=" + signature + ", signedData=<" + signedData.length + " bytes>]";
  }
}
