package com.marvinformatics.libgit4j.jgit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.StringWriter;
import java.nio.ByteBuffer;
import org.eclipse.jgit.lib.AbbreviatedObjectId;
import org.eclipse.jgit.lib.ObjectFormat;
import org.eclipse.jgit.lib.ObjectId;
import org.eclipse.jgit.submodule.SubmoduleStatus;
import org.eclipse.jgit.submodule.SubmoduleStatusType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class Sha256ObjectIdTest {

  private static final String SHA256 =
      "abc1234567890123456789012345678901234567890123456789012345678901";

  private static final String SHA1 = "abc1234567890123456789012345678901234567";

  private final ObjectId id = ObjectId.fromString(SHA256);

  @Test
  void givenSha256Hex_whenParsed_thenNameKeepsAll64Digits() {
    assertThat(ObjectId.isId(SHA256)).isTrue();
    assertThat(id.name()).isEqualTo(SHA256);
    assertThat(id.getName()).isEqualTo(SHA256);
    assertThat(id).hasToString("AnyObjectId[" + SHA256 + "]");
    assertThat(ObjectId.toString(id)).isEqualTo(SHA256);
    assertThat(ObjectId.fromString(SHA256.toUpperCase())).isEqualTo(id);
  }

  @Test
  void givenSha256Id_whenAbbreviated_thenUsesTheSamePrefixRules() {
    assertThat(id.abbreviate(7).name()).isEqualTo("abc1234");
    assertThat(id.abbreviate(40).isComplete()).isFalse();
    assertThat(id.abbreviate(64).isComplete()).isTrue();
    assertThat(id.abbreviate(64).toObjectId()).isEqualTo(id);
    assertThat(id.startsWith(AbbreviatedObjectId.fromString("abc1234"))).isTrue();
    assertThat(AbbreviatedObjectId.fromObjectId(id).name()).isEqualTo(SHA256);
    assertThat(AbbreviatedObjectId.fromString(SHA256).isComplete()).isTrue();
    assertThat(AbbreviatedObjectId.isId(SHA256.substring(0, 41))).isTrue();
  }

  @Test
  void givenSha256AndSha1WithSamePrefix_whenCompared_thenTheyDiffer() {
    ObjectId sha1 = ObjectId.fromString(SHA1);

    assertThat(id).isNotEqualTo(sha1);
    assertThat(id.compareTo(sha1)).isPositive();
    assertThat(sha1.compareTo(id)).isNegative();
    assertThat(id.hashCode()).isEqualTo(sha1.hashCode());
    assertThat(id.getFirstByte()).isEqualTo(0xab);
    assertThat(id.getByte(31)).isEqualTo(0x01);
  }

  @Test
  void givenSha256Id_whenWrittenAsText_thenStreamsCarry64Digits() throws Exception {
    StringWriter writer = new StringWriter();
    id.copyTo(writer);
    ByteArrayOutputStream stream = new ByteArrayOutputStream();
    id.copyTo(stream);
    StringBuilder builder = new StringBuilder();
    id.copyTo(new char[64], builder);

    assertThat(writer).hasToString(SHA256);
    assertThat(stream).hasToString(SHA256);
    assertThat(builder).hasToString(SHA256);
  }

  @Test
  void givenSha256Id_whenSerialized_thenRoundTrips() throws Exception {
    ByteArrayOutputStream bytes = new ByteArrayOutputStream();
    try (ObjectOutputStream out = new ObjectOutputStream(bytes)) {
      out.writeObject(id);
    }
    try (ObjectInputStream in =
        new ObjectInputStream(new ByteArrayInputStream(bytes.toByteArray()))) {
      assertThat(in.readObject()).isEqualTo(id);
    }
  }

  @Test
  void givenSha256Id_whenRawSha1ContractIsUsed_thenFailsClearly() {
    assertThatThrownBy(() -> id.copyRawTo(new byte[32], 0))
        .isInstanceOf(Sha256UnsupportedException.class)
        .hasMessage(
            "AnyObjectId.copyRawTo(byte[], int) has a 20-byte SHA-1 contract and cannot carry"
                + " SHA-256 object id "
                + SHA256);
    assertThatThrownBy(() -> id.copyRawTo(new int[8], 0))
        .isInstanceOf(Sha256UnsupportedException.class);
    assertThatThrownBy(() -> id.copyRawTo(ByteBuffer.allocate(32)))
        .isInstanceOf(Sha256UnsupportedException.class);
    assertThatThrownBy(() -> id.copyRawTo(new ByteArrayOutputStream()))
        .isInstanceOf(Sha256UnsupportedException.class);
    assertThatThrownBy(() -> id.copyTo(new byte[64], 0))
        .isInstanceOf(Sha256UnsupportedException.class);
    assertThatThrownBy(() -> id.copyTo(ByteBuffer.allocate(64)))
        .isInstanceOf(Sha256UnsupportedException.class);
    assertThatThrownBy(() -> id.compareTo(new byte[32], 0))
        .isInstanceOf(Sha256UnsupportedException.class);
    assertThatThrownBy(() -> id.compareTo(new int[8], 0))
        .isInstanceOf(Sha256UnsupportedException.class);
    assertThatThrownBy(() -> id.copyTo(new char[40], new StringBuilder()))
        .isInstanceOf(Sha256UnsupportedException.class)
        .hasMessageContaining("40-char buffer");
    assertThatThrownBy(() -> AbbreviatedObjectId.fromString(SHA256).prefixCompare(new byte[20], 0))
        .isInstanceOf(Sha256UnsupportedException.class);
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "abc123456789012345678901234567890123456789012345678901234567890",
        "abc12345678901234567890123456789012345678901234567890123456789012",
        "zbc1234567890123456789012345678901234567890123456789012345678901"
      })
  void givenNotAnId_whenChecked_thenRejected(String hex) {
    assertThat(ObjectId.isId(hex)).isFalse();
  }

  @Test
  void givenSha256Format_whenWellKnownIdsRead_thenTheyAre32Bytes() {
    assertThat(ObjectFormat.SHA256.zeroId().name()).isEqualTo("0".repeat(64));
    assertThat(ObjectFormat.SHA256.getEmptyBlobId().name())
        .isEqualTo("473a0f4c3be8a93681a267e3b1e9a7dcda1185436fe141f7749120a303721813");
    assertThat(ObjectFormat.SHA256.getEmptyTreeId().name())
        .isEqualTo("6ef19b41225c5369f1c104d45d8d85efa9b057b53b14b4b9b939dd74decc5321");
    assertThat(ObjectFormat.forStringLength(id.name().length())).isEqualTo(ObjectFormat.SHA256);
    assertThat(ObjectFormat.SHA256.zeroId()).isNotEqualTo(ObjectId.zeroId());
  }

  @Test
  void givenSha256Submodule_whenStatusIsBuilt_thenHeadAbbreviates() {
    SubmoduleStatus status = new SubmoduleStatus(SubmoduleStatusType.INITIALIZED, "lib", id, id);

    assertThat(status.getHeadId().abbreviate(7).name()).isEqualTo("abc1234");
    assertThat(status.getIndexId().name()).hasSize(64);
  }
}
