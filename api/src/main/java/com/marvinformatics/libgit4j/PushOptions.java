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

  /**
   * {@code <remote>}: pushes there, the current branch under its own name unless refspecs are given.
   * When it is the remote the branch tracks, the upstream must have the branch's name, as {@code
   * push.default=simple} requires.
   */
  public PushOptions remote(String remote) {
    this.remote = Objects.requireNonNull(remote, "remote");
    return this;
  }

  /**
   * {@code <refspec>...}, such as {@code main}, {@code main:release}, {@code v1.0} or {@code
   * refs/tags/v1}. A source without {@code refs/} is found as git finds it: {@code refs/<name>},
   * then a tag, then a branch, then a remote-tracking branch. A destination without {@code refs/} is
   * a tag when the source is a tag and a branch when it is a branch or {@code HEAD}; for any other
   * source it must be a full name, as git requires. A leading {@code +}, as in {@code
   * +main:release}, forces that refspec alone. {@code HEAD} pushes the current branch under its own
   * name, and {@code HEAD:main} pushes the commit HEAD points to, detached or not. Unlike git, a
   * source must be a reference: a commit id or a revision expression such as {@code main~1} fails
   * with {@link ErrorCode#INVALID}.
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

  /**
   * Credentials, retries, logging and push options for this push, instead of the {@link Git}'s; a
   * {@link Git} that uses the credential helper still asks it when these set no credentials.
   */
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
