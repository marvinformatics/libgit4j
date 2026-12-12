package com.marvinformatics.libgit4j.it;

import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.lang.ProcessBuilder.Redirect;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Signs and verifies with {@code ssh-keygen -Y} under the {@code git} namespace, as git does with
 * {@code gpg.format=ssh}, using an ed25519 key it generates for the test.
 */
final class SshSigner {

  private static final String IDENTITY = "libgit4j@example.invalid";

  private final Path key;
  private final Path allowedSigners;

  private SshSigner(Path key, Path allowedSigners) {
    this.key = key;
    this.allowedSigners = allowedSigners;
  }

  static SshSigner generate(Path directory) {
    Path key = directory.resolve("signing-key");
    sshKeygen(new byte[0], "-q", "-t", "ed25519", "-N", "", "-C", IDENTITY, "-f", key.toString());
    try {
      Path allowedSigners = directory.resolve("allowed-signers");
      Files.writeString(allowedSigners, IDENTITY + " " + Files.readString(directory.resolve("signing-key.pub")));
      return new SshSigner(key, allowedSigners);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  Path key() {
    return key;
  }

  String[] gitConfig() {
    return new String[] {
      "-c", "gpg.format=ssh",
      "-c", "user.signingkey=" + key,
      "-c", "gpg.ssh.allowedSignersFile=" + allowedSigners
    };
  }

  String sign(String content) {
    return sshKeygen(content.getBytes(StandardCharsets.UTF_8), "-Y", "sign", "-n", "git", "-f", key.toString());
  }

  boolean verifies(byte[] data, String signature) {
    try {
      Path file = Files.createTempFile(key.getParent(), "signature", ".sig");
      Files.writeString(file, signature);
      sshKeygen(
          data, "-Y", "verify", "-n", "git", "-f", allowedSigners.toString(), "-I", IDENTITY, "-s", file.toString());
      return true;
    } catch (IllegalStateException refused) {
      return false;
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private static String sshKeygen(byte[] input, String... args) {
    List<String> command = new ArrayList<>(List.of("ssh-keygen"));
    command.addAll(List.of(args));
    try {
      Process process = new ProcessBuilder(command).redirectError(Redirect.INHERIT).start();
      try (OutputStream stdin = process.getOutputStream()) {
        stdin.write(input);
      }
      String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
      if (process.waitFor() != 0) {
        throw new IllegalStateException(command + " failed");
      }
      return output;
    } catch (IOException e) {
      throw new UncheckedIOException("Cannot run " + command, e);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException("Interrupted running " + command, e);
    }
  }
}
