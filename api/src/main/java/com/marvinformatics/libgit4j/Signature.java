package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Objects;

/**
 * Who made a commit or tag, and when ({@code git_signature}, git2-rs {@code Signature}). It never
 * reads {@code user.name} or {@code user.email}: the caller names the identity. Git keeps whole
 * seconds, so {@code when} is truncated to them.
 *
 * @param name such as {@code Jane Doe}
 * @param email such as {@code jane@example.com}
 * @param when the time and its UTC offset, as {@code git log --format=%ad} shows them
 */
public record Signature(String name, String email, OffsetDateTime when) {

  public Signature {
    Objects.requireNonNull(name, "name");
    Objects.requireNonNull(email, "email");
    when = Objects.requireNonNull(when, "when").truncatedTo(ChronoUnit.SECONDS);
  }

  /** The current time in the system's time zone. */
  public static Signature now(String name, String email) {
    return new Signature(name, email, OffsetDateTime.now());
  }

  static Signature fromNative(MemorySegment signature) {
    MemorySegment fields = signature.reinterpret(git2().git_signature$sizeof());
    MemorySegment when = git2().git_signature$when(fields);
    return new Signature(
        Native.readCStringOrNull(git2().git_signature$name(fields)),
        Native.readCStringOrNull(git2().git_signature$email(fields)),
        OffsetDateTime.ofInstant(
            Instant.ofEpochSecond(git2().git_time$time(when)),
            ZoneOffset.ofTotalSeconds(git2().git_time$offset(when) * 60)));
  }

  MemorySegment toNativeFreedWith(Arena arena) {
    MemorySegment out = Native.allocateOutPointer(arena);
    Native.check(
        git2().git_signature_new(
            out,
            arena.allocateFrom(name),
            arena.allocateFrom(email),
            when.toEpochSecond(),
            when.getOffset().getTotalSeconds() / 60));
    return Native.readPointer(out).reinterpret(arena, signature -> git2().git_signature_free(signature));
  }
}
