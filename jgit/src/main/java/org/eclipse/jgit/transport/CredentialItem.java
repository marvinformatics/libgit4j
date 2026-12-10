package org.eclipse.jgit.transport;

import java.util.Arrays;

public abstract class CredentialItem {

  private final String promptText;

  private final boolean valueSecure;

  public CredentialItem(String promptText, boolean maskValue) {
    this.promptText = promptText;
    this.valueSecure = maskValue;
  }

  public String getPromptText() {
    return promptText;
  }

  public boolean isValueSecure() {
    return valueSecure;
  }

  public abstract void clear();

  public static class StringType extends CredentialItem {

    private String value;

    public StringType(String promptText, boolean maskValue) {
      super(promptText, maskValue);
    }

    @Override
    public void clear() {
      value = null;
    }

    public String getValue() {
      return value;
    }

    public void setValue(String newValue) {
      value = newValue;
    }
  }

  public static class CharArrayType extends CredentialItem {

    private char[] value;

    public CharArrayType(String promptText, boolean maskValue) {
      super(promptText, maskValue);
    }

    @Override
    public void clear() {
      if (value != null) {
        Arrays.fill(value, (char) 0);
        value = null;
      }
    }

    public char[] getValue() {
      return value;
    }

    public void setValue(char[] newValue) {
      clear();
      if (newValue != null) {
        value = newValue.clone();
      }
    }

    public void setValueNoCopy(char[] newValue) {
      value = newValue;
    }
  }

  public static class YesNoType extends CredentialItem {

    private boolean value;

    public YesNoType(String promptText) {
      super(promptText, false);
    }

    @Override
    public void clear() {
      value = false;
    }

    public boolean getValue() {
      return value;
    }

    public void setValue(boolean newValue) {
      value = newValue;
    }
  }

  public static class Username extends StringType {

    public Username() {
      super("Username", false);
    }
  }

  public static class Password extends CharArrayType {

    public Password() {
      super("Password", true);
    }

    public Password(String msg) {
      super(msg, true);
    }
  }
}
