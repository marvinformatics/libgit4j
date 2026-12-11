package com.marvinformatics.libgit4j;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

/** Checks parsing, formatting and object format detection of {@link Oid}. */
class OidTest {

  private static final String SHA1_HEX = "0123456789abcdef0123456789abcdef01234567";
  private static final String SHA256_HEX = SHA1_HEX + "89abcdef0123456789abcdef";

  @Test
  void detectsFormatFromLength() {
    assertThat(Oid.fromString(SHA1_HEX).objectFormat()).isEqualTo(ObjectFormat.SHA1);
    assertThat(Oid.fromString(SHA256_HEX).objectFormat()).isEqualTo(ObjectFormat.SHA256);
  }

  @Test
  void normalizesToLowercase() {
    assertThat(Oid.fromString(SHA1_HEX.toUpperCase())).hasToString(SHA1_HEX).isEqualTo(Oid.fromString(SHA1_HEX));
  }

  @Test
  void abbreviatesToHexPrefixAndRejectsLengthBeyondId() {
    assertThat(Oid.fromString(SHA256_HEX).abbrev(7)).isEqualTo("0123456");
    assertThatThrownBy(() -> Oid.fromString(SHA1_HEX).abbrev(41)).isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void sizesRawBytesByFormat() {
    assertThat(Oid.fromString(SHA1_HEX).toBytes()).hasSize(20);
    assertThat(Oid.fromString(SHA256_HEX).toBytes()).hasSize(32);
  }

  @Test
  void isZeroOnlyForAllZeroIds() {
    assertThat(Oid.fromString("0".repeat(40)).isZero()).isTrue();
    assertThat(Oid.fromString("0".repeat(64)).isZero()).isTrue();
    assertThat(Oid.fromString("0".repeat(39) + "1").isZero()).isFalse();
  }

  @ParameterizedTest
  @ValueSource(strings = {SHA1_HEX, SHA256_HEX, "ABCDEF0123456789ABCDEF0123456789ABCDEF01"})
  void isFullObjectIdAcceptsSha1AndSha256IdsInEitherCase(String fullHexId) {
    assertThat(Oid.isFullObjectId(fullHexId)).isTrue();
  }

  @ParameterizedTest
  @NullAndEmptySource
  @ValueSource(strings = {"0123456", "0123456789abcdef0123456789abcdef0123456", "g123456789abcdef0123456789abcdef01234567", "main"})
  void rejectsAnythingButFullHex(String value) {
    assertThat(Oid.isFullObjectId(value)).isFalse();
  }
}
