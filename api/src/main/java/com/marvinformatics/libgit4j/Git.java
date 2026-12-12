package com.marvinformatics.libgit4j;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * git's everyday commands on one repository, the front door of libgit4j. {@link #local()} or {@link
 * #builder()} sets up who commits, what signs and which {@code -c} settings apply, and its {@code
 * open}, {@code init} or {@code clone} builds a {@code Git} that owns the {@link Repository} and
 * closes it.
 *
 * <pre>{@code
 * try (Git git = Git.local().clone(url, directory)) {
 *   git.addAll();
 *   git.commit().all().message("Update").call();
 *   git.push();
 * }
 * }</pre>
 *
 * <p>Each command without arguments, such as {@link #commit()}, returns a builder that does nothing
 * until its {@code call()}; the forms with arguments, such as {@link #commit(String)}, run at once.
 * Every command returns a {@link GitResult} that tells what it did as git would. Use a {@code Git} on
 * one thread at a time.
 *
 * <p>Like git, each command reads {@code .git/index} from disk first, so what another process such
 * as the git CLI staged is kept. Changes made through {@code repo().index()} but not written with
 * {@link Index#write()} are dropped when the file changed on disk.
 */
public final class Git implements AutoCloseable {

  private final Repository repository;
  private final boolean environment;
  private final Signature identity;
  private final Signer signer;
  private FetchOptions fetchOptions;

  Git(Repository repository, boolean environment, Signature identity, Signer signer, FetchOptions fetchOptions) {
    this.repository = repository;
    this.environment = environment;
    this.identity = identity;
    this.signer = signer;
    this.fetchOptions = fetchOptions;
  }

  /**
   * git as this machine runs it: commits as {@code GIT_AUTHOR_*} and {@code GIT_COMMITTER_*}, else
   * {@code user.name} and {@code user.email}, with no signer and no extra settings, each of which
   * the returned builder can still override. Without {@link GitBuilder#withCredentials}, HTTPS
   * remotes get their credentials from git's credential helpers, as {@link
   * GitBuilder#withCredentialHelper()} describes.
   */
  public static GitBuilder local() {
    return new GitBuilder(true);
  }

  /**
   * Starts from nothing taken from the process environment: commits as {@link
   * GitBuilder#withIdentity} sets, else {@code user.name} and {@code user.email} from the
   * repository's config and {@link GitBuilder#withConfigs}, never from {@code GIT_AUTHOR_*} or {@code
   * GIT_COMMITTER_*}, and asks no credential helper unless {@link GitBuilder#withCredentialHelper()}.
   */
  public static GitBuilder builder() {
    return new GitBuilder(false);
  }

  /**
   * The underlying {@link Repository}, to dig into what the commands do not cover, such as {@code
   * repo().index()}. This {@code Git} still owns it: it closes it in {@link #close()}, so do not
   * close it yourself or use it afterwards.
   */
  public Repository repo() {
    return repository;
  }

  /**
   * {@code git rev-parse HEAD}: the commit HEAD points to.
   *
   * @throws GitException {@link ErrorCode#UNBORN_BRANCH} if the branch has no commits yet
   */
  public Oid head() {
    return headCommit()
        .orElseThrow(() -> error(ErrorCode.UNBORN_BRANCH, ErrorClass.REFERENCE, "HEAD has no commits yet"));
  }

  /** {@code git symbolic-ref -q HEAD}: the branch HEAD names, such as {@code refs/heads/main}; empty when detached. */
  public Optional<String> currentBranch() {
    String target = headTarget();
    return target.equals("HEAD") ? Optional.empty() : Optional.of(target);
  }

  /** {@code git rev-parse --is-shallow-repository}. */
  public boolean isShallow() {
    return repository.isShallow();
  }

  /** {@code git rev-parse --show-object-format}: SHA-1 or SHA-256. */
  public ObjectFormat objectFormat() {
    return repository.objectFormat();
  }

  /**
   * {@code git submodule status}: the submodules, whose {@link Submodule#init} is {@code git
   * submodule init}; {@link Submodule#setUrl} before {@link #submoduleUpdate()} changes where it
   * clones from.
   */
  public List<Submodule> submodules() {
    return repository.submodules();
  }

  /**
   * {@code git submodule update --init}, run at once: initializes each submodule not yet initialized,
   * clones or fetches it and checks out the commit this repository records, with the credentials and
   * {@link FetchOptions} this {@code Git} was built with; without recursing. To change a submodule's
   * URL first, call its {@link Submodule#setUrl}.
   *
   * @throws GitException as {@link Submodule#update(FetchOptions)} does
   */
  public SubmoduleUpdateResult submoduleUpdate() {
    return new SubmoduleUpdateCommand(this).call();
  }

  /** {@code git add}, to set up and {@link AddCommand#call()}. */
  public AddCommand add() {
    return new AddCommand(this);
  }

  /**
   * {@code git add <pathspec>...}: stages new, changed and deleted files that match.
   *
   * @throws GitException as {@link AddCommand#call()} does
   */
  public AddResult add(String... pathspecs) {
    return add().paths(pathspecs).call();
  }

  /**
   * {@code git add -A}: stages every new, changed and deleted file of the working tree.
   *
   * @throws GitException as {@link AddCommand#call()} does
   */
  public AddResult addAll() {
    return add().all().call();
  }

  /** {@code git rm}, to set up and {@link RmCommand#call()}. */
  public RmCommand rm() {
    return new RmCommand(this);
  }

  /**
   * {@code git rm <pathspec>...}: removes matching files from the index and the working tree.
   *
   * @throws GitException as {@link RmCommand#call()} does
   */
  public RmResult rm(String... pathspecs) {
    return rm().paths(pathspecs).call();
  }

  /** {@code git commit}, to set up and {@link CommitCommand#call()}. */
  public CommitCommand commit() {
    return new CommitCommand(this, new CommitOptions());
  }

  /**
   * {@code git commit -m <message>}.
   *
   * @throws GitException as {@link CommitCommand#call()} does
   */
  public CommitResult commit(String message) {
    return commit().message(message).call();
  }

  /**
   * {@code git commit -m <message>} with {@code options}.
   *
   * @throws GitException as {@link CommitCommand#call()} does
   */
  public CommitResult commit(String message, CommitOptions options) {
    return new CommitCommand(this, Objects.requireNonNull(options, "options")).message(message).call();
  }

  /**
   * {@code git push}, run at once, as git's {@code push.default=simple}: the current branch to the
   * branch of the same name it tracks, else to {@code origin} under its own name, with the
   * credentials and {@link FetchOptions} this {@code Git} was built with.
   *
   * @throws GitException {@link ErrorCode#INVALID} if HEAD is detached, or the branch tracks a branch
   *     of another name; {@link ErrorCode#NOT_FOUND} if there is no such remote; otherwise as {@link
   *     Remote#push(List, FetchOptions)} does
   */
  public PushResult push() {
    return push(new PushOptions());
  }

  /**
   * {@code git push [--force] [<remote> [<refspec>...]]}, run at once: as {@link #push()}, to {@code
   * options}' remote, with its refspecs and {@link FetchOptions} when set.
   *
   * @throws GitException {@link ErrorCode#INVALID} if HEAD is detached and no refspec is given, or,
   *     with no remote given, the branch tracks a branch of another name; otherwise as {@link #push()}
   *     does
   */
  public PushResult push(PushOptions options) {
    return new PushCommand(this, Objects.requireNonNull(options, "options")).call();
  }

  /**
   * {@code git fetch}, run at once: the remote the current branch tracks, else {@code origin}, with
   * its configured refspecs, credentials and {@link FetchOptions}.
   *
   * @throws GitException {@link ErrorCode#NOT_FOUND} if there is no such remote; otherwise as {@link
   *     Remote#fetch(List, FetchOptions)} does
   */
  public FetchResult fetch() {
    return new FetchCommand(this).call();
  }

  /**
   * {@code git pull}, run at once: fetches the branch the current branch tracks and fast-forwards to
   * it. Like git since 2.33, when the two have diverged it merges only if {@code pull.rebase=false}
   * or {@code pull.ff=false} is set, committing the merge as {@link #commit(String)} does; a
   * conflicted merge is left for the caller to resolve and commit. The merge message and {@code
   * FETCH_HEAD} name the remote without its user and password, as git writes them.
   *
   * <p>A fast-forward checks that the branch still points where it was before the fetch, then checks
   * out the fetched commit and moves the branch only from there. Another process that moves the
   * branch between that check and the move, while the checkout runs, makes the move fail with
   * {@link ErrorCode#MODIFIED} with the work tree already at the fetched commit; check it out again
   * or reset to recover.
   *
   * @throws GitException {@link ErrorCode#MODIFIED} if the branch moved during the pull; {@link
   *     ErrorCode#NOT_FOUND} if the current branch tracks no remote branch;
   *     {@link ErrorCode#NOT_FAST_FORWARD} if the branches diverged and {@code pull.ff=only}; {@link
   *     ErrorCode#INVALID} if HEAD is detached, or they diverged and neither {@code pull.rebase} nor
   *     {@code pull.ff} is set; {@link ErrorCode#MERGE_CONFLICT} if the merge conflicts; {@link
   *     ErrorCode#NOT_SUPPORTED} if they diverged and {@code pull.rebase} asks for a rebase, or if the
   *     current branch tracks a local branch ({@code branch.<name>.remote=.}), which only {@link
   *     Repository#merge} merges
   */
  public PullResult pull() {
    return new PullCommand(this).call();
  }

  /** {@code git log}, to set up and {@link LogCommand#call()}. */
  public LogCommand log() {
    return new LogCommand(this);
  }

  /**
   * {@code git show <revision>}, run at once: the commit it names, or the commit a tag names, with
   * what it changed from its first parent.
   *
   * @throws GitException {@link ErrorCode#NOT_FOUND} if the revision matches nothing; {@link
   *     ErrorCode#INVALID} if it names a tree or a blob
   */
  public ShowResult show(String revision) {
    return new ShowCommand(this).call(Objects.requireNonNull(revision, "revision"));
  }

  /** {@code git diff}, to set up and {@link DiffCommand#call()}. */
  public DiffCommand diff() {
    return new DiffCommand(this);
  }

  /** {@code git branch}, to set up and {@link BranchCommand#call()}. */
  public BranchCommand branch() {
    return new BranchCommand(this);
  }

  /**
   * {@code git branch <name>}: a branch at HEAD.
   *
   * @throws GitException as {@link BranchCommand#call()} does
   */
  public BranchResult branch(String name) {
    return branch().name(name).call();
  }

  /** {@code git switch}, or {@code git checkout} of a revision, to set up and {@link CheckoutCommand#call()}. */
  public CheckoutCommand checkout() {
    return new CheckoutCommand(this);
  }

  /**
   * {@code git switch <name>}, or {@code git checkout <revision>} for a name that is no branch, which
   * detaches HEAD there.
   *
   * @throws GitException as {@link CheckoutCommand#call()} does
   */
  public CheckoutResult checkout(String name) {
    return checkout().name(name).call();
  }

  /** {@code git restore}, to set up and {@link RestoreCommand#call()}. */
  public RestoreCommand restore() {
    return new RestoreCommand(this);
  }

  /**
   * {@code git restore <pathspec>...}: discards the unstaged changes to these paths.
   *
   * @throws GitException as {@link RestoreCommand#call()} does
   */
  public RestoreResult restore(String... pathspecs) {
    return restore().paths(pathspecs).call();
  }

  /** {@code git reset}, to set up and {@link ResetCommand#call()}. */
  public ResetCommand reset() {
    return new ResetCommand(this);
  }

  /** {@code git remote}, to set up and {@link RemoteCommand#call()}; without a mode it lists the remotes. */
  public RemoteCommand remote() {
    return new RemoteCommand(this);
  }

  /** {@code git remote add <name> <url>}. */
  public RemoteResult remote(String name, String url) {
    return remote().add().name(name).url(url).call();
  }

  /** {@code git cherry-pick}, to set up and {@link CherryPickCommand#call()}. */
  public CherryPickCommand cherryPick() {
    return new CherryPickCommand(this);
  }

  /** {@code git cherry-pick <revision>}. */
  public CherryPickResult cherryPick(String revision) {
    return cherryPick().commits(revision).call();
  }

  /** {@code git revert}, to set up and {@link RevertCommand#call()}. */
  public RevertCommand revert() {
    return new RevertCommand(this);
  }

  /** {@code git revert --no-edit <revision>}. */
  public RevertResult revert(String revision) {
    return revert().commits(revision).call();
  }

  /** {@code git merge}, to set up and {@link MergeCommand#call()}. */
  public MergeCommand merge() {
    return new MergeCommand(this);
  }

  /** {@code git merge <revision>}. */
  public MergeResult merge(String revision) {
    return merge().revision(revision).call();
  }

  /** {@code git rebase}, to set up and {@link RebaseCommand#call()}. */
  public RebaseCommand rebase() {
    return new RebaseCommand(this);
  }

  /** {@code git rebase <upstream>}. */
  public RebaseResult rebase(String upstream) {
    return rebase().upstream(upstream).call();
  }

  /** {@code git stash}, to set up and {@link StashCommand#call()}; without a mode it pushes. */
  public StashCommand stash() {
    return new StashCommand(this);
  }

  /** {@code git mv}, to set up and {@link MvCommand#call()}. */
  public MvCommand mv() {
    return new MvCommand(this);
  }

  /** {@code git mv <source> <destination>}. */
  public MvResult mv(String source, String destination) {
    return mv().paths(source).to(destination).call();
  }

  /** {@code git tag}, to set up and {@link TagCommand#call()}. */
  public TagCommand tag() {
    return new TagCommand(this);
  }

  /**
   * {@code git tag <name>}: a lightweight tag at HEAD.
   *
   * @throws GitException as {@link TagCommand#call()} does
   */
  public TagResult tag(String name) {
    return tag().name(name).call();
  }

  /** {@code git status}, to set up and {@link StatusCommand#call()}. */
  public StatusCommand status() {
    return new StatusCommand(this);
  }

  /** Closes the repository and drops the credentials this {@code Git} held in memory. */
  @Override
  public void close() {
    fetchOptions = null;
    repository.close();
  }

  Optional<Signer> signer() {
    return Optional.ofNullable(signer);
  }

  FetchOptions fetchOptions() {
    if (fetchOptions == null) {
      throw new IllegalStateException("Git is closed");
    }
    return fetchOptions;
  }

  boolean hasUpstream(String branch) {
    try {
      repository.branchUpstreamRemote(branch);
      return true;
    } catch (GitException e) {
      if (e.code() == ErrorCode.NOT_FOUND) {
        return false;
      }
      throw e;
    }
  }

  List<Signature> authorAndCommitter() {
    if (identity != null) {
      Signature now = Signature.now(identity.name(), identity.email());
      return List.of(now, now);
    }
    if (environment) {
      return repository.signaturesFromEnvironment();
    }
    Signature configured = repository.signatureFromConfig();
    return List.of(configured, configured);
  }

  Index index() {
    reloadIndex();
    return repository.index();
  }

  void reloadIndex() {
    try (Index index = repository.index()) {
      index.read(false);
    }
  }

  Optional<Oid> headCommit() {
    try {
      return Optional.of(repository.referenceNameToId("HEAD"));
    } catch (GitException e) {
      if (e.code() == ErrorCode.NOT_FOUND || e.code() == ErrorCode.UNBORN_BRANCH) {
        return Optional.empty();
      }
      throw e;
    }
  }

  String headTarget() {
    try (Reference head = repository.findReference("HEAD")) {
      return head.symbolicTarget().orElse("HEAD");
    }
  }

  boolean hasBranch(String name, BranchType type) {
    try (Branch branch = repository.findBranch(name, type)) {
      return true;
    } catch (GitException e) {
      if (e.code() == ErrorCode.NOT_FOUND || e.code() == ErrorCode.INVALID_SPEC) {
        return false;
      }
      throw e;
    }
  }

  String currentBranch(String command) {
    String target = headTarget();
    if (!target.startsWith("refs/heads/")) {
      throw error(ErrorCode.INVALID, ErrorClass.REFERENCE, "You are not currently on a branch to " + command + ".");
    }
    return target;
  }

  String upstreamRemote(String branch) {
    return upstreamConfig(() -> repository.branchUpstreamRemote(branch), branch);
  }

  String upstreamMerge(String branch) {
    return upstreamConfig(() -> repository.branchUpstreamMerge(branch), branch);
  }

  String upstreamRemoteOrOrigin() {
    String head = headTarget();
    try {
      return head.startsWith("refs/heads/") ? repository.branchUpstreamRemote(head) : "origin";
    } catch (GitException e) {
      if (e.code() == ErrorCode.NOT_FOUND) {
        return "origin";
      }
      throw e;
    }
  }

  private String upstreamConfig(Supplier<String> lookup, String branch) {
    try {
      return lookup.get();
    } catch (GitException e) {
      if (e.code() == ErrorCode.NOT_FOUND) {
        throw new GitException(
            ErrorCode.NOT_FOUND,
            ErrorClass.CONFIG,
            "The current branch " + GitCommandLine.shortName(branch) + " has no upstream branch.",
            e);
      }
      throw e;
    }
  }

  static GitException error(ErrorCode code, ErrorClass errorClass, String message) {
    return new GitException(code, errorClass, message, false);
  }
}
