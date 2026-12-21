package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;
import static java.lang.foreign.ValueLayout.ADDRESS;
import static java.lang.foreign.ValueLayout.JAVA_BYTE;

import com.marvinformatics.libgit4j.CredentialHelper.Credential;
import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.function.Function;
import java.util.function.Predicate;

/** The upcalls libgit2 makes during one network call, and the check of that call's result. */
final class RemoteCallbacks {

  private static final int UNAUTHORIZED = 401;
  private static final int PROXY_AUTHENTICATION_REQUIRED = 407;
  private static final String WINHTTP_CERTIFICATE_DETAIL = "user cancelled certificate check";
  private static final List<String> AUTHENTICATION_MESSAGES =
      List.of(
          "too many redirects or authentication replays",
          "authentication required but no callback set",
          "requires authentication that we do not support",
          "unexpected authentication failure",
          "failed to respond to authentication challenge",
          "could not find appropriate mechanism for credentials",
          "authentication is not supported",
          "invalid authentication scheme",
          "ntlm authentication failed",
          "ntlm challenge failed");

  private final Arena arena;
  private final NetworkOperationRunner runner;
  private final FetchOptions options;
  private final String credentialUrl;
  private final StringBuilder remoteLine = new StringBuilder();
  private boolean remoteLineContinues;
  private final List<String> rejectedReferences = new ArrayList<>();
  private final Map<String, Integer> credentialAttemptsByOrigin = new HashMap<>();
  private String sentUsername;
  private String helperUrl;
  private Credential helperAnswer;
  private Credential sentFromHelper;
  private String rejectedUrl;
  private String refusedUrl;
  private String unansweredUrl;
  private boolean urlHasPassword;
  private List<SshKey> sshKeys;
  private List<String> skippedSshKeys = List.of();
  private int sshKeyAttempts;
  private String sshUser;
  private String sshUnauthenticatedUrl;
  private String sshUserMismatchUrl;
  private HostKey untrustedHostKey;
  private String invalidTlsCertificateHost;
  private boolean connecting;
  private boolean reachedServer;
  private boolean cancelled;
  private Throwable failure;

  RemoteCallbacks(
      Arena arena, NetworkOperationRunner runner, FetchOptions options, String credentialUrl) {
    this.arena = arena;
    this.runner = runner;
    this.options = options;
    this.credentialUrl = credentialUrl;
  }

  MemorySegment fetchOptions(MemorySegment fetchOptions) {
    Native.check(
        git2().git_fetch_options_init(fetchOptions, git2().GIT_FETCH_OPTIONS_VERSION()));
    git2().git_fetch_options$depth(fetchOptions, options.depth());
    git2().git_fetch_options$download_tags(fetchOptions, options.downloadTagsLibgit2Value());
    git2().git_fetch_options$prune(fetchOptions, options.pruneLibgit2Value());
    installCallbacks(git2().git_fetch_options$callbacks(fetchOptions));
    // TODO: libgit2's Windows transport follows only redirects to https://; libgit4j may follow
    // plain-http redirects there in a future version.
    if (options.username() != null) {
      git2().git_fetch_options$follow_redirects(fetchOptions, git2().GIT_REMOTE_REDIRECT_NONE());
    }
    return fetchOptions;
  }

  MemorySegment pushOptions(MemorySegment pushOptions, PushNegotiation negotiation) {
    Native.check(git2().git_push_options_init(pushOptions, git2().GIT_PUSH_OPTIONS_VERSION()));
    MemorySegment callbacks = git2().git_push_options$callbacks(pushOptions);
    installCallbacks(callbacks);
    git2().git_remote_callbacks$push_update_reference(
        callbacks, git2().git_push_update_reference_cb$allocate(this::recordRejectedReference, arena));
    git2().git_remote_callbacks$push_negotiation(
        callbacks,
        git2().git_push_negotiation$allocate(
            (updates, count, payload) -> negotiatePush(negotiation, updates, count), arena));
    if (!options.pushOptions().isEmpty()) {
      git2().git_push_options$remote_push_options(
          pushOptions, Native.allocateGitStrarrayOrNull(arena, options.pushOptions()));
    }
    if (options.username() != null) {
      git2().git_push_options$follow_redirects(pushOptions, git2().GIT_REMOTE_REDIRECT_NONE());
    }
    return pushOptions;
  }

  private void installCallbacks(MemorySegment callbacks) {
    git2().git_remote_callbacks$remote_ready(
        callbacks, git2().git_remote_ready_cb$allocate(this::remoteReady, arena));
    git2().git_remote_callbacks$transfer_progress(
        callbacks,
        git2().git_indexer_progress_cb$allocate(this::reportTransferProgressOrCancel, arena));
    git2().git_remote_callbacks$sideband_progress(
        callbacks, git2().git_transport_message_cb$allocate(this::reportSidebandLines, arena));
    git2().git_remote_callbacks$credentials(
        callbacks, git2().git_credential_acquire_cb$allocate(this::acquireCredentialOnce, arena));
    git2().git_remote_callbacks$certificate_check(
        callbacks, git2().git_transport_certificate_check_cb$allocate(this::checkCertificate, arena));
  }

  int checkCertificate(MemorySegment cert, int valid, MemorySegment host, MemorySegment payload) {
    try {
      if (git2().git_cert$cert_type(cert.reinterpret(git2().git_cert$sizeof()))
          != git2().GIT_CERT_HOSTKEY_LIBSSH2()) {
        invalidTlsCertificateHost = valid == 0 ? Native.readCStringOrNull(host) : null;
        return git2().GIT_PASSTHROUGH();
      }
      HostKey key = HostKey.fromNative(cert, Native.readCStringOrNull(host), valid != 0);
      boolean trusted = options.hostKeyCheck() == null ? key.knownHost() : options.hostKeyCheck().test(key);
      if (trusted) {
        return 0;
      }
      untrustedHostKey = key;
      return git2().GIT_ECERTIFICATE();
    } catch (Throwable e) {
      failure = e;
      return git2().GIT_EUSER();
    }
  }

  void installCheckoutProgress(MemorySegment checkoutOptions) {
    git2().git_checkout_options$progress_cb(
        checkoutOptions,
        git2().git_checkout_progress_cb$allocate(this::reportCheckoutProgressOrCancel, arena));
  }

  void check(int result) {
    if (sentFromHelper != null && !cancelled && failure == null) {
      if (result >= 0) {
        CredentialHelper.approve(sentFromHelper, options.credentialHelperConfigs());
      } else if (rejectedUrl != null && result == git2().GIT_EAUTH()) {
        CredentialHelper.reject(sentFromHelper, options.credentialHelperConfigs());
      }
    }
    if (cancelled) {
      Thread.currentThread().interrupt();
      throw Native.newInterruptCancellationException();
    }
    if (failure != null) {
      throw new GitException(ErrorCode.USER, ErrorClass.CALLBACK, "a callback failed: " + failure, failure);
    }
    if (result >= 0 && rejectedReferences.isEmpty()) {
      return;
    }
    if (result >= 0) {
      throw new GitException(
          ErrorCode.GENERIC,
          ErrorClass.REFERENCE,
          "the remote rejected " + String.join(", ", rejectedReferences),
          false);
    }
    GitException error = Native.lastError(result);
    if (invalidTlsCertificateHost != null
        && (error.code() == ErrorCode.GENERIC || error.code() == ErrorCode.CERTIFICATE)) {
      String detail = error.detail().equals(WINHTTP_CERTIFICATE_DETAIL)
          ? invalidTlsCertificateHost + " presented a TLS certificate that the system does not trust"
          : error.detail();
      throw new GitException(ErrorCode.CERTIFICATE, error.errorClass(), detail, error);
    }
    if (untrustedHostKey != null && result == git2().GIT_ECERTIFICATE()) {
      throw new GitException(
          ErrorCode.CERTIFICATE,
          ErrorClass.SSH,
          untrustedHostKey.host() + " presented the " + untrustedHostKey.type() + " host key "
              + untrustedHostKey.fingerprint().orElse("without a SHA-256 fingerprint")
              + (options.hostKeyCheck() == null
                  ? ", which ~/.ssh/known_hosts does not list for it"
                  : ", which the host key check rejected"),
          error);
    }
    if (sshUserMismatchUrl != null && result == git2().GIT_EAUTH()) {
      throw new GitException(
          ErrorCode.AUTH,
          ErrorClass.SSH,
          sshUserMismatchUrl + " names user '" + sshUser + "', but the credentials are for user '"
              + options.username() + "'; the password was not sent"
              + (sshKeys == null ? "" : ", and it" + sshKeyFailure()),
          error);
    }
    if (sshUnauthenticatedUrl != null && result == git2().GIT_EAUTH()) {
      throw new GitException(
          ErrorCode.AUTH,
          ErrorClass.SSH,
          sshUnauthenticatedUrl + sshKeyFailure(),
          error);
    }
    boolean authenticationFailed = result == git2().GIT_EAUTH() || isAboutAuthentication(error);
    if (refusedUrl != null && authenticationFailed) {
      String origin = Urls.origin(credentialUrl);
      throw new GitException(
          ErrorCode.AUTH,
          authErrorClass(refusedUrl),
          refusedUrl + " asked for credentials, which are only sent to "
              + (origin == null ? "the origin of the operation, and it has none" : origin),
          error);
    }
    if (rejectedUrl != null && result == git2().GIT_EAUTH()) {
      throw new GitException(
          ErrorCode.AUTH,
          authErrorClass(rejectedUrl),
          rejectedUrl + " rejected the credentials for user '" + sentUsername + "'",
          error);
    }
    if (unansweredUrl != null && authenticationFailed) {
      throw new GitException(
          ErrorCode.AUTH,
          authErrorClass(unansweredUrl),
          unansweredUrl
              + (urlHasPassword
                  ? " asked for credentials beyond those in its URL"
                  : " asked for credentials and none were given"),
          error);
    }
    throw connecting && !reachedServer && error.errorClass() == ErrorClass.OS ? error.unreachable() : error;
  }

  private String sshKeyFailure() {
    String skipped = String.join(", ", skippedSshKeys);
    if (sshKeys.isEmpty()) {
      return skipped.isEmpty()
          ? " asked for an SSH key, and there is no ssh-agent, ~/.ssh/id_ed25519 or ~/.ssh/id_ecdsa;"
              + " set FetchOptions.sshKey"
          : " asked for an SSH key, and " + skipped + "; set FetchOptions.sshKey";
    }
    String rejected = " accepted none of " + sshKeys + " for user '" + sshUser + "'";
    return skipped.isEmpty() ? rejected : rejected + "; " + skipped + "; set FetchOptions.sshKey";
  }

  private static ErrorClass authErrorClass(String url) {
    return Urls.isHttp(url) ? ErrorClass.HTTP : ErrorClass.SSH;
  }

  private static boolean isAboutAuthentication(GitException error) {
    OptionalInt httpStatus = error.httpStatus();
    if (error.errorClass() == ErrorClass.HTTP && httpStatus.isPresent()) {
      return httpStatus.getAsInt() == UNAUTHORIZED || httpStatus.getAsInt() == PROXY_AUTHENTICATION_REQUIRED;
    }
    boolean fromTheTransport = error.errorClass() == ErrorClass.HTTP || error.errorClass() == ErrorClass.NET;
    return fromTheTransport && AUTHENTICATION_MESSAGES.stream().anyMatch(error.detail()::contains);
  }

  private String sshUser(String challengeUrl, MemorySegment usernameFromUrl) {
    String fromUrl = Native.readCStringOrNull(usernameFromUrl);
    if (fromUrl != null) {
      return fromUrl;
    }
    if (credentialsApplyOverSsh(challengeUrl)) {
      return options.username();
    }
    return options.sshUsername() != null ? options.sshUsername() : System.getProperty("user.name");
  }

  private boolean credentialsApplyOverSsh(String challengeUrl) {
    return options.username() != null && options.sshKey() == null && Urls.sameOrigin(credentialUrl, challengeUrl);
  }

  private int nextSshKey(MemorySegment credentialOut, String challengeUrl, String user) {
    if (sshKeys == null) {
      DefaultSshKeys defaults =
          options.sshKey() != null
              ? new DefaultSshKeys(List.of(options.sshKey()), List.of())
              : defaultSshKeys(
                  System.getProperty("os.name"),
                  System.getenv(),
                  Libgit4j.homeSearchPath().stream().filter(Files::isDirectory).findFirst(),
                  Files::isRegularFile,
                  SshKey::inspectFile);
      sshKeys = defaults.keys();
      skippedSshKeys = defaults.skipped();
    }
    sshUser = user;
    if (sshKeyAttempts >= sshKeys.size()) {
      sshUnauthenticatedUrl = Urls.redact(challengeUrl);
      return git2().GIT_EAUTH();
    }
    SshKey key = sshKeys.get(sshKeyAttempts++);
    runner.logCredentialsSent(Urls.redact(challengeUrl) + " (" + key + ")", user, sshKeyAttempts);
    return key.newCredential(arena, credentialOut, user);
  }

  record DefaultSshKeys(List<SshKey> keys, List<String> skipped) {}

  static DefaultSshKeys defaultSshKeys(
      String osName,
      Map<String, String> env,
      Optional<Path> home,
      Predicate<Path> isFile,
      Function<Path, SshKey.KeyFile> inspect) {
    List<SshKey> keys = new ArrayList<>();
    List<String> skipped = new ArrayList<>();
    if (env.containsKey("SSH_AUTH_SOCK") || osName.startsWith("Windows")) {
      keys.add(SshKey.fromAgent());
    }
    home.ifPresent(directory -> {
      for (String file : List.of("id_ed25519", "id_ecdsa")) {
        Path key = directory.resolve(".ssh").resolve(file);
        if (!isFile.test(key)) {
          continue;
        }
        switch (inspect.apply(key)) {
          case USABLE -> keys.add(SshKey.fromFile(key));
          case NEEDS_PASSPHRASE -> skipped.add(key + " needs a passphrase");
          case RSA -> skipped.add(key + " is an RSA key, which is only used through FetchOptions.sshKey");
          case UNUSABLE -> skipped.add(key + " is not a private key libssh2 can read");
        }
      }
    });
    return new DefaultSshKeys(List.copyOf(keys), List.copyOf(skipped));
  }

  private int cancelIfInterrupted() {
    if (Thread.interrupted()) {
      cancelled = true;
      return git2().GIT_EUSER();
    }
    return 0;
  }

  private int remoteReady(MemorySegment remote, int direction, MemorySegment payload) {
    connecting = true;
    return cancelIfInterrupted();
  }

  private int reportTransferProgressOrCancel(MemorySegment stats, MemorySegment payload) {
    reachedServer = true;
    try {
      MemorySegment indexerProgress = stats.reinterpret(git2().git_indexer_progress$sizeof());
      runner.logTransferProgressThrottled(
          new TransferProgress(
              Integer.toUnsignedLong(git2().git_indexer_progress$total_objects(indexerProgress)),
              Integer.toUnsignedLong(git2().git_indexer_progress$received_objects(indexerProgress)),
              Integer.toUnsignedLong(git2().git_indexer_progress$indexed_objects(indexerProgress)),
              Integer.toUnsignedLong(git2().git_indexer_progress$local_objects(indexerProgress)),
              git2().git_indexer_progress$received_bytes(indexerProgress)));
      return cancelIfInterrupted();
    } catch (Throwable e) {
      failure = e;
      return git2().GIT_EUSER();
    }
  }

  int reportSidebandLines(MemorySegment text, int length, MemorySegment payload) {
    reachedServer = true;
    try {
      String chunk = new String(text.reinterpret(length).toArray(JAVA_BYTE), StandardCharsets.UTF_8);
      for (char c : chunk.toCharArray()) {
        if (c == '\n' || c == '\r') {
          reportRemoteLine(c == '\r');
        } else {
          remoteLine.append(c);
          if (remoteLine.length() == PktLine.PAYLOAD_LIMIT) {
            reportRemoteLinePart();
          }
        }
      }
      return cancelIfInterrupted();
    } catch (Throwable e) {
      failure = e;
      return git2().GIT_EUSER();
    }
  }

  private void reportRemoteLinePart() {
    int end = remoteLine.length();
    if (Character.isHighSurrogate(remoteLine.charAt(end - 1))) {
      end--;
    }
    String part = remoteLine.substring(0, end);
    remoteLine.delete(0, end);
    if (!remoteLineContinues) {
      part = part.stripLeading();
    }
    if (!part.isEmpty()) {
      runner.logRemoteMessageThrottlingProgress(part, false);
      remoteLineContinues = true;
    }
  }

  private void reportRemoteLine(boolean isProgressLine) {
    String line = remoteLineContinues ? remoteLine.toString().stripTrailing() : remoteLine.toString().strip();
    remoteLine.setLength(0);
    remoteLineContinues = false;
    if (!line.isEmpty()) {
      runner.logRemoteMessageThrottlingProgress(line, isProgressLine);
    }
  }

  private int recordRejectedReference(MemorySegment name, MemorySegment status, MemorySegment payload) {
    if (!status.equals(MemorySegment.NULL)) {
      rejectedReferences.add(Native.readCStringOrNull(name) + " (" + Native.readCStringOrNull(status) + ")");
    }
    return 0;
  }

  private int negotiatePush(PushNegotiation negotiation, MemorySegment updates, long count) {
    try {
      MemorySegment array = updates.reinterpret(ADDRESS.byteSize() * count);
      List<PushUpdate> pushUpdates = new ArrayList<>();
      for (long index = 0; index < count; index++) {
        pushUpdates.add(PushUpdate.fromNative(array.getAtIndex(ADDRESS, index)));
      }
      negotiation.beforePush(List.copyOf(pushUpdates));
      return cancelIfInterrupted();
    } catch (Throwable e) {
      failure = e;
      return git2().GIT_EUSER();
    }
  }

  int reportCheckoutProgressOrCancel(MemorySegment path, long completed, long total, MemorySegment payload) {
    try {
      if (total > 0) {
        runner.logThrottledCheckoutProgress(Native.readCStringOrNull(path), completed, total);
      }
      return cancelIfInterrupted();
    } catch (Throwable e) {
      failure = e;
      return git2().GIT_EUSER();
    }
  }

  int acquireCredentialOnce(
      MemorySegment credentialOut,
      MemorySegment url,
      MemorySegment usernameFromUrl,
      int allowedCredentialTypes,
      MemorySegment payload) {
    reachedServer = true;
    try {
      if (cancelIfInterrupted() != 0) {
        return git2().GIT_EUSER();
      }
      String challengeUrl = Native.readCStringOrNull(url);
      if (allowedCredentialTypes == git2().GIT_CREDENTIAL_USERNAME()) {
        return git2().git_credential_username_new(
            credentialOut, arena.allocateFrom(sshUser(challengeUrl, usernameFromUrl)));
      }
      boolean userPassword = (allowedCredentialTypes & git2().GIT_CREDENTIAL_USERPASS_PLAINTEXT()) != 0;
      int sshKeyTypes = git2().GIT_CREDENTIAL_SSH_KEY() | git2().GIT_CREDENTIAL_SSH_MEMORY();
      boolean passwordInstead = userPassword && credentialsApplyOverSsh(challengeUrl);
      if ((allowedCredentialTypes & sshKeyTypes) != 0 && !passwordInstead) {
        return nextSshKey(credentialOut, challengeUrl, sshUser(challengeUrl, usernameFromUrl));
      }
      String userFromUrl = Native.readCStringOrNull(usernameFromUrl);
      if (passwordInstead && !Urls.isHttp(challengeUrl) && userFromUrl != null
          && !userFromUrl.equals(options.username())) {
        sshUserMismatchUrl = Urls.redact(challengeUrl);
        sshUser = userFromUrl;
        if ((allowedCredentialTypes & sshKeyTypes) != 0) {
          return nextSshKey(credentialOut, challengeUrl, userFromUrl);
        }
        return git2().GIT_EAUTH();
      }
      if (options.username() == null) {
        Credential fromHelper = userPassword ? helperCredential(challengeUrl, usernameFromUrl) : null;
        if (cancelIfInterrupted() != 0) {
          return git2().GIT_EUSER();
        }
        if (fromHelper == null) {
          unansweredUrl = Urls.redact(challengeUrl);
          urlHasPassword = Urls.hasPassword(challengeUrl);
          return git2().GIT_PASSTHROUGH();
        }
        sentFromHelper = fromHelper;
        return send(credentialOut, challengeUrl, fromHelper.username(), fromHelper.password());
      }
      if (!Urls.sameOrigin(credentialUrl, challengeUrl)) {
        refusedUrl = Urls.redact(challengeUrl);
        return git2().GIT_PASSTHROUGH();
      }
      if (!userPassword) {
        return git2().GIT_PASSTHROUGH();
      }
      return send(credentialOut, challengeUrl, options.username(), options.password());
    } catch (Throwable e) {
      if (cancelIfInterrupted() == 0) {
        failure = e;
      }
      return git2().GIT_EUSER();
    }
  }

  private Credential helperCredential(String challengeUrl, MemorySegment usernameFromUrl) {
    if (!options.usesCredentialHelper() || !Urls.isHttp(challengeUrl)) {
      return null;
    }
    if (helperUrl == null || !Urls.sameOrigin(helperUrl, challengeUrl)) {
      helperUrl = challengeUrl;
      helperAnswer = CredentialHelper.fill(
              challengeUrl, Native.readCStringOrNull(usernameFromUrl), options.credentialHelperConfigs())
          .orElse(null);
    }
    return helperAnswer;
  }

  private int send(MemorySegment credentialOut, String challengeUrl, String username, String password) {
    String origin = Objects.requireNonNullElse(Urls.origin(challengeUrl), Urls.redact(challengeUrl));
    int credentialAttempts = credentialAttemptsByOrigin.merge(origin, 1, Integer::sum);
    sentUsername = username;
    runner.logCredentialsSent(Urls.redact(challengeUrl), username, credentialAttempts);
    if (credentialAttempts > 1) {
      rejectedUrl = Urls.redact(challengeUrl);
      return git2().GIT_EAUTH();
    }
    MemorySegment secret = arena.allocateFrom(password);
    try {
      return git2().git_credential_userpass_plaintext_new(credentialOut, arena.allocateFrom(username), secret);
    } finally {
      secret.fill((byte) 0);
    }
  }
}
