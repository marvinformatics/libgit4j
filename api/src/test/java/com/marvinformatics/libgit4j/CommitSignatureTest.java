package com.marvinformatics.libgit4j;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

/** Checks that {@link CommitSignature} keeps its own copy of the signed bytes and compares them by content. */
class CommitSignatureTest {

  @Test
  void keepsItsOwnCopyOfTheSignedBytes() {
    byte[] data = {1, 2, 3};
    CommitSignature signature = new CommitSignature("sig", data);

    data[0] = 9;
    signature.signedData()[1] = 9;

    assertThat(signature.signedData()).containsExactly(1, 2, 3);
  }

  @Test
  void comparesTheSignedBytesByContent() {
    CommitSignature signature = new CommitSignature("sig", new byte[] {1, 2, 3});

    assertThat(signature)
        .isEqualTo(new CommitSignature("sig", new byte[] {1, 2, 3}))
        .hasSameHashCodeAs(new CommitSignature("sig", new byte[] {1, 2, 3}))
        .isNotEqualTo(new CommitSignature("sig", new byte[] {1, 2, 4}))
        .isNotEqualTo(new CommitSignature("other", new byte[] {1, 2, 3}));
    assertThat(signature).hasToString("CommitSignature[signature=sig, signedData=<3 bytes>]");
  }

  @Test
  void refusesMissingSignedBytes() {
    assertThatThrownBy(() -> new CommitSignature("sig", null))
        .isInstanceOf(NullPointerException.class)
        .hasMessage("signedData");
  }
}
