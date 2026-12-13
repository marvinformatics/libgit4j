package com.marvinformatics.libgit4j.it;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.PublicKey;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CopyOnWriteArraySet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.apache.sshd.common.NamedFactory;
import org.apache.sshd.common.config.keys.KeyUtils;
import org.apache.sshd.common.config.keys.writer.openssh.OpenSSHKeyEncryptionContext;
import org.apache.sshd.common.config.keys.writer.openssh.OpenSSHKeyPairResourceWriter;
import org.apache.sshd.common.keyprovider.KeyPairProvider;
import org.apache.sshd.common.signature.BuiltinSignatures;
import org.apache.sshd.common.signature.Signature;
import org.apache.sshd.server.Environment;
import org.apache.sshd.server.ExitCallback;
import org.apache.sshd.server.SshServer;
import org.apache.sshd.server.channel.ChannelSession;
import org.apache.sshd.server.command.Command;

/**
 * Serves the bare repositories under a root over SSH on an ephemeral port of 127.0.0.1, running
 * {@code git upload-pack} and {@code git receive-pack} for the commands clients send, and accepting
 * only the public keys {@link #authorize authorized} for {@link #USER}.
 */
final class SshGitServer implements AutoCloseable {

  static final String USER = "git";

  private static final Pattern GIT_COMMAND = Pattern.compile("git[- ](upload-pack|receive-pack) '/?([^'/][^']*)'");

  private final Path root;
  private final SshServer server;
  private final Set<PublicKey> authorizedKeys = new CopyOnWriteArraySet<>();
  private final List<String> passwordAttempts = new CopyOnWriteArrayList<>();
  private final List<Process> gitProcesses = new CopyOnWriteArrayList<>();
  private volatile String acceptedPassword;

  SshGitServer(Path root, KeyPair hostKey) throws IOException {
    this(root, hostKey, null);
  }

  /** A server whose host key signs only with {@code signatures}, such as SHA-1 {@code ssh-rsa}. */
  SshGitServer(Path root, KeyPair hostKey, List<NamedFactory<Signature>> signatures) throws IOException {
    this.root = root;
    server = SshServer.setUpDefaultServer();
    server.setHost(InetAddress.getLoopbackAddress().getHostAddress());
    server.setPort(0);
    server.setKeyPairProvider(KeyPairProvider.wrap(hostKey));
    if (signatures != null) {
      server.setSignatureFactories(signatures);
    }
    server.setPublickeyAuthenticator((user, key, session) ->
        USER.equals(user) && authorizedKeys.stream().anyMatch(authorized -> KeyUtils.compareKeys(authorized, key)));
    server.setPasswordAuthenticator((user, password, session) -> {
      passwordAttempts.add(user);
      return USER.equals(user) && password.equals(acceptedPassword);
    });
    server.setCommandFactory((channel, command) -> new GitCommand(command));
    server.start();
  }

  static List<NamedFactory<Signature>> sha1RsaOnly() {
    return List.of(BuiltinSignatures.rsa);
  }

  /** ed25519 for the host key, and only {@code rsa-sha2-256}/{@code 512} for RSA client keys. */
  static List<NamedFactory<Signature>> sha2Only() {
    return List.of(BuiltinSignatures.ed25519, BuiltinSignatures.rsaSHA256, BuiltinSignatures.rsaSHA512);
  }

  void authorize(PublicKey key) {
    authorizedKeys.add(key);
  }

  /** Accepts this password for {@link #USER}; without one, the server offers passwords but accepts none. */
  void acceptPassword(String password) {
    acceptedPassword = password;
  }

  /** The users that tried a password. */
  List<String> passwordAttempts() {
    return List.copyOf(passwordAttempts);
  }

  /** Writes {@code key} as an OpenSSH private key file, encrypted with AES-256 if a passphrase is given. */
  static void writePrivateKey(KeyPair key, String passphrase, Path file) throws IOException, GeneralSecurityException {
    OpenSSHKeyEncryptionContext encryption = null;
    if (passphrase != null) {
      encryption = new OpenSSHKeyEncryptionContext();
      encryption.setCipherName("AES");
      encryption.setCipherType("256");
      encryption.setPassword(passphrase);
    }
    Files.createDirectories(file.getParent());
    try (OutputStream out = Files.newOutputStream(file)) {
      OpenSSHKeyPairResourceWriter.INSTANCE.writePrivateKey(key, "libgit4j", encryption, out);
    }
  }

  int port() {
    return server.getPort();
  }

  String url(String repository) {
    return "ssh://" + USER + "@127.0.0.1:" + port() + "/" + repository;
  }

  @Override
  public void close() throws IOException {
    server.stop(true);
    for (Process process : gitProcesses) {
      List<ProcessHandle> tree = Stream.concat(process.descendants(), Stream.of(process.toHandle())).toList();
      tree.forEach(ProcessHandle::destroyForcibly);
      tree.forEach(running -> running.onExit().join());
    }
  }

  private final class GitCommand implements Command {

    private final String command;
    private InputStream in;
    private OutputStream out;
    private OutputStream err;
    private ExitCallback exit;

    GitCommand(String command) {
      this.command = command;
    }

    @Override
    public void setInputStream(InputStream in) {
      this.in = in;
    }

    @Override
    public void setOutputStream(OutputStream out) {
      this.out = out;
    }

    @Override
    public void setErrorStream(OutputStream err) {
      this.err = err;
    }

    @Override
    public void setExitCallback(ExitCallback exit) {
      this.exit = exit;
    }

    @Override
    public void start(ChannelSession channel, Environment env) throws IOException {
      Matcher matcher = GIT_COMMAND.matcher(command);
      Path repository = matcher.matches() ? root.resolve(matcher.group(2)).normalize() : null;
      if (repository == null || !repository.startsWith(root)) {
        exit.onExit(1, "unsupported command: " + command);
        return;
      }
      ProcessBuilder builder = new ProcessBuilder("git", matcher.group(1), repository.toString());
      builder.environment().putAll(GitCli.isolatedEnv());
      Process process = builder.start();
      gitProcesses.add(process);
      Thread.ofVirtual().start(() -> copyThenClose(in, process.getOutputStream()));
      Thread.ofVirtual().start(() -> copyThenClose(process.getErrorStream(), err));
      Thread.ofVirtual().start(() -> {
        copyThenClose(process.getInputStream(), out);
        try {
          exit.onExit(process.waitFor());
        } catch (InterruptedException e) {
          Thread.currentThread().interrupt();
        }
      });
    }

    @Override
    public void destroy(ChannelSession channel) {}

    private static void copyThenClose(InputStream from, OutputStream to) {
      byte[] buffer = new byte[8192];
      try (from; to) {
        for (int read; (read = from.read(buffer)) >= 0; ) {
          to.write(buffer, 0, read);
          to.flush();
        }
      } catch (IOException closedByThePeer) {
      }
    }
  }
}
