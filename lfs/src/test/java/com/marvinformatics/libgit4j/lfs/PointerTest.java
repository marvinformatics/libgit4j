package com.marvinformatics.libgit4j.lfs;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Writes and reads pointers in the Git LFS specification's format, and rejects what is not one. */
class PointerTest {

  private static final String OID = "4d7a214614ab2935c943f9e0ff69d22eadbb8f32b1258daaa5e2ca24d17e2393";

  @Test
  void writesTheSpecFormatAndReadsItBack() {
    Pointer pointer = new Pointer(OID, 12345);

    assertThat(new String(pointer.toBytes(), StandardCharsets.UTF_8))
        .isEqualTo("version https://git-lfs.github.com/spec/v1\noid sha256:" + OID + "\nsize 12345\n");
    assertThat(Pointer.parse(pointer.toBytes())).contains(pointer);
  }

  @Test
  void readsExtraKeysInOrder() {
    String text =
        "version https://git-lfs.github.com/spec/v1\next-0-foo sha256:" + OID + "\noid sha256:" + OID
            + "\nsize 3\n";

    assertThat(Pointer.parse(bytes(text))).contains(new Pointer(OID, 3));
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "",
        "hello\n",
        "version https://git-lfs.github.com/spec/v1\noid sha256:" + OID + "\nsize 3",
        "version https://git-lfs.github.com/spec/v1\nsize 3\noid sha256:" + OID + "\n",
        "version https://git-lfs.github.com/spec/v1\noid sha256:" + OID + "\n",
        "version https://git-lfs.github.com/spec/v1\noid sha1:" + OID + "\nsize 3\n",
        "version https://git-lfs.github.com/spec/v1\noid sha256:" + OID + "\nsize -3\n",
        "version https://git-lfs.github.com/spec/v1\noid sha256:" + OID + "\nsize 9223372036854775808\n",
        "version https://git-lfs.github.com/spec/v1\noid sha256:" + OID + "\nsize 9999999999999999999\n",
        "version https://git-lfs.github.com/spec/v2\noid sha256:" + OID + "\nsize 3\n",
      })
  void rejectsWhatIsNotAPointer(String text) {
    assertThat(Pointer.parse(bytes(text))).isEmpty();
  }

  @Test
  void rejectsContentOfAPointersMaximumSizeOrMore() {
    byte[] content = new byte[Pointer.MAX_SIZE];
    byte[] pointer = new Pointer(OID, 3).toBytes();
    System.arraycopy(pointer, 0, content, 0, pointer.length);
    content[content.length - 1] = '\n';

    assertThat(Pointer.parse(content)).isEmpty();
  }

  private static byte[] bytes(String text) {
    return text.getBytes(StandardCharsets.UTF_8);
  }
}
