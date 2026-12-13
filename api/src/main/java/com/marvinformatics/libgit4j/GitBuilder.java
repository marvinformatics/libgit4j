package com.marvinformatics.libgit4j;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Who commits, what signs and which {@code -c key=value} settings apply, set up before {@link
 * #open}, {@link #init} or {@link #clone} builds a {@link Git} on a repository. {@link Git#local()}
 * starts from git as this machine runs it, {@link Git#builder()} from nothing; either can be
 * overridden, as in {@code Git.local().withSigner(signer)}. Reusable: each {@code open}, {@code init}
 * or {@code clone} takes what is set at that moment, and later changes do not reach the {@link Git}
 * it built.
 */
public final class GitBuilder {

  private final boolean environment;
  private boolean credentialHelper;
  private Signature identity;
  private Signer signer;
  private FetchOptions fetchOptions = new FetchOptions();
  private final Map<String, String> configs = new LinkedHashMap<>();

  GitBuilder(boolean environment) {
    this.environment = environment;
    this.credentialHelper = environment;
  }

  /**
   * Commits as {@code identity}'s name and email, author and committer alike, at the time of each
   * commit, instead of {@code user.name} and {@code user.email}.
   */
  public GitBuilder withIdentity(Signature identity) {
    this.identity = Objects.requireNonNull(identity, "identity");
    return this;
  }

  /** Signs the commits {@link CommitCommand#signed()} asks to sign. */
  public GitBuilder withSigner(Signer signer) {
    this.signer = Objects.requireNonNull(signer, "signer");
    return this;
  }

  /**
   * Sends this username and password, or token, with HTTP basic authentication, only to the origin of
   * the remote each network command talks to, as {@link FetchOptions#credentials} does; for a GitHub
   * token, the username is {@code "x-access-token"}. Without them, SSH remotes authenticate as {@link
   * FetchOptions} does by default. Never shown in a {@link GitResult}.
   */
  public GitBuilder withCredentials(String username, String password) {
    fetchOptions = fetchOptions.copy().credentials(username, password);
    return this;
  }

  /**
   * Asks git's credential helpers for an HTTP(S) username and password when none are set, as {@code
   * git credential fill} does, which {@link Git#local()} does by default. Only the global, XDG, system
   * and ProgramData config levels and {@link #withConfigs} choose the helpers ({@code
   * credential.helper} and {@code credential.<url>.*}), never a repository's own config, so a cloned
   * or opened repository cannot run a command through them. Each helper answers for the host that
   * asks, so its credentials go only there. git itself never prompts on the terminal nor runs an {@code askpass} program, and Git
   * Credential Manager is told never to interact; a helper's own UI, such as the macOS keychain's
   * access dialog, may still appear. Interrupting the thread stops a helper that hangs and cancels
   * the command. Without {@code git} on the {@code PATH} or a helper that answers there are no
   * credentials. As the git CLI does, the helpers store credentials they gave once the operation
   * succeeds ({@code git credential approve}) and erase them once the server rejects them ({@code git
   * credential reject}), which fails with {@link ErrorCode#AUTH}.
   */
  public GitBuilder withCredentialHelper() {
    credentialHelper = true;
    return this;
  }

  /**
   * The credentials, SSH key, host key check, retries, logging and {@code allowFileProtocol} of
   * every network command of the {@link Git} built from here: clone, fetch, pull, push and
   * submodule update. A copy is kept, so
   * later changes to {@code fetchOptions} do not reach it. Its depth applies to a clone only. Without
   * credentials of its own, it keeps those {@link #withCredentials} gave, in whichever order they are
   * called; {@link #withCredentialHelper()} stays on.
   */
  public GitBuilder withFetchOptions(FetchOptions fetchOptions) {
    FetchOptions copy = Objects.requireNonNull(fetchOptions, "fetchOptions").copy();
    if (copy.username() == null && this.fetchOptions.username() != null) {
      copy.credentials(this.fetchOptions.username(), this.fetchOptions.password());
    }
    this.fetchOptions = copy;
    return this;
  }

  /**
   * {@code git -c key=value} for each entry: settings above every config file of the repositories
   * built from here, kept in memory, never written to them. Later calls add to and override earlier
   * ones.
   *
   * @param configs such as {@code Map.of("user.name", "Jane Doe", "core.autocrlf", "false")}
   */
  public GitBuilder withConfigs(Map<String, String> configs) {
    configs.forEach((key, value) -> this.configs.put(Objects.requireNonNull(key), Objects.requireNonNull(value)));
    return this;
  }

  /**
   * Opens the repository at {@code path}, as {@link Repository#open} does.
   *
   * @throws GitException {@link ErrorCode#NOT_FOUND} if {@code path} is not a repository
   */
  public Git open(Path path) {
    return build(Repository.open(path), network(fetchOptions));
  }

  /** {@code git init <path>}: an empty repository, as {@link Repository#init(Path)} makes it. */
  public Git init(Path path) {
    return init(path, new InitOptions());
  }

  /** {@code git init} with {@code options}' object format, initial branch or {@code --bare}. */
  public Git init(Path path, InitOptions options) {
    return build(Repository.init(path, options), network(fetchOptions));
  }

  /**
   * {@code git clone <url> <directory>}.
   *
   * @throws GitException as {@link #clone(String, Path, CloneOptions)} does
   */
  public Git clone(String url, Path directory) {
    return clone(url, directory, new CloneOptions());
  }

  /**
   * {@code git clone} with {@code options}' revision, branch, depth and {@code --bare}. It fetches
   * with {@code options}' {@link FetchOptions} if set, else the ones set here, and the {@link Git}
   * keeps them, without the depth, for its later fetch, pull, push and submodule update. The
   * identity, signer and settings set here apply once the clone is made, not while it fetches.
   *
   * @throws IllegalStateException if {@code options} sets both a branch and a revision
   * @throws GitException {@link ErrorCode#NOT_FOUND} if the revision matches nothing; otherwise as
   *     {@link CloneBuilder#clone} does
   */
  public Git clone(String url, Path directory, CloneOptions options) {
    FetchOptions network = network(options.fetchOptions().orElse(fetchOptions));
    return build(options.toCloneBuilder(network).clone(url, directory), network);
  }

  private FetchOptions network(FetchOptions options) {
    return credentialHelper ? options.withCredentialHelper(configs) : options;
  }

  private Git build(Repository repository, FetchOptions network) {
    if (!configs.isEmpty()) {
      List<String> keyValues = new ArrayList<>();
      configs.forEach((key, value) -> keyValues.add(key + "=" + value));
      try {
        repository.overrideConfig(keyValues);
      } catch (RuntimeException | Error failure) {
        Failures.cleanUpAfter(failure, repository::close);
        throw failure;
      }
    }
    return new Git(repository, environment, identity, signer, network.withoutDepth());
  }
}
