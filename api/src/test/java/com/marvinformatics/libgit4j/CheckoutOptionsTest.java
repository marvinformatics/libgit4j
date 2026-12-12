package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;
import static org.assertj.core.api.Assertions.assertThat;

import java.lang.foreign.Arena;
import org.junit.jupiter.api.Test;

/** Checks the checkout strategy {@link CheckoutOptions} hands to libgit2. */
class CheckoutOptionsTest {

  @Test
  void defaultsToASafeCheckout() {
    assertThat(strategy(new CheckoutOptions())).isEqualTo(git2().GIT_CHECKOUT_SAFE());
  }

  @Test
  void setsAndClearsAFlag() {
    CheckoutOptions options = new CheckoutOptions().removeUntracked(true).recreateMissing(true);
    assertThat(strategy(options))
        .isEqualTo(
            git2().GIT_CHECKOUT_SAFE()
                | git2().GIT_CHECKOUT_REMOVE_UNTRACKED()
                | git2().GIT_CHECKOUT_RECREATE_MISSING());

    options.removeUntracked(false);

    assertThat(strategy(options)).isEqualTo(git2().GIT_CHECKOUT_SAFE() | git2().GIT_CHECKOUT_RECREATE_MISSING());
  }

  @Test
  void forceReplacesSafe() {
    assertThat(strategy(new CheckoutOptions().force(true).removeIgnored(true)))
        .isEqualTo(git2().GIT_CHECKOUT_FORCE() | git2().GIT_CHECKOUT_REMOVE_IGNORED());
  }

  private static int strategy(CheckoutOptions options) {
    try (Arena arena = Arena.ofConfined()) {
      return git2().git_checkout_options$checkout_strategy(options.toNative(arena));
    }
  }
}
