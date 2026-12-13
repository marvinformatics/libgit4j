package com.marvinformatics.libgit4j;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

/**
 * Checks the push options {@link FetchOptions} accepts, which libgit2 would send unchecked, and
 * that each SSH key setter replaces the username along with the key, and the credential helper's
 * configs in their order.
 */
class FetchOptionsTest {

  @Test
  void keepsTheCredentialHelperConfigsInOrderAsGitAsksHelpersInConfigOrder() {
    Map<String, String> configs = new LinkedHashMap<>();
    List<String> keys = IntStream.range(0, 16).mapToObj(i -> "credential.https://host" + i + ".helper").toList();
    keys.forEach(key -> configs.put(key, "store"));

    assertThat(new FetchOptions().withCredentialHelper(configs).credentialHelperConfigs().keySet())
        .containsExactlyElementsOf(keys);
  }

  @Test
  void keepsPushOptionsThatFitAPktLine() {
    String longest = "é".repeat(65516 / 2);

    FetchOptions options = new FetchOptions().pushOptions(List.of("ci.skip", "topic=one two", longest, ""));

    assertThat(options.pushOptions()).containsExactly("ci.skip", "topic=one two", longest, "");
  }

  @Test
  void refusesNewlinesAndNuls() {
    for (String option : List.of("a\nb", "trailing\n", "a\0b")) {
      assertThatThrownBy(() -> new FetchOptions().pushOptions(List.of("ok", option)))
          .isInstanceOf(IllegalArgumentException.class)
          .hasMessage("A push option cannot hold a newline or a NUL");
    }
  }

  @Test
  void refusesOptionsLongerThanAPktLineInUtf8Bytes() {
    String tooLong = "é".repeat(65516 / 2) + "x";

    assertThatThrownBy(() -> new FetchOptions().pushOptions(List.of(tooLong)))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessage("A push option is at most 65516 UTF-8 bytes, not 65517");
  }

  @Test
  void leavesTheOptionsUnchangedWhenOneIsRefused() {
    FetchOptions options = new FetchOptions().pushOptions(List.of("kept"));

    assertThatThrownBy(() -> options.pushOptions(List.of("new", "bad\n"))).isInstanceOf(IllegalArgumentException.class);

    assertThat(options.pushOptions()).containsExactly("kept");
  }

  @Test
  void dropsTheSshUsernameOfAnEarlierKeyWhenAKeyIsSetWithoutOne() {
    SshKey key = SshKey.fromAgent();

    FetchOptions options = new FetchOptions().sshKey("deploy", key).sshKey(key);

    assertThat(options.sshUsername()).isNull();
    assertThat(new FetchOptions().sshKey(key).sshKey("deploy", key).sshUsername()).isEqualTo("deploy");
  }
}
