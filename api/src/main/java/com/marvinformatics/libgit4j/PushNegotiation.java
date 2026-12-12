package com.marvinformatics.libgit4j;

import java.io.IOException;
import java.util.List;

/**
 * Work to run once a push knows which references it updates and before it sends anything, like
 * git's {@code pre-push} hook; set it with {@link FetchOptions#pushNegotiation} (libgit2 {@code
 * push_negotiation}, git2-rs {@code RemoteCallbacks::push_negotiation}, LibGit2Sharp {@code
 * PushOptions.OnNegotiationCompletedBeforePush}).
 */
@FunctionalInterface
public interface PushNegotiation {

  /**
   * Called once per push attempt, on the pushing thread.
   *
   * @param updates the references the push updates, in libgit2's order
   * @throws IOException or any other exception to abort the push before any object or reference is
   *     sent; {@link Remote#push} then throws a {@link GitException} of code {@link ErrorCode#USER}
   *     and class {@link ErrorClass#CALLBACK} with this exception as its cause
   */
  void beforePush(List<PushUpdate> updates) throws IOException;
}
