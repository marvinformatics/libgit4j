package org.eclipse.jgit.revwalk;

import org.eclipse.jgit.lib.AnyObjectId;

public class RevCommit extends RevObject {

  private static final long serialVersionUID = 1L;

  private String message = "";

  protected RevCommit(AnyObjectId id) {
    super(id);
  }

  protected void setMessage(String fullMessage) {
    message = fullMessage;
  }

  public final String getFullMessage() {
    return message;
  }

  public final String getShortMessage() {
    int end = message.indexOf("\n\n");
    String paragraph = end < 0 ? message : message.substring(0, end);
    return paragraph.strip().replace('\n', ' ');
  }

  @Override
  public String toString() {
    return "commit " + name();
  }
}
