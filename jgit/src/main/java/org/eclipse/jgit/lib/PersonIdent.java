package org.eclipse.jgit.lib;

import java.io.Serializable;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Objects;
import org.eclipse.jgit.util.SystemReader;

public class PersonIdent implements Serializable {

  private static final long serialVersionUID = 1L;

  private final String name;

  private final String emailAddress;

  private final Instant when;

  private final ZoneId tzOffset;

  public PersonIdent(PersonIdent pi) {
    this(pi.name, pi.emailAddress, pi.when, pi.tzOffset);
  }

  public PersonIdent(String aName, String aEmailAddress) {
    this(aName, aEmailAddress, SystemReader.getInstance().now());
  }

  public PersonIdent(PersonIdent pi, Instant aWhen, ZoneId zoneId) {
    this(pi.name, pi.emailAddress, aWhen, zoneId);
  }

  public PersonIdent(PersonIdent pi, Instant aWhen) {
    this(pi.name, pi.emailAddress, aWhen, pi.tzOffset);
  }

  public PersonIdent(String aName, String aEmailAddress, Instant aWhen, ZoneId zoneId) {
    if (aName == null) {
      throw new IllegalArgumentException("Name of PersonIdent must not be null.");
    }
    if (aEmailAddress == null) {
      throw new IllegalArgumentException("E-mail address of PersonIdent must not be null.");
    }
    name = aName;
    emailAddress = aEmailAddress;
    when = aWhen.truncatedTo(ChronoUnit.MILLIS);
    tzOffset = zoneId;
  }

  private PersonIdent(String aName, String aEmailAddress, Instant aWhen) {
    this(aName, aEmailAddress, aWhen, SystemReader.getInstance().getTimeZoneAt(aWhen));
  }

  public String getName() {
    return name;
  }

  public String getEmailAddress() {
    return emailAddress;
  }

  public Instant getWhenAsInstant() {
    return when;
  }

  public ZoneId getZoneId() {
    return tzOffset;
  }

  public ZoneOffset getZoneOffset() {
    return tzOffset.getRules().getOffset(when);
  }

  @Override
  public int hashCode() {
    return Objects.hash(name, emailAddress, when.getEpochSecond());
  }

  @Override
  public boolean equals(Object o) {
    return o instanceof PersonIdent p
        && name.equals(p.name)
        && emailAddress.equals(p.emailAddress)
        && when.getEpochSecond() == p.when.getEpochSecond();
  }

  @Override
  public String toString() {
    return "PersonIdent[" + name + ", " + emailAddress + ", " + when + " " + getZoneOffset() + "]";
  }
}
