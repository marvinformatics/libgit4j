package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;

import java.io.IOException;
import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.nio.BufferUnderflowException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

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

  private static final String PEM_ENCRYPTED_HEADER = "Proc-Type: 4,ENCRYPTED";
  private static final Pattern OPENSSH_KEY =
      Pattern.compile("-----BEGIN OPENSSH PRIVATE KEY-----(.*?)-----END OPENSSH PRIVATE KEY-----", Pattern.DOTALL);
  private static final byte[] OPENSSH_MAGIC = "openssh-key-v1\0".getBytes(StandardCharsets.US_ASCII);
  private static final Pattern PEM_KEY = Pattern.compile(
      "-----BEGIN (RSA |EC |ENCRYPTED )?PRIVATE KEY-----(.+?)-----END (?:RSA |EC |ENCRYPTED )?PRIVATE KEY-----",
      Pattern.DOTALL);
  private static final byte DER_INTEGER = 0x02;
  private static final byte DER_OCTET_STRING = 0x04;
  private static final byte DER_OID = 0x06;
  private static final byte DER_SEQUENCE = 0x30;
  private static final byte DER_EC_PARAMETERS = (byte) 0xA0;
  private static final String RSA_OID = "2a864886f70d010101";
  private static final String EC_PUBLIC_KEY_OID = "2a8648ce3d0201";
  private static final String ED25519_OID = "2b6570";
  private static final String P256_OID = "2a8648ce3d030107";
  private static final String P384_OID = "2b81040022";
  private static final String P521_OID = "2b81040023";
  private static final Set<String> LIBSSH2_EC_CURVE_OIDS = Set.of(P256_OID, P384_OID, P521_OID);
  private static final String OPENSSH_RSA = "ssh-rsa";
  private static final Set<String> LIBSSH2_KEY_TYPES =
      Set.of("ssh-ed25519", "ecdsa-sha2-nistp256", "ecdsa-sha2-nistp384", "ecdsa-sha2-nistp521");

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
    return new SshKey(
        source, privateKeyFile, publicKeyFile, privateKey, Objects.requireNonNull(passphrase, "passphrase"));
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
    return new SshKey(source, privateKeyFile, Objects.requireNonNull(publicKey, "publicKey"), privateKey, passphrase);
  }

  enum KeyFile {
    USABLE,
    NEEDS_PASSPHRASE,
    RSA,
    UNUSABLE
  }

  static KeyFile inspectFile(Path file) {
    String text;
    try {
      text = Files.readString(file, StandardCharsets.US_ASCII);
    } catch (IOException e) {
      return KeyFile.UNUSABLE;
    }
    Matcher pem = PEM_KEY.matcher(text);
    if (pem.find()) {
      return inspectPem(Objects.requireNonNullElse(pem.group(1), ""), pem.group(2));
    }
    Matcher openSsh = OPENSSH_KEY.matcher(text);
    if (!openSsh.find()) {
      return KeyFile.UNUSABLE;
    }
    try {
      ByteBuffer key = ByteBuffer.wrap(Base64.getMimeDecoder().decode(openSsh.group(1)));
      byte[] magic = new byte[OPENSSH_MAGIC.length];
      key.get(magic);
      if (!Arrays.equals(magic, OPENSSH_MAGIC)) {
        return KeyFile.UNUSABLE;
      }
      readString(key);
      String kdf = readString(key);
      readString(key);
      key.getInt();
      String keyType = readString(ByteBuffer.wrap(readBytes(key)));
      if (keyType.equals(OPENSSH_RSA)) {
        return KeyFile.RSA;
      }
      if (!LIBSSH2_KEY_TYPES.contains(keyType)) {
        return KeyFile.UNUSABLE;
      }
      return kdf.equals("none") ? KeyFile.USABLE : KeyFile.NEEDS_PASSPHRASE;
    } catch (IllegalArgumentException | BufferUnderflowException e) {
      return KeyFile.UNUSABLE;
    }
  }

  private static KeyFile inspectPem(String kind, String body) {
    if (kind.equals("RSA ")) {
      return KeyFile.RSA;
    }
    if (kind.equals("ENCRYPTED ") || body.contains(PEM_ENCRYPTED_HEADER)) {
      return KeyFile.NEEDS_PASSPHRASE;
    }
    try {
      ByteBuffer key = derContent(ByteBuffer.wrap(Base64.getMimeDecoder().decode(body.strip())), DER_SEQUENCE);
      return kind.equals("EC ") ? inspectSec1(key) : inspectPkcs8(key);
    } catch (IllegalArgumentException | BufferUnderflowException e) {
      return KeyFile.UNUSABLE;
    }
  }

  private static KeyFile inspectPkcs8(ByteBuffer privateKeyInfo) {
    derContent(privateKeyInfo, DER_INTEGER);
    ByteBuffer algorithm = derContent(privateKeyInfo, DER_SEQUENCE);
    return switch (derOid(algorithm)) {
      case RSA_OID -> KeyFile.RSA;
      case ED25519_OID -> KeyFile.USABLE;
      case EC_PUBLIC_KEY_OID -> libssh2Curve(algorithm);
      default -> KeyFile.UNUSABLE;
    };
  }

  private static KeyFile inspectSec1(ByteBuffer ecPrivateKey) {
    derContent(ecPrivateKey, DER_INTEGER);
    derContent(ecPrivateKey, DER_OCTET_STRING);
    return libssh2Curve(derContent(ecPrivateKey, DER_EC_PARAMETERS));
  }

  private static KeyFile libssh2Curve(ByteBuffer parameters) {
    return LIBSSH2_EC_CURVE_OIDS.contains(derOid(parameters)) ? KeyFile.USABLE : KeyFile.UNUSABLE;
  }

  private static String derOid(ByteBuffer der) {
    ByteBuffer oid = derContent(der, DER_OID);
    byte[] bytes = new byte[oid.remaining()];
    oid.get(bytes);
    return HexFormat.of().formatHex(bytes);
  }

  private static ByteBuffer derContent(ByteBuffer der, byte tag) {
    if (der.get() != tag) {
      throw new IllegalArgumentException("unexpected DER tag");
    }
    int length = der.get() & 0xFF;
    if (length > 0x7F) {
      int lengthOctets = length & 0x7F;
      if (lengthOctets > 3) {
        throw new IllegalArgumentException("DER length too long");
      }
      length = 0;
      for (int octet = 0; octet < lengthOctets; octet++) {
        length = (length << 8) | (der.get() & 0xFF);
      }
    }
    if (length > der.remaining()) {
      throw new BufferUnderflowException();
    }
    ByteBuffer content = der.slice(der.position(), length);
    der.position(der.position() + length);
    return content;
  }

  private static byte[] readBytes(ByteBuffer buffer) {
    int length = buffer.getInt();
    if (length < 0 || length > buffer.remaining()) {
      throw new BufferUnderflowException();
    }
    byte[] bytes = new byte[length];
    buffer.get(bytes);
    return bytes;
  }

  private static String readString(ByteBuffer buffer) {
    return new String(readBytes(buffer), StandardCharsets.US_ASCII);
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
