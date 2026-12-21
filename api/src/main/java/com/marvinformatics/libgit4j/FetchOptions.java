package com.marvinformatics.libgit4j;

import static com.marvinformatics.libgit4j.Native.git2;

import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Predicate;

/**
 * Options for {@link Remote#fetch}, {@link Remote#push}, {@link Remote#list(FetchOptions)}, {@link
 * CloneBuilder#clone}, {@link Submodule#update} and {@link Repository#addSubmodule}
 * ({@code git_fetch_options} plus git2-rs {@code RemoteCallbacks}). By default: full history, git's
 * tag following, no credentials, no retries, and git-CLI-style reports to {@link System.Logger}.
 *
 * <p>Interrupting the calling thread stops the transfer, or the checkout that follows a clone or
 * submodule update, at libgit2's next progress report with a {@link GitException} whose {@link
 * GitException#isCancelled()} is true. A silent connection is ended by {@link
 * Libgit4j#setServerTimeout} instead.
 *
 * <p>Network operations, with or without these options, run inside native libgit2 calls, which pin
 * a virtual thread's carrier while they run. From a virtual thread, run them in a task on a
 * platform-thread {@code ExecutorService}; the task opens, uses and closes its own handles. Call
 * {@code cancel(true)} on its {@code Future} when the virtual thread is interrupted.
 */
public final class FetchOptions {

  static final Retryer DEFAULT_RETRYER = Retryer.NEVER;
  static final Logger DEFAULT_LOGGER = new Logger.SystemLogger();
  static final Logger.Level DEFAULT_LOG_LEVEL = Logger.Level.FULL;

  private int depth;
  private Tags tags;
  private Boolean prune;
  private String username;
  private String password;
  private String sshUsername;
  private SshKey sshKey;
  private Predicate<HostKey> hostKeyCheck;
  private Retryer retryer = DEFAULT_RETRYER;
  private Logger logger = DEFAULT_LOGGER;
  private Logger.Level logLevel = DEFAULT_LOG_LEVEL;
  private boolean allowFileProtocol;
  private boolean credentialHelper;
  private Map<String, String> credentialHelperConfigs = Map.of();
  private List<String> pushOptions = List.of();
  private PushNegotiation pushNegotiation;

  /**
   * {@code git fetch --depth <depth>}; {@code 0}, the default, fetches full history.
   *
   * <p>libgit2's local transport cannot fetch shallow, so from a {@code file://} URL a depth fails
   * with {@link ErrorCode#NOT_SUPPORTED}, where git would make a shallow clone. Like {@code git clone},
   * {@link CloneBuilder#clone} from a plain local path ignores the depth and logs "--depth is ignored
   * in local clones", without git's advice to use {@code file://}, which fails here.
   */
  public FetchOptions depth(int depth) {
    if (depth < 0) {
      throw new IllegalArgumentException("depth must not be negative: " + depth);
    }
    this.depth = depth;
    return this;
  }

  /**
   * {@code git fetch --tags} or {@code --no-tags}. By default a fetch follows {@code
   * remote.<name>.tagOpt}, else {@link Tags#AUTO}, as git does.
   */
  public FetchOptions tags(Tags tags) {
    this.tags = Objects.requireNonNull(tags, "tags");
    return this;
  }

  /**
   * {@code git fetch --prune} or {@code --no-prune}: whether a fetch deletes the remote-tracking
   * references whose branch is gone from the remote. By default it follows {@code
   * remote.<name>.prune}, else {@code fetch.prune}, else does not prune, as git does.
   */
  public FetchOptions prune(boolean prune) {
    this.prune = prune;
    return this;
  }

  /**
   * Sends this username and password once with HTTP basic authentication; if the server rejects them,
   * the operation fails with {@link ErrorCode#AUTH}. For a GitHub token, the username is {@code
   * "x-access-token"}.
   *
   * <p>They go only to the origin (scheme, host and port) of the clone URL, the fetched remote's URL,
   * or the parent's {@code origin} remote for a submodule update; a challenge from any other origin
   * fails with {@link ErrorCode#AUTH}. Redirects to another host are not followed. Those on the same
   * host are, except on Windows, where libgit2's transport follows only redirects to {@code https://}
   * and fails any other with "too many redirects or authentication replays".
   *
   * <p>Over SSH, without an {@link #sshKey}, they log in with a password as this user when the URL
   * names none. For a URL that names another user, the password is never sent: the keys are tried
   * as the URL's user, and if none is accepted the operation fails with {@link ErrorCode#AUTH}.
   */
  public FetchOptions credentials(String username, String password) {
    this.username = Objects.requireNonNull(username, "username");
    this.password = Objects.requireNonNull(password, "password");
    return this;
  }

  /**
   * Authenticates {@code ssh://} and scp-style ({@code git@host:path}) URLs with this key, as the
   * URL's user or, if it names none, the local user, as {@code ssh} does.
   *
   * <p>Without a key, libgit4j tries the ssh-agent's keys, then {@code ~/.ssh/id_ed25519} and {@code
   * ~/.ssh/id_ecdsa} if they exist, need no passphrase and libssh2 can read them (the error names
   * those skipped); it never picks an RSA key by itself. libssh2 reads neither {@code ~/.ssh/config}
   * nor the system {@code ssh}'s settings, so host aliases, {@code ProxyJump} and FIDO keys do not
   * apply. A server that accepts no key fails the operation with {@link ErrorCode#AUTH}.
   */
  public FetchOptions sshKey(SshKey key) {
    this.sshKey = Objects.requireNonNull(key, "key");
    this.sshUsername = null;
    return this;
  }

  /**
   * {@link #sshKey(SshKey)} as this user when the URL names none; the URL's user wins, as with git
   * and ssh.
   */
  public FetchOptions sshKey(String username, SshKey key) {
    Objects.requireNonNull(username, "username");
    sshKey(key);
    this.sshUsername = username;
    return this;
  }

  /**
   * Decides whether to trust an SSH server's host key, instead of libgit2's default: trust it only if
   * {@code ~/.ssh/known_hosts} lists it for that host, so an unknown or changed key fails the
   * operation with {@link ErrorCode#CERTIFICATE}. {@link HostKey#knownHost()} carries that default
   * verdict, so {@code key -> key.knownHost() || key.fingerprint().equals(Optional.of(pinned))}
   * also trusts one pinned key. If the check throws, the operation fails with {@link
   * ErrorCode#USER}.
   */
  public FetchOptions hostKeyCheck(Predicate<HostKey> hostKeyCheck) {
    this.hostKeyCheck = Objects.requireNonNull(hostKeyCheck, "hostKeyCheck");
    return this;
  }

  /**
   * Lets {@link Submodule#update} clone from local paths and {@code file://} URLs, like {@code git -c
   * protocol.file.allow=always}. Refused by default, as git does since 2.38.1, so a repository cannot
   * make the update read any repository on this machine.
   */
  public FetchOptions allowFileProtocol(boolean allow) {
    this.allowFileProtocol = allow;
    return this;
  }

  /**
   * {@code git push -o <option>...}: strings handed to the server's hooks as {@code
   * GIT_PUSH_OPTION_<n>}; only {@link Remote#push} sends them. The server must set {@code
   * receive.advertisePushOptions}, or the push fails.
   *
   * @throws IllegalArgumentException if an option holds a newline or a NUL, or is longer than the
   *     65516 UTF-8 bytes one pkt-line carries (git's {@code LARGE_PACKET_DATA_MAX}); libgit2 would
   *     send it unchecked
   */
  public FetchOptions pushOptions(List<String> pushOptions) {
    for (String option : pushOptions) {
      if (option.indexOf('\n') >= 0 || option.indexOf('\0') >= 0) {
        throw new IllegalArgumentException("A push option cannot hold a newline or a NUL");
      }
      int bytes = option.getBytes(StandardCharsets.UTF_8).length;
      if (bytes > PktLine.PAYLOAD_LIMIT) {
        throw new IllegalArgumentException(
            "A push option is at most " + PktLine.PAYLOAD_LIMIT + " UTF-8 bytes, not " + bytes);
      }
    }
    this.pushOptions = List.copyOf(pushOptions);
    return this;
  }

  /**
   * Runs {@code pushNegotiation} in {@link Remote#push} once the push knows which references it
   * updates and before it sends anything; it can abort the push by throwing. Only push calls it;
   * none is set by default.
   */
  public FetchOptions pushNegotiation(PushNegotiation pushNegotiation) {
    this.pushNegotiation = Objects.requireNonNull(pushNegotiation, "pushNegotiation");
    return this;
  }

  /** Whether failed attempts run again; {@link Retryer#NEVER} by default. */
  public FetchOptions retryer(Retryer retryer) {
    this.retryer = Objects.requireNonNull(retryer, "retryer");
    return this;
  }

  /** Where operations are reported; {@link Logger.SystemLogger} by default. */
  public FetchOptions logger(Logger logger) {
    this.logger = Objects.requireNonNull(logger, "logger");
    return this;
  }

  /** How much is reported; {@link Logger.Level#FULL} by default. */
  public FetchOptions logLevel(Logger.Level logLevel) {
    this.logLevel = Objects.requireNonNull(logLevel, "logLevel");
    return this;
  }

  int depth() {
    return depth;
  }

  FetchOptions copy() {
    FetchOptions copy = withoutDepth();
    copy.depth = depth;
    return copy;
  }

  FetchOptions withoutDepth() {
    FetchOptions copy = new FetchOptions();
    copy.tags = tags;
    copy.prune = prune;
    copy.username = username;
    copy.password = password;
    copy.sshUsername = sshUsername;
    copy.sshKey = sshKey;
    copy.hostKeyCheck = hostKeyCheck;
    copy.retryer = retryer;
    copy.logger = logger;
    copy.logLevel = logLevel;
    copy.allowFileProtocol = allowFileProtocol;
    copy.credentialHelper = credentialHelper;
    copy.credentialHelperConfigs = credentialHelperConfigs;
    copy.pushOptions = pushOptions;
    copy.pushNegotiation = pushNegotiation;
    return copy;
  }

  FetchOptions recordingPushUpdates(List<PushUpdate> updates) {
    FetchOptions copy = withoutDepth();
    PushNegotiation callers = pushNegotiation;
    copy.pushNegotiation = negotiated -> {
      updates.clear();
      updates.addAll(negotiated);
      if (callers != null) {
        callers.beforePush(negotiated);
      }
    };
    return copy;
  }

  List<String> pushOptions() {
    return pushOptions;
  }

  PushNegotiation pushNegotiation() {
    return pushNegotiation;
  }

  int downloadTagsLibgit2Value() {
    return tags == null ? git2().GIT_REMOTE_DOWNLOAD_TAGS_UNSPECIFIED() : tags.libgit2Value();
  }

  int pruneLibgit2Value() {
    if (prune == null) {
      return git2().GIT_FETCH_PRUNE_UNSPECIFIED();
    }
    return prune ? git2().GIT_FETCH_PRUNE() : git2().GIT_FETCH_NO_PRUNE();
  }

  String username() {
    return username;
  }

  String password() {
    return password;
  }

  String sshUsername() {
    return sshUsername;
  }

  SshKey sshKey() {
    return sshKey;
  }

  Predicate<HostKey> hostKeyCheck() {
    return hostKeyCheck;
  }

  boolean allowFileProtocol() {
    return allowFileProtocol;
  }

  FetchOptions withCredentialHelper(Map<String, String> configs) {
    FetchOptions copy = copy();
    copy.credentialHelper = true;
    copy.credentialHelperConfigs = Collections.unmodifiableMap(new LinkedHashMap<>(configs));
    return copy;
  }

  boolean usesCredentialHelper() {
    return credentialHelper;
  }

  Map<String, String> credentialHelperConfigs() {
    return credentialHelperConfigs;
  }

  Retryer retryer() {
    return retryer;
  }

  Logger logger() {
    return logger;
  }

  Logger.Level logLevel() {
    return logLevel;
  }
}
