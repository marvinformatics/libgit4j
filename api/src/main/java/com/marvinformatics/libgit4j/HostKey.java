package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;
import static java.lang.foreign.ValueLayout.JAVA_BYTE;

import java.lang.foreign.MemorySegment;
import java.util.Arrays;
import java.util.Base64;
import java.util.Objects;
import java.util.Optional;

/**
 * The host key an SSH server presented ({@code git_cert_hostkey}, git2-rs {@code CertHostkey}), for
 * a {@link FetchOptions#hostKeyCheck host key check}.
 *
 * @param host the host name or address the URL names
 * @param type the key's algorithm
 * @param key the key in the SSH wire format that {@code known_hosts} encodes in base64
 * @param sha256 the key's SHA-256 hash, which {@link #fingerprint()} shows, or empty when libgit2
 *     reported none
 * @param knownHost whether a line of {@code ~/.ssh/known_hosts} matches this host and key, libgit2's
 *     own verdict
 */
public record HostKey(String host, Type type, byte[] key, byte[] sha256, boolean knownHost) {

  /** A host key algorithm ({@code git_cert_ssh_raw_type_t}). */
  public enum Type {
    /** {@code ssh-ed25519}. */
    ED25519,
    /** {@code ecdsa-sha2-nistp256}. */
    ECDSA_256,
    /** {@code ecdsa-sha2-nistp384}. */
    ECDSA_384,
    /** {@code ecdsa-sha2-nistp521}. */
    ECDSA_521,
    /**
     * The {@code ssh-rsa} key type, whose signatures must be {@code rsa-sha2-256} or {@code
     * rsa-sha2-512}; a server that signs only with SHA-1 {@code ssh-rsa} is refused.
     */
    RSA,
    /** A type libgit2 does not name. */
    UNKNOWN;

    static Type fromLibgit2(int rawType) {
      if (rawType == git2().GIT_CERT_SSH_RAW_TYPE_KEY_ED25519()) {
        return ED25519;
      } else if (rawType == git2().GIT_CERT_SSH_RAW_TYPE_KEY_ECDSA_256()) {
        return ECDSA_256;
      } else if (rawType == git2().GIT_CERT_SSH_RAW_TYPE_KEY_ECDSA_384()) {
        return ECDSA_384;
      } else if (rawType == git2().GIT_CERT_SSH_RAW_TYPE_KEY_ECDSA_521()) {
        return ECDSA_521;
      } else if (rawType == git2().GIT_CERT_SSH_RAW_TYPE_RSA()) {
        return RSA;
      }
      return UNKNOWN;
    }
  }

  /** A host key, holding copies of the arrays. */
  public HostKey {
    key = key.clone();
    sha256 = sha256.clone();
  }

  @Override
  public byte[] key() {
    return key.clone();
  }

  @Override
  public byte[] sha256() {
    return sha256.clone();
  }

  @Override
  public boolean equals(Object other) {
    return other instanceof HostKey that
        && host.equals(that.host)
        && type == that.type
        && Arrays.equals(key, that.key)
        && Arrays.equals(sha256, that.sha256)
        && knownHost == that.knownHost;
  }

  @Override
  public int hashCode() {
    return Objects.hash(host, type, Arrays.hashCode(key), Arrays.hashCode(sha256), knownHost);
  }

  @Override
  public String toString() {
    return type + " host key " + fingerprint().orElse("without a SHA-256 fingerprint") + " of " + host
        + (knownHost ? ", in known_hosts" : "");
  }

  /**
   * The fingerprint as {@code ssh-keygen -l} shows it, such as {@code
   * SHA256:nThbg6kXUpJWGl7E1IGOCspRomTxdCARLviKw6E5SY8}, or empty when libgit2 reported no SHA-256
   * hash, as git2-rs's {@code hostkey_sha256()} is {@code None} then.
   */
  public Optional<String> fingerprint() {
    if (sha256.length == 0) {
      return Optional.empty();
    }
    return Optional.of("SHA256:" + Base64.getEncoder().withoutPadding().encodeToString(sha256));
  }

  static HostKey fromNative(MemorySegment cert, String host, boolean knownHost) {
    MemorySegment hostKey = cert.reinterpret(git2().git_cert_hostkey$sizeof());
    int types = git2().git_cert_hostkey$type(hostKey);
    byte[] key = new byte[0];
    if ((types & git2().GIT_CERT_SSH_RAW()) != 0) {
      key =
          git2().git_cert_hostkey$hostkey(hostKey)
              .reinterpret(git2().git_cert_hostkey$hostkey_len(hostKey))
              .toArray(JAVA_BYTE);
    }
    byte[] sha256 = new byte[0];
    if ((types & git2().GIT_CERT_SSH_SHA256()) != 0) {
      sha256 = git2().git_cert_hostkey$hash_sha256(hostKey).toArray(JAVA_BYTE);
    }
    return new HostKey(
        host, Type.fromLibgit2(git2().git_cert_hostkey$raw_type(hostKey)), key, sha256, knownHost);
  }
}
