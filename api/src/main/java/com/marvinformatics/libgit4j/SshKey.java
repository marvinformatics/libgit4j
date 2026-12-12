package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.nio.file.Path;
import java.util.Objects;

/**
 * An SSH key to authenticate with: a private key file, a private key held in memory, or the keys of
 * the running ssh-agent ({@code git_credential_ssh_key_new}, {@code
 * git_credential_ssh_key_memory_new}, {@code git_credential_ssh_key_from_agent}; git2-rs {@code
 * Cred::ssh_key}, {@code Cred::ssh_key_from_memory}, {@code Cred::ssh_key_from_agent}).
 *
 * <p>Keys may be ed25519, ECDSA or RSA; prefer ed25519. RSA keys sign with SHA-2 ({@code
 * rsa-sha2-256}/{@code 512}), never SHA-1. {@link #toString()} never shows a key or passphrase.
 */
public final class SshKey {

  private enum Source {
    FILE,
    MEMORY,
    AGENT
  }

  private final Source source;
  private final Path privateKeyFile;
  private final Path publicKeyFile;
  private final String privateKey;
  private final String passphrase;

  private SshKey(Source source, Path privateKeyFile, Path publicKeyFile, String privateKey, String passphrase) {
    this.source = source;
    this.privateKeyFile = privateKeyFile;
    this.publicKeyFile = publicKeyFile;
    this.privateKey = privateKey;
    this.passphrase = passphrase;
  }

  /**
   * A private key file, such as {@code ~/.ssh/id_ed25519}, in OpenSSH or PEM format. The public key
   * is derived from it.
   */
  public static SshKey fromFile(Path privateKey) {
    return new SshKey(Source.FILE, Objects.requireNonNull(privateKey, "privateKey"), null, null, null);
  }

  /** A private key in OpenSSH or PEM format, such as one read from a secret store. */
  public static SshKey fromMemory(String privateKey) {
    return new SshKey(Source.MEMORY, null, null, Objects.requireNonNull(privateKey, "privateKey"), null);
  }

  /** The keys the running ssh-agent offers, through {@code SSH_AUTH_SOCK} or, on Windows, its pipe. */
  public static SshKey fromAgent() {
    return new SshKey(Source.AGENT, null, null, null, null);
  }

  /**
   * This key, decrypted with a passphrase.
   *
   * @throws IllegalStateException for {@link #fromAgent()}, whose keys the agent decrypts
   */
  public SshKey passphrase(String passphrase) {
    if (source == Source.AGENT) {
      throw new IllegalStateException("ssh-agent keys take no passphrase");
    }
    return new SshKey(source, privateKeyFile, publicKeyFile, privateKey, Objects.requireNonNull(passphrase));
  }

  /**
   * This key file with its public key file, for a private key format the public key cannot be
   * derived from.
   *
   * @throws IllegalStateException unless this key is a {@link #fromFile(Path)}
   */
  public SshKey publicKey(Path publicKey) {
    if (source != Source.FILE) {
      throw new IllegalStateException("only a key file takes a public key file");
    }
    return new SshKey(source, privateKeyFile, Objects.requireNonNull(publicKey), privateKey, passphrase);
  }

  int newCredential(Arena arena, MemorySegment out, String username) {
    MemorySegment user = arena.allocateFrom(username);
    MemorySegment secretPassphrase = secret(arena, passphrase);
    MemorySegment secretKey = secret(arena, privateKey);
    try {
      return switch (source) {
        case AGENT -> git2().git_credential_ssh_key_from_agent(out, user);
        case FILE ->
            git2().git_credential_ssh_key_new(
                out,
                user,
                publicKeyFile == null ? MemorySegment.NULL : arena.allocateFrom(publicKeyFile.toString()),
                arena.allocateFrom(privateKeyFile.toString()),
                secretPassphrase);
        case MEMORY ->
            git2().git_credential_ssh_key_memory_new(out, user, MemorySegment.NULL, secretKey, secretPassphrase);
      };
    } finally {
      erase(secretPassphrase);
      erase(secretKey);
    }
  }

  private static void erase(MemorySegment secret) {
    if (!secret.equals(MemorySegment.NULL)) {
      secret.fill((byte) 0);
    }
  }

  private static MemorySegment secret(Arena arena, String value) {
    return value == null ? MemorySegment.NULL : arena.allocateFrom(value);
  }

  @Override
  public String toString() {
    return switch (source) {
      case AGENT -> "the ssh-agent's keys";
      case FILE -> "the key file " + privateKeyFile;
      case MEMORY -> "a key from memory";
    };
  }
}
