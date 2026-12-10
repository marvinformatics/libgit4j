package org.eclipse.jgit.internal.libgit4j;

import com.marvinformatics.libgit4j.Commit;
import com.marvinformatics.libgit4j.Config;
import com.marvinformatics.libgit4j.ErrorCode;
import com.marvinformatics.libgit4j.GitException;
import com.marvinformatics.libgit4j.GitObject;
import com.marvinformatics.libgit4j.Index;
import com.marvinformatics.libgit4j.InitOptions;
import com.marvinformatics.libgit4j.ObjectFormat;
import com.marvinformatics.libgit4j.Oid;
import com.marvinformatics.libgit4j.Remote;
import com.marvinformatics.libgit4j.Repository;
import com.marvinformatics.libgit4j.Signature;
import com.marvinformatics.libgit4j.Submodule;
import com.marvinformatics.libgit4j.SubmoduleIgnore;
import com.marvinformatics.libgit4j.SubmoduleStatus;
import com.marvinformatics.libgit4j.SubmoduleUpdateOptions;
import com.marvinformatics.libgit4j.Tree;
import com.marvinformatics.libgit4j.build.CheckoutBuilder;
import com.marvinformatics.libgit4j.build.RepoBuilder;
import java.io.File;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import org.eclipse.jgit.api.errors.GitAPIException;
import org.eclipse.jgit.api.errors.JGitInternalException;
import org.eclipse.jgit.api.errors.RefNotFoundException;
import org.eclipse.jgit.dircache.DirCache;
import org.eclipse.jgit.errors.RepositoryNotFoundException;
import org.eclipse.jgit.lib.ObjectId;
import org.eclipse.jgit.lib.PersonIdent;
import org.eclipse.jgit.revwalk.RevCommit;
import org.eclipse.jgit.submodule.SubmoduleStatusType;
import org.eclipse.jgit.transport.TagOpt;
import org.eclipse.jgit.util.SystemReader;

public final class NativeRepo implements AutoCloseable {

  private static final Pattern SHA256_HEX = Pattern.compile("\\+?[0-9a-fA-F]{64}");

  private Repository repo;

  private NativeRepo(Repository repo) {
    this.repo = repo;
  }

  public static NativeRepo init(File directory, boolean bare, String initialBranch) {
    InitOptions options = new InitOptions().bare(bare);
    if (initialBranch != null) {
      options.initialHead(initialBranch);
    }
    try {
      return new NativeRepo(Repository.init(directory.toPath(), options));
    } catch (GitException e) {
      throw Errors.internal(e);
    }
  }

  public static NativeRepo open(File directory) throws RepositoryNotFoundException {
    try {
      return new NativeRepo(Repository.open(directory.toPath()));
    } catch (GitException e) {
      if (e.code() == ErrorCode.NOT_FOUND) {
        throw new RepositoryNotFoundException(directory, e);
      }
      throw Errors.internal(e);
    }
  }

  public static NativeRepo cloneRepository(
      String uri, File directory, boolean bare, String branch, TagOpt tagOpt, Transfer transfer)
      throws GitAPIException {
    RepoBuilder builder = new RepoBuilder().bare(bare).fetchOptions(transfer.fetchOptions(0, tagOpt));
    if (branch != null) {
      builder.branch(branch.startsWith("refs/heads/") ? branch.substring(11) : branch);
    }
    try {
      return new NativeRepo(builder.cloneTo(uri, directory.toPath()));
    } catch (GitException e) {
      throw Errors.transfer(e, uri);
    }
  }

  public File gitDir() {
    return repo.path().toFile();
  }

  public File workTree() {
    return repo.workdir().map(Path::toFile).orElse(null);
  }

  public boolean isBare() {
    return repo.isBare();
  }

  public void addRemote(String name, String url) {
    try {
      repo.remote(name, url).close();
    } catch (GitException e) {
      throw Errors.internal(e);
    }
  }

  public void fetch(String remoteName, List<String> refspecs, int depth, TagOpt tagOpt, Transfer transfer)
      throws GitAPIException {
    adoptSha256ForEmptyRepository(refspecs);
    try (Remote remote = remote(remoteName)) {
      remote.fetch(refspecs, transfer.fetchOptions(depth, tagOpt), null);
    } catch (GitException e) {
      throw Errors.transfer(e, remoteName);
    }
  }

  public CheckedOut checkout(String name) throws GitAPIException {
    GitObject target;
    try {
      target = repo.revparseSingle(name + "^{commit}");
    } catch (GitException e) {
      if (e.code() == ErrorCode.NOT_FOUND || e.code() == ErrorCode.INVALID_SPEC) {
        throw new RefNotFoundException("Ref " + name + " cannot be resolved", e);
      }
      throw Errors.internal(e);
    }
    try (target) {
      String branch = localBranch(name);
      repo.checkoutTree(target, new CheckoutBuilder());
      if (branch != null) {
        repo.setHead(branch);
      } else {
        repo.setHeadDetached(target.id());
      }
      return new CheckedOut(branch, objectId(target.id()));
    } catch (GitException e) {
      throw Errors.internal(e);
    }
  }

  public List<String> submoduleInit() {
    List<String> initialized = new ArrayList<>();
    try {
      for (Submodule submodule : indexedSubmodules()) {
        try (submodule) {
          if (configuredUrl(submodule).isPresent()) {
            continue;
          }
          submodule.init(false);
          if (configuredUrl(submodule).isPresent()) {
            initialized.add(submodule.path());
          }
        }
      }
    } catch (GitException e) {
      throw Errors.internal(e);
    }
    return initialized;
  }

  public List<String> submoduleUpdate(Transfer transfer) throws GitAPIException {
    List<String> updated = new ArrayList<>();
    for (Submodule submodule : indexedSubmodules()) {
      try (submodule) {
        if (configuredUrl(submodule).isEmpty()) {
          continue;
        }
        submodule.update(false, new SubmoduleUpdateOptions().fetch(transfer.fetchOptions(0, null)));
        updated.add(submodule.path());
      } catch (GitException e) {
        throw Errors.transfer(e, submodule.url().orElse(submodule.name()));
      }
    }
    return updated;
  }

  public List<SubmoduleState> submoduleStatus() {
    List<SubmoduleState> states = new ArrayList<>();
    try {
      for (Submodule submodule : indexedSubmodules()) {
        try (submodule) {
          states.add(state(submodule));
        }
      }
    } catch (GitException e) {
      throw Errors.internal(e);
    }
    return states;
  }

  public NativeRepo submoduleAdd(String name, String path, String uri, Transfer transfer)
      throws GitAPIException {
    if (name != null && !name.equals(path)) {
      throw new JGitInternalException("Submodule names that differ from their path are not supported");
    }
    try (Submodule submodule = repo.submodule(uri, Path.of(path), true)) {
      Repository child =
          submodule.clone(new SubmoduleUpdateOptions().fetch(transfer.fetchOptions(0, null)));
      submodule.addFinalize();
      return new NativeRepo(child);
    } catch (GitException e) {
      throw Errors.transfer(e, uri);
    }
  }

  public DirCache add(List<String> patterns) {
    try (Index index = repo.index()) {
      index.addAll(patterns);
      index.write();
      return new NativeDirCache(index.len());
    } catch (GitException e) {
      throw Errors.internal(e);
    }
  }

  public RevCommit commit(String message, PersonIdent author, PersonIdent committer) {
    try (Index index = repo.index();
        Tree tree = repo.findTree(index.writeTree())) {
      PersonIdent effectiveCommitter = committer != null ? committer : defaultIdent();
      PersonIdent effectiveAuthor = author != null ? author : effectiveCommitter;
      List<Commit> parents = headCommit().map(List::of).orElse(List.of());
      try (Signature authorSignature = signature(effectiveAuthor);
          Signature committerSignature = signature(effectiveCommitter)) {
        Oid id = repo.commit("HEAD", authorSignature, committerSignature, message, tree, parents);
        return new NativeRevCommit(objectId(id), message);
      } finally {
        parents.forEach(Commit::close);
      }
    } catch (GitException e) {
      throw Errors.internal(e);
    }
  }

  public void push(String remoteName, List<String> refspecs, Transfer transfer)
      throws GitAPIException {
    if (refspecs.isEmpty()) {
      throw new JGitInternalException("Push without explicit refspecs is not supported yet");
    }
    try (Remote remote = remote(remoteName)) {
      remote.push(refspecs, transfer.pushOptions());
    } catch (GitException e) {
      throw Errors.transfer(e, remoteName);
    }
  }

  @Override
  public void close() {
    repo.close();
  }

  private Remote remote(String nameOrUrl) {
    try {
      return repo.findRemote(nameOrUrl);
    } catch (GitException e) {
      if (e.code() != ErrorCode.NOT_FOUND) {
        throw e;
      }
      return repo.remoteAnonymous(nameOrUrl);
    }
  }

  private void adoptSha256ForEmptyRepository(List<String> refspecs) {
    boolean wantsSha256 = refspecs.stream().anyMatch(spec -> SHA256_HEX.matcher(spec).matches());
    if (!wantsSha256 || repo.objectFormat() == ObjectFormat.SHA256 || !repo.isEmpty()) {
      return;
    }
    Path gitDir = repo.path();
    try (Config config = repo.config()) {
      config.setStr("core.repositoryformatversion", "1");
      config.setStr("extensions.objectformat", "sha256");
    }
    repo.close();
    repo = Repository.open(gitDir);
  }

  private String localBranch(String name) {
    String candidate = name.startsWith("refs/heads/") ? name : "refs/heads/" + name;
    try (var reference = repo.findReference(candidate)) {
      return reference.name();
    } catch (GitException e) {
      if (e.code() == ErrorCode.NOT_FOUND || e.code() == ErrorCode.INVALID_SPEC) {
        return null;
      }
      throw e;
    }
  }

  private List<Submodule> indexedSubmodules() {
    List<Submodule> indexed = new ArrayList<>();
    for (Submodule submodule : repo.submodules()) {
      if (submodule.indexId().isPresent()) {
        indexed.add(submodule);
      } else {
        submodule.close();
      }
    }
    return indexed;
  }

  private Optional<String> configuredUrl(Submodule submodule) {
    try (Config config = repo.config()) {
      return config.getString("submodule." + submodule.name() + ".url");
    }
  }

  private SubmoduleState state(Submodule submodule) {
    String path = submodule.path();
    ObjectId indexId = submodule.indexId().map(NativeRepo::objectId).orElse(null);
    Set<SubmoduleStatus> flags = repo.submoduleStatus(submodule.name(), SubmoduleIgnore.NONE);
    if (!flags.contains(SubmoduleStatus.IN_CONFIG)) {
      return new SubmoduleState(SubmoduleStatusType.MISSING, path, indexId, null);
    }
    if (configuredUrl(submodule).isEmpty()) {
      return new SubmoduleState(SubmoduleStatusType.UNINITIALIZED, path, indexId, null);
    }
    ObjectId headId = submodule.workdirId().map(NativeRepo::objectId).orElse(null);
    if (headId == null) {
      return new SubmoduleState(SubmoduleStatusType.UNINITIALIZED, path, indexId, null);
    }
    SubmoduleStatusType type =
        headId.equals(indexId) ? SubmoduleStatusType.INITIALIZED : SubmoduleStatusType.REV_CHECKED_OUT;
    return new SubmoduleState(type, path, indexId, headId);
  }

  private Optional<Commit> headCommit() {
    try (GitObject head = repo.revparseSingle("HEAD^{commit}")) {
      return Optional.of(repo.findCommit(head.id()));
    } catch (GitException e) {
      if (e.code() == ErrorCode.NOT_FOUND || e.code() == ErrorCode.UNBORN_BRANCH) {
        return Optional.empty();
      }
      throw e;
    }
  }

  private PersonIdent defaultIdent() {
    SystemReader system = SystemReader.getInstance();
    try (Config config = repo.config()) {
      String user = system.getProperty("user.name");
      String name = config.getString("user.name").orElse(user);
      String email = config.getString("user.email").orElse(user + "@" + system.getHostname());
      return new PersonIdent(name, email);
    }
  }

  private static Signature signature(PersonIdent ident) {
    return Signature.of(
        ident.getName(), ident.getEmailAddress(), ident.getWhenAsInstant(), ident.getZoneOffset());
  }

  static ObjectId objectId(Oid oid) {
    return ObjectId.fromString(oid.toString());
  }
}
