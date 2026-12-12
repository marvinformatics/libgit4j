package com.marvinformatics.libgit4j;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * What {@link Git#push(PushOptions)} pushes where, beyond plain {@code git push}: the remote, the
 * refspecs, {@code --force} and the {@link FetchOptions}. Each setter returns this object, to chain.
 */
public final class PushOptions {

  private final List<String> refspecs = new ArrayList<>();
  private String remote;
  private boolean force;
  private FetchOptions fetchOptions;

  /** {@code <remote>}: pushes there, the current branch under its own name unless refspecs are given. */
  public PushOptions remote(String remote) {
    this.remote = Objects.requireNonNull(remote, "remote");
    return this;
  }

  /**
   * {@code <refspec>...}, such as {@code main}, {@code main:release} or {@code refs/tags/v1}; a
   * name without {@code refs/} is a branch, and a leading {@code +}, as in {@code +main:release},
   * forces that refspec alone. {@code HEAD} pushes the current branch under its own name, and
   * {@code HEAD:main} pushes the commit HEAD points to, detached or not.
   */
  public PushOptions refspecs(String... refspecs) {
    this.refspecs.addAll(List.of(refspecs));
    return this;
  }

  /** {@code --force}: updates the remote branches even when that loses commits. */
  public PushOptions force() {
    force = true;
    return this;
  }

  /** Credentials, retries, logging and push options for this push, instead of the {@link Git}'s. */
  public PushOptions fetchOptions(FetchOptions fetchOptions) {
    this.fetchOptions = Objects.requireNonNull(fetchOptions, "fetchOptions");
    return this;
  }

  String remote() {
    return remote;
  }

  List<String> refspecs() {
    return List.copyOf(refspecs);
  }

  boolean isForce() {
    return force;
  }

  FetchOptions fetchOptions() {
    return fetchOptions;
  }
}
