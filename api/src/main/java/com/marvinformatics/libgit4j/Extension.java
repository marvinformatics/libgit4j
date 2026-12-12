package com.marvinformatics.libgit4j;

import java.io.IOException;

/**
 * Extends every repository of the process, the way {@code libgit4j-lfs} adds Git LFS. libgit4j finds
 * implementations with {@code ServiceLoader} when libgit2 starts, so adding a jar that
 * provides one is enough; {@link Libgit4j#registerExtension} registers one explicitly.
 */
public interface Extension {

  /**
   * Called once, when libgit2 starts or when the extension is registered, for example to {@link
   * Libgit4j#registerFilter register filters}. If it throws, the libgit4j call that started it throws
   * an {@link IllegalStateException} naming this class, with the exception as its cause. For an
   * extension found by {@code ServiceLoader}, every later call throws it too: libgit4j never runs
   * without an extension it found.
   */
  default void start() {}

  /**
   * Called by every {@link Remote#push} on the pushing thread, after {@link
   * FetchOptions#pushNegotiation}, once the push knows which references it updates and before it
   * sends anything.
   *
   * @throws IOException or any other exception to abort the push, which then throws a {@link
   *     GitException} of code {@link ErrorCode#USER} and class {@link ErrorClass#CALLBACK} with this
   *     exception as its cause
   */
  default void beforePush(PushContext push) throws IOException {}
}
