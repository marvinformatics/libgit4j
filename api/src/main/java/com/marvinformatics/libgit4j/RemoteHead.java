package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;

import java.lang.foreign.MemorySegment;
import java.util.Optional;

/**
 * One reference a remote advertises, as a line of {@code git ls-remote} ({@code git_remote_head},
 * git2-rs {@code RemoteHead}).
 *
 * @param name such as {@code HEAD}, {@code refs/heads/main} or {@code refs/tags/v1^{}}
 * @param id the object it points to
 * @param symrefTarget for a symbolic reference such as {@code HEAD}, the reference it points to, as
 *     {@code git ls-remote --symref} shows it; empty otherwise
 */
public record RemoteHead(String name, Oid id, Optional<String> symrefTarget) {

  static RemoteHead fromNative(MemorySegment head) {
    MemorySegment fields = head.reinterpret(git2().git_remote_head$sizeof());
    return new RemoteHead(
        Native.readCStringOrNull(git2().git_remote_head$name(fields)),
        Native.toOidOrNull(git2().git_remote_head$oid(fields)),
        Optional.ofNullable(Native.readCStringOrNull(git2().git_remote_head$symref_target(fields))));
  }
}
