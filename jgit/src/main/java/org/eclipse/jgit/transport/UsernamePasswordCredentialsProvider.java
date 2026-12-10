package org.eclipse.jgit.transport;

import java.util.Arrays;
import org.eclipse.jgit.errors.UnsupportedCredentialItem;

public class UsernamePasswordCredentialsProvider extends CredentialsProvider {

  private String username;

  private char[] password;

  public UsernamePasswordCredentialsProvider(String username, String password) {
    this(username, password.toCharArray());
  }

  public UsernamePasswordCredentialsProvider(String username, char[] password) {
    this.username = username;
    this.password = password;
  }

  @Override
  public boolean isInteractive() {
    return false;
  }

  @Override
  public boolean supports(CredentialItem... items) {
    for (CredentialItem item : items) {
      if (!(item instanceof CredentialItem.Username)
          && !(item instanceof CredentialItem.Password)
          && !(item instanceof CredentialItem.StringType
              && item.getPromptText().startsWith("Password: "))) {
        return false;
      }
    }
    return true;
  }

  @Override
  public boolean get(URIish uri, CredentialItem... items) throws UnsupportedCredentialItem {
    for (CredentialItem item : items) {
      switch (item) {
        case CredentialItem.Username u -> u.setValue(username);
        case CredentialItem.Password p -> p.setValue(password);
        case CredentialItem.StringType s when s.getPromptText().startsWith("Password: ") ->
            s.setValue(new String(password));
        default -> throw new UnsupportedCredentialItem(uri, item.getClass().getName() + ":" + item.getPromptText());
      }
    }
    return true;
  }

  public void clear() {
    username = null;
    if (password != null) {
      Arrays.fill(password, (char) 0);
      password = null;
    }
  }
}
