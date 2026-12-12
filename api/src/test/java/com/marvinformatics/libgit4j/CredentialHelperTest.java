package com.marvinformatics.libgit4j;

import static org.assertj.core.api.Assertions.assertThat;

import com.marvinformatics.libgit4j.CredentialHelper.Credential;
import org.junit.jupiter.api.Test;

/** Checks how {@link CredentialHelper} reads git's answer and what it refuses to ask. */
class CredentialHelperTest {

  @Test
  void readsTheUsernameAndPasswordOfGitsAnswer() {
    String answer = "protocol=https\nhost=example.com\nusername=jane\npassword=s3cret=token\ncapability[]=authtype\n";

    assertThat(CredentialHelper.parse(answer)).contains(new Credential("jane", "s3cret=token"));
    assertThat(CredentialHelper.parse("protocol=https\nhost=example.com\nusername=jane\n")).isEmpty();
  }

  @Test
  void neverShowsThePassword() {
    assertThat(new Credential("jane", "s3cret")).hasToString("Credential[username=jane, password=***]");
  }

  @Test
  void asksNothingForAUrlOrUsernameThatWouldAddALineToTheRequest() {
    assertThat(CredentialHelper.fill("https://example.com/\nhost=evil.example", null)).isEmpty();
    assertThat(CredentialHelper.fill("https://example.com/repo.git", "jane\npassword=x")).isEmpty();
  }
}
