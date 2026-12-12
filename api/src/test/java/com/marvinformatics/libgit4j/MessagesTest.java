package com.marvinformatics.libgit4j;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

/** Checks the comment handling of {@link Messages} against git's {@code core.commentChar} rules. */
class MessagesTest {

  @Test
  void dropsTheLinesOfACommentStringOfAnyLengthOrScript() {
    String message = "Subject\n\n§ a § comment\n// a // comment\n#kept\n  § indented, kept\n";

    assertThat(Messages.prettifyWithoutComments(message, "§"))
        .isEqualTo("Subject\n\n// a // comment\n#kept\n  § indented, kept\n");
    assertThat(Messages.prettifyWithoutComments(message, "//"))
        .isEqualTo("Subject\n\n§ a § comment\n#kept\n  § indented, kept\n");
  }

  @Test
  void picksTheFirstAutoCommentCharThatStartsNoLineAsGitDoes() {
    assertThat(Messages.autoComment("Subject\n\nissue #1\n")).isEqualTo("#");
    assertThat(Messages.autoComment("Subject\n#1\n;2\r@3\n")).isEqualTo("!");
  }

  @Test
  void refusesAnAutoCommentCharWhenEveryCandidateStartsALineAsGitDoes() {
    String message = String.join("\n", "#", ";", "@", "!", "$", "%", "^", "&", "|", ":");

    assertThatThrownBy(() -> Messages.autoComment(message))
        .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.INVALID));
  }
}
