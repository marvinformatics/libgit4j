package com.marvinformatics.libgit4j;

import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;

/** {@code gpg.format=ssh} signing as git does it: {@code ssh-keygen -Y sign -n git -f <key>}. */
final class SshKeygenSigner implements Signer {

  private final Path key;

  SshKeygenSigner(Path key) {
    this.key = key;
  }

  @Override
  public String sign(String content) {
    List<String> command = List.of("ssh-keygen", "-Y", "sign", "-n", "git", "-f", key.toString());
    try {
      Process process = new ProcessBuilder(command).start();
      try (OutputStream stdin = process.getOutputStream()) {
        stdin.write(content.getBytes(StandardCharsets.UTF_8));
      }
      String signature = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
      String errors = new String(process.getErrorStream().readAllBytes(), StandardCharsets.UTF_8);
      if (process.waitFor() != 0) {
        throw new GitException(
            ErrorCode.GENERIC, ErrorClass.SSH, String.join(" ", command) + " failed: " + errors.strip(), false);
      }
      return signature;
    } catch (IOException e) {
      throw new UncheckedIOException("Cannot run ssh-keygen", e);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw Native.newInterruptCancellationException();
    }
  }
}
