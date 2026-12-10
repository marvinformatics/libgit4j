package com.marvinformatics.libgit4j;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class OidTest {

  private static final String SHA1 = "0123456789abcdef0123456789abcdef01234567";
  private static final String SHA256 = SHA1 + "89abcdef0123456789abcdef";

  @Test
  void detectsFormatFromLength() {
    assertThat(Oid.fromString(SHA1).format()).isEqualTo(ObjectFormat.SHA1);
    assertThat(Oid.fromString(SHA256).format()).isEqualTo(ObjectFormat.SHA256);
  }

  @Test
  void normalizesToLowercase() {
    assertThat(Oid.fromString(SHA1.toUpperCase())).hasToString(SHA1).isEqualTo(Oid.fromString(SHA1));
  }

  @Test
  void abbreviates() {
    assertThat(Oid.fromString(SHA256).abbrev(7)).isEqualTo("0123456");
    assertThatThrownBy(() -> Oid.fromString(SHA1).abbrev(41)).isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void exposesRawBytes() {
    assertThat(Oid.fromString(SHA1).toBytes()).hasSize(20);
    assertThat(Oid.fromString(SHA256).toBytes()).hasSize(32);
  }

  @ParameterizedTest
  @ValueSource(strings = {SHA1, SHA256, "ABCDEF0123456789ABCDEF0123456789ABCDEF01"})
  void acceptsFullHex(String value) {
    assertThat(Oid.isHex(value)).isTrue();
  }

  @ParameterizedTest
  @NullAndEmptySource
  @ValueSource(strings = {"0123456", "0123456789abcdef0123456789abcdef0123456", "g123456789abcdef0123456789abcdef01234567", "main"})
  void rejectsEverythingElse(String value) {
    assertThat(Oid.isHex(value)).isFalse();
  }
}
