package com.marvinformatics.libgit4j;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.fail;

import org.junit.jupiter.api.Test;

class BlobTest {

  @Test
  void readsABlobUpToTheLargestJavaArrayWithoutDescribingIt() {
    assertThat(Blob.arrayLength(() -> fail("described a blob that fits"), Integer.MAX_VALUE))
        .isEqualTo(Integer.MAX_VALUE);
  }

  @Test
  void refusesABlobLargerThanAJavaArray() {
    assertThatThrownBy(() -> Blob.arrayLength(() -> "blob 1234", Integer.MAX_VALUE + 1L))
        .isInstanceOf(IllegalStateException.class)
        .hasMessage("blob 1234 is 2147483648 bytes, more than the 2147483647 a byte array can hold");
  }
}
