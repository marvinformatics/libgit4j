package com.marvinformatics.libgit4j;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/** {@code gpg.format=ssh} signing as git does it: {@code ssh-keygen -Y sign -n git -f <key>}. */
final class SshKeygenSigner implements Signer {

  private final Path key;

  SshKeygenSigner(Path key) {
    this.key = key;
  }

  @Override
  public String sign(String content) {
    List<String> command = List.of("ssh-keygen", "-Y", "sign", "-n", "git", "-f", key.toString());
    Process process;
    try {
      process = new ProcessBuilder(command).start();
    } catch (IOException e) {
      throw new UncheckedIOException("Cannot run ssh-keygen", e);
    }
    boolean signed = false;
    try {
      CompletableFuture<String> stderr = readInBackground(process.getErrorStream());
      CompletableFuture<String> stdout = readInBackground(process.getInputStream());
      IOException writeFailure = null;
      try (OutputStream stdin = process.getOutputStream()) {
        stdin.write(content.getBytes(StandardCharsets.UTF_8));
      } catch (IOException e) {
        writeFailure = e;
      }
      String signature = stdout.join();
      String errors = stderr.join();
      if (process.waitFor() != 0 || writeFailure != null) {
        throw new GitException(
            ErrorCode.GENERIC, ErrorClass.SSH, String.join(" ", command) + " failed: " + errors.strip(), writeFailure);
      }
      signed = true;
      return signature;
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw Native.newInterruptCancellationException();
    } finally {
      if (!signed) {
        process.destroy();
      }
    }
  }

  private static CompletableFuture<String> readInBackground(InputStream stream) {
    CompletableFuture<String> read = new CompletableFuture<>();
    Thread.ofVirtual().start(() -> {
      try (stream) {
        read.complete(new String(stream.readAllBytes(), StandardCharsets.UTF_8));
      } catch (IOException e) {
        read.completeExceptionally(new UncheckedIOException(e));
      }
    });
    return read;
  }
}
