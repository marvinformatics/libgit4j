package org.eclipse.jgit.transport;

public enum TagOpt {
  AUTO_FOLLOW(""),
  NO_TAGS("--no-tags"),
  FETCH_TAGS("--tags");

  private final String option;

  TagOpt(String option) {
    this.option = option;
  }

  public String option() {
    return option;
  }

  public static TagOpt fromOption(String o) {
    if (o == null || o.isEmpty()) {
      return AUTO_FOLLOW;
    }
    for (TagOpt tagOpt : values()) {
      if (tagOpt.option().equals(o)) {
        return tagOpt;
      }
    }
    throw new IllegalArgumentException("Invalid tag option: " + o);
  }
}
