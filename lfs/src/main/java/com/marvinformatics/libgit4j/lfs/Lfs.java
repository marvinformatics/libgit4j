package com.marvinformatics.libgit4j.lfs;

import com.marvinformatics.libgit4j.ErrorCode;
import com.marvinformatics.libgit4j.Extension;
import com.marvinformatics.libgit4j.GitException;
import com.marvinformatics.libgit4j.Libgit4j;
import com.marvinformatics.libgit4j.PushContext;
import java.io.IOException;

/**
 * Git LFS for libgit4j. Having {@code libgit4j-lfs} on the class path or module path is enough:
 * libgit4j finds this extension when libgit2 starts, registers the {@code lfs} filter that
 * gitattributes' {@code filter=lfs} selects, and uploads LFS objects before each push sends its
 * references. {@link #register()} is only for class loaders {@code ServiceLoader} does not search.
 *
 * <p>Objects are kept where git-lfs keeps them, under {@code .git/lfs/objects}, so git-lfs and
 * libgit4j can share a repository. The server is found like git-lfs finds it ({@code lfs.url},
 * {@code remote.<name>.lfsurl}, {@code .lfsconfig}, else {@code <remote url>.git/info/lfs}) and gets
 * the operation's {@code FetchOptions.credentials} when it has the same origin as the Git remote.
 */
public final class Lfs implements Extension {

  /** The filter name gitattributes select Git LFS with: {@code *.bin filter=lfs}. */
  public static final String FILTER_NAME = "lfs";

  /** Used by {@code ServiceLoader}; call {@link #register()} instead. */
  public Lfs() {}

  /**
   * Starts Git LFS when {@code ServiceLoader} cannot find it; does nothing if it has started.
   *
   * @throws GitException {@link ErrorCode#EXISTS} if another filter named {@code lfs} is registered
   */
  public static void register() {
    Libgit4j.registerExtension(new Lfs());
  }

  @Override
  public void start() {
    Libgit4j.registerFilter(FILTER_NAME, new LfsFilter());
  }

  @Override
  public void beforePush(PushContext push) throws IOException {
    PrePush.upload(push);
  }
}
