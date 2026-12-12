package com.marvinformatics.libgit4j;

import java.nio.file.Path;

/**
 * Signs commit objects, as {@code git commit -S} does through {@code gpg.program} or {@code
 * gpg.ssh.program}; give one to {@link GitBuilder#withSigner} and sign with {@link
 * CommitCommand#signed()}. libgit4j holds no keys: an implementation returns the armored signature
 * of the content it is given.
 */
@FunctionalInterface
public interface Signer {

  /**
   * The detached, armored signature of {@code content}, such as {@code -----BEGIN SSH
   * SIGNATURE-----...}.
   *
   * @param content the commit object to sign, as {@link Repository#commitCreateBuffer} writes it
   */
  String sign(String content);

  /**
   * Signs with {@code ssh-keygen -Y sign -n git -f <key>}, as git does with {@code gpg.format=ssh},
   * so {@code git verify-commit} accepts the result given an allowed signers file. Use an ed25519
   * key, made by {@code ssh-keygen -t ed25519}.
   *
   * @param key the private key, or its public key when the private one is in {@code ssh-agent}
   */
  static Signer ssh(Path key) {
    return new SshKeygenSigner(key);
  }
}
