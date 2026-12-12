package com.marvinformatics.libgit4j.it;

import static com.marvinformatics.libgit4j.it.GitCli.git;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.marvinformatics.libgit4j.CloneBuilder;
import com.marvinformatics.libgit4j.Commit;
import com.marvinformatics.libgit4j.Config;
import com.marvinformatics.libgit4j.ErrorClass;
import com.marvinformatics.libgit4j.ErrorCode;
import com.marvinformatics.libgit4j.FetchOptions;
import com.marvinformatics.libgit4j.GitException;
import com.marvinformatics.libgit4j.GitObject;
import com.marvinformatics.libgit4j.Index;
import com.marvinformatics.libgit4j.InitOptions;
import com.marvinformatics.libgit4j.Logger;
import com.marvinformatics.libgit4j.ObjectFormat;
import com.marvinformatics.libgit4j.ObjectType;
import com.marvinformatics.libgit4j.Oid;
import com.marvinformatics.libgit4j.Operation;
import com.marvinformatics.libgit4j.Reference;
import com.marvinformatics.libgit4j.Remote;
import com.marvinformatics.libgit4j.Repository;
import com.marvinformatics.libgit4j.Retryer;
import com.marvinformatics.libgit4j.Signature;
import com.marvinformatics.libgit4j.Submodule;
import com.marvinformatics.libgit4j.TreeBuilder;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFileAttributeView;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.Parameter;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Exercises {@link Repository}, {@link Remote}, {@link Config} and {@link Submodule} against SHA-1
 * and SHA-256 repositories through the public API: fetching ids, remotes, pushing over HTTP, config,
 * handle lifetime, and submodule updates with origin-bound credentials and retries.
 */
@BothFormats
class RepositoryIT {

  @TempDir static Path root;
  @TempDir Path target;

  private static Fixture fixture;

  @Parameter ObjectFormat format;

  @BeforeAll
  static void createFixtureRepositoriesAndStartGitHttpBackend() throws IOException {
    fixture = new Fixture(root);
  }

  @AfterAll
  static void stopGitHttpBackend() {
    fixture.close();
  }

  @Test
  void fetchesUnadvertisedRevisionIdIntoTrackingRefAtDepthOne() {
    String middleCommitId = fixture.history(format).middle();

    try (Repository repository = Repository.init(target, new InitOptions().objectFormat(format));
        Remote origin = repository.addRemote("origin", fixture.url(Fixture.permissiveRepositoryName(format)))) {
      origin.fetch(List.of(middleCommitId + ":refs/remotes/origin/pinned"), new FetchOptions().depth(1));

      try (GitObject pinned = repository.revParse("refs/remotes/origin/pinned")) {
        assertThat(pinned.id()).isEqualTo(Oid.fromString(middleCommitId));
        assertThat(pinned.type()).isEqualTo(ObjectType.COMMIT);
      }
      assertThat(repository.isShallow()).isTrue();
      assertThat(repository.objectFormat()).isEqualTo(format);
    }
  }

  @Test
  void localTransportRejectsShallowFetchOfUnadvertisedIdButFetchesItWithFullHistory() {
    String middle = fixture.history(format).middle();
    Path strictRepositoryPath = root.resolve("served").resolve(Fixture.strictRepositoryName(format));
    List<String> refspecs = List.of(middle + ":refs/remotes/origin/pinned");

    try (Repository repository = Repository.init(target, new InitOptions().objectFormat(format));
        Remote origin = repository.addRemote("origin", strictRepositoryPath.toUri().toString())) {
      assertThatThrownBy(() -> origin.fetch(refspecs, new FetchOptions().depth(1)))
          .isInstanceOfSatisfying(
              GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.NOT_SUPPORTED));

      origin.fetch(refspecs);

      try (GitObject pinned = repository.revParse("refs/remotes/origin/pinned")) {
        assertThat(pinned.id()).isEqualTo(Oid.fromString(middle));
      }
      assertThat(repository.isShallow()).isFalse();
    }
  }

  @Test
  void findsAddedRemoteByNameAndThrowsNotFoundForUnknownName() {
    try (Repository repository = Repository.init(target, new InitOptions().objectFormat(format))) {
      repository.addRemote("origin", "https://example.invalid/repo.git");

      assertThat(repository.findRemote("origin").url()).isEqualTo("https://example.invalid/repo.git");
      assertThatThrownBy(() -> repository.findRemote("upstream"))
          .isInstanceOfSatisfying(
              GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.NOT_FOUND));
    }
  }

  @Test
  void writesConfigValueToRepositoryConfigFile() {
    try (Repository repository = Repository.init(target, new InitOptions().objectFormat(format))) {
      Config repositoryConfig = repository.config();
      repositoryConfig.set("libgit4j.answer", "42");

      assertThat(repositoryConfig.get("libgit4j.answer")).contains("42");
      assertThat(repositoryConfig.get("libgit4j.missing")).isEmpty();
      try (Config configFileReopened = Config.open(repository.gitDir().resolve("config"))) {
        assertThat(configFileReopened.get("libgit4j.answer")).contains("42");
      }
    }
  }

  @Test
  void updatesSubmodulesFromTheConfiguredUrl() {
    String mirrorUrl = fixture.url(Fixture.submoduleMirrorRepositoryName(format));
    RecordingLogger logger = new RecordingLogger();

    try (Repository superproject =
        Repository.clone(fixture.url(Fixture.superprojectRepositoryName(format)), target)) {
      assertThat(superproject.objectFormat()).isEqualTo(format);
      List<Submodule> submodules = superproject.submodules();
      assertThat(submodules).extracting(Submodule::name).containsExactly("lib");
      Submodule lib = submodules.getFirst();
      assertThat(lib.path()).isEqualTo("lib");
      assertThat(lib.url()).isEqualTo(fixture.url(Fixture.submoduleRepositoryName(format)));
      assertThat(lib.headId()).contains(Oid.fromString(fixture.history(format).tip()));
      assertThat(lib.workTreeId()).isEmpty();

      superproject.config().set("submodule.lib.url", mirrorUrl);
      assertThat(lib.url()).isEqualTo(mirrorUrl);
      lib.update(new FetchOptions().logger(logger).logLevel(Logger.Level.BASIC));

      assertThat(lib.workTreeId()).isEqualTo(lib.headId());
      try (Repository submodule = Repository.open(target.resolve("lib"));
          GitObject head = submodule.revParse("HEAD");
          Commit commit = head.peelToCommit()) {
        assertThat(submodule.objectFormat()).isEqualTo(format);
        assertThat(commit.id().toString()).isEqualTo(fixture.history(format).tip());
        assertThat(commit.summary()).isEqualTo("three");
      }
    }
    assertThat(fixture.server().requests())
        .contains(
            "GET /" + Fixture.submoduleMirrorRepositoryName(format) + "/info/refs?service=git-upload-pack");
    assertThat(logger.lines)
        .contains("Submodule path 'lib': checked out '" + fixture.history(format).tip() + "'");
  }

  @Test
  void describesEveryHandleOpenAndClosed() {
    String tip = fixture.history(format).tip();
    Reference head;
    GitObject object;
    Commit commit;
    Index index;
    TreeBuilder treeBuilder;
    Remote anonymous;
    try (Repository repository =
        Repository.clone(fixture.url(Fixture.submoduleRepositoryName(format)), target)) {
      head = repository.head();
      object = repository.revParse("HEAD");
      commit = object.peelToCommit();
      index = repository.index();
      treeBuilder = repository.treeBuilder();
      anonymous = repository.remoteAnonymous("https://user:secret@host.invalid/repo.git");

      assertThat(head).hasToString("refs/heads/main");
      assertThat(object).hasToString("commit " + tip);
      assertThat(commit).hasToString("commit " + tip);
      assertThat(index).hasToString("index");
      assertThat(treeBuilder).hasToString("tree builder");
      assertThat(anonymous).hasToString("https://user:***@host.invalid/repo.git");
    }

    assertThat(head).hasToString("Reference (closed)");
    assertThat(object).hasToString("GitObject (closed)");
    assertThat(commit).hasToString("Commit (closed)");
    assertThat(index).hasToString("Index (closed)");
    assertThat(treeBuilder).hasToString("TreeBuilder (closed)");
    assertThat(anonymous).hasToString("Remote (closed)");
  }

  @Test
  void aShallowSubmoduleUpdateChecksOutARecordedCommitBehindTheDefaultBranch(@TempDir Path scratch) {
    String middle = fixture.history(format).middle();
    Path workTree = scratch.resolve("work");
    git(scratch, "init", "-q", "--object-format=" + format, "-b", "main", workTree.toString());
    git(workTree, "submodule", "add", "-q", fixture.url(Fixture.submoduleRepositoryName(format)), "lib");
    git(workTree.resolve("lib"), "checkout", "-q", middle);
    git(workTree, "commit", "-q", "-am", "lib at two, behind main");
    String served = format + "-behind-superproject.git";
    git(scratch, "clone", "-q", "--bare", "--no-local", workTree.toString(),
        root.resolve("served").resolve(served).toString());

    try (Repository superproject = Repository.clone(fixture.url(served), target)) {
      Submodule lib = superproject.submodules().getFirst();
      assertThat(lib.headId()).contains(Oid.fromString(middle));

      lib.update(new FetchOptions().depth(1));

      assertThat(lib.workTreeId()).contains(Oid.fromString(middle));
      try (Repository submodule = Repository.open(target.resolve("lib"))) {
        assertThat(submodule.isShallow()).isTrue();
      }
    }
    assertThat(git(target.resolve("lib"), "rev-parse", "HEAD")).isEqualTo(middle);
    assertThat(git(target, "status", "--porcelain")).isEmpty();
  }

  @Test
  void aShallowSubmoduleUpdateGetsARecordedTipFromTheBranchesLikeGit() {
    String tip = fixture.history(format).tip();

    try (Repository superproject =
        Repository.clone(fixture.url(Fixture.superprojectRepositoryName(format)), target)) {
      Submodule lib = superproject.submodules().getFirst();
      assertThat(lib.headId()).contains(Oid.fromString(tip));

      lib.update(new FetchOptions().depth(1));

      assertThat(lib.workTreeId()).contains(Oid.fromString(tip));
      try (Repository submodule = Repository.open(target.resolve("lib"))) {
        assertThat(submodule.isShallow()).isTrue();
      }
    }
    Path lib = target.resolve("lib");
    assertThat(git(lib, "rev-parse", "HEAD", "refs/remotes/origin/main")).isEqualTo(tip + "\n" + tip);
    assertThat(git(lib, "for-each-ref", "--format=%(refname)", "refs/remotes")).isEqualTo("refs/remotes/origin/main");
    assertThat(git(lib, "config", "--get-all", "remote.origin.fetch"))
        .isEqualTo("+refs/heads/main:refs/remotes/origin/main");
  }

  @ParameterizedTest
  @ValueSource(strings = {"detached", "tag"})
  void aShallowSubmoduleUpdateFetchesTheConfiguredBranchesWhenTheRemoteHeadNamesNoBranch(
      String head, @TempDir Path scratch) {
    String tip = fixture.history(format).tip();
    String submoduleName = format + "-" + head + "-head-submodule.git";
    Path submodule = root.resolve("served").resolve(submoduleName);
    git(scratch, "clone", "-q", "--bare", "--no-local",
        fixture.localPath(Fixture.submoduleRepositoryName(format)).toString(), submodule.toString());
    if (head.equals("detached")) {
      git(submodule, "update-ref", "--no-deref", "HEAD", fixture.history(format).middle());
    } else {
      git(submodule, "tag", "v1", tip);
      git(submodule, "symbolic-ref", "HEAD", "refs/tags/v1");
    }
    Path workTree = scratch.resolve("work");
    git(scratch, "init", "-q", "--object-format=" + format, "-b", "main", workTree.toString());
    git(workTree, "submodule", "add", "-q", fixture.url(submoduleName), "lib");
    git(workTree.resolve("lib"), "checkout", "-q", tip);
    git(workTree, "commit", "-q", "-am", "lib at the tip");
    String served = format + "-" + head + "-head-superproject.git";
    git(scratch, "clone", "-q", "--bare", "--no-local", workTree.toString(),
        root.resolve("served").resolve(served).toString());

    try (Repository superproject = Repository.clone(fixture.url(served), target)) {
      Submodule lib = superproject.submodules().getFirst();

      lib.update(new FetchOptions().depth(1));

      assertThat(lib.workTreeId()).contains(Oid.fromString(tip));
    }
    Path lib = target.resolve("lib");
    assertThat(git(lib, "for-each-ref", "--format=%(refname)", "refs/remotes"))
        .isEqualTo("refs/remotes/origin/feature\nrefs/remotes/origin/main");
    assertThat(git(lib, "config", "--get-all", "remote.origin.fetch")).isEqualTo("+refs/heads/*:refs/remotes/origin/*");
  }

  @Test
  void aShallowSubmoduleUpdateOfAClonedSubmoduleFetchesItsConfiguredBranchesThenTheMissingCommit() {
    String feature = fixture.history(format).feature();
    try (Repository superproject =
        Repository.clone(fixture.url(Fixture.superprojectRepositoryName(format)), target)) {
      superproject.submodules().getFirst().update(new FetchOptions().depth(1));
    }
    git(target, "update-index", "--cacheinfo", "160000," + feature + ",lib");
    git(target, "commit", "-q", "-m", "lib at feature");

    try (Repository superproject = Repository.open(target)) {
      Submodule lib = superproject.submodules().getFirst();
      assertThat(lib.headId()).contains(Oid.fromString(feature));

      lib.update(new FetchOptions().depth(1));

      assertThat(lib.workTreeId()).contains(Oid.fromString(feature));
    }
    Path lib = target.resolve("lib");
    assertThat(git(lib, "config", "--get-all", "remote.origin.fetch"))
        .isEqualTo("+refs/heads/main:refs/remotes/origin/main");
    assertThat(git(lib, "for-each-ref", "--format=%(refname)", "refs/remotes")).isEqualTo("refs/remotes/origin/main");
  }

  @Test
  void aShallowSubmoduleUpdateNeedsNoOriginWhenTheRecordedCommitIsAlreadyThere() {
    try (Repository superproject =
        Repository.clone(fixture.url(Fixture.superprojectRepositoryName(format)), target)) {
      Submodule lib = superproject.submodules().getFirst();
      lib.update(new FetchOptions().depth(1));
      git(target.resolve("lib"), "remote", "remove", "origin");

      lib.update(new FetchOptions().depth(1));

      assertThat(lib.workTreeId()).isEqualTo(lib.headId());
    }
  }

  @Test
  void aFailedSubmoduleUpdateLeavesNothingThatBlocksTheNextOne() throws IOException {
    try (GitHttpBackend server = fixture.startOwnServer();
        Repository superproject = Repository.clone(server.url(Fixture.superprojectRepositoryName(format)), target)) {
      superproject.config().set("submodule.lib.url", server.url(Fixture.submoduleRepositoryName(format)));
      Submodule lib = superproject.submodules().getFirst();
      server.respondServiceUnavailableToNextRequests(1);

      assertThatThrownBy(lib::update)
          .isInstanceOfSatisfying(
              GitException.class, e -> assertThat(e.isTransientNetworkFailure()).isTrue());
      assertThat(superproject.gitDir().resolve("modules").resolve("lib")).doesNotExist();

      lib.update();
      assertThat(lib.workTreeId()).isEqualTo(lib.headId());
    }
  }

  @Test
  void addingASubmoduleRetriesATransientFailureFromAFreshEmptyClone() throws IOException {
    String tip = fixture.history(format).tip();
    FetchOptions retrying =
        new FetchOptions()
            .retryer(new Retryer.Default(2, Duration.ZERO, Duration.ZERO))
            .logLevel(Logger.Level.NONE);

    try (GitHttpBackend server = fixture.startOwnServer();
        Repository parent = Repository.init(target, new InitOptions().objectFormat(format))) {
      server.respondServiceUnavailableToNextRequests(1);

      Submodule lib = parent.addSubmodule(server.url(Fixture.submoduleRepositoryName(format)), "lib", retrying);

      assertThat(lib.workTreeId()).contains(Oid.fromString(tip));
    }
    assertThat(git(target, "ls-files", "--stage", "lib")).isEqualTo("160000 " + tip + " 0\tlib");
  }

  @Test
  void refusesToUpdateASubmoduleIntoANonEmptyPathAndKeepsItsFiles() throws IOException {
    try (Repository superproject =
        Repository.clone(fixture.url(Fixture.superprojectRepositoryName(format)), target)) {
      Path ownFile =
          Files.writeString(Files.createDirectories(target.resolve("lib")).resolve("notes.txt"), "mine");
      Submodule lib = superproject.submodules().getFirst();

      assertThatThrownBy(() -> lib.update(new FetchOptions().retryer(new Retryer.Default())))
          .isInstanceOfSatisfying(
              GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.EXISTS))
          .hasMessageContaining("exists and is not an empty directory");
      assertThat(ownFile).hasContent("mine");
      assertThat(lib.workTreeId()).isEmpty();
    }
  }

  @ParameterizedTest
  @ValueSource(booleans = {false, true})
  void refusesLocalSubmoduleUrlsUnlessTheFileProtocolIsAllowed(boolean asFileUrl) {
    Path local = fixture.localPath(Fixture.submoduleRepositoryName(format));
    String localUrl = asFileUrl ? local.toUri().toString() : local.toString();

    try (Repository superproject =
        Repository.clone(fixture.url(Fixture.superprojectRepositoryName(format)), target)) {
      try (Config config = superproject.config()) {
        config.set("submodule.lib.url", localUrl);
      }
      Submodule lib = superproject.submodules().getFirst();

      assertThatThrownBy(lib::update)
          .isInstanceOfSatisfying(
              GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.NOT_SUPPORTED))
          .hasMessageContaining("transport 'file' not allowed");
      assertThat(lib.workTreeId()).isEmpty();

      lib.update(new FetchOptions().allowFileProtocol(true));
      assertThat(lib.workTreeId()).isEqualTo(lib.headId());
    }
  }

  @Test
  void submoduleCredentialsGoOnlyToTheParentOrigin() throws IOException {
    FetchOptions options =
        new FetchOptions()
            .credentials(Fixture.USERNAME, Fixture.PASSWORD)
            .logLevel(Logger.Level.NONE);

    try (GitHttpBackend server = fixture.startOwnServer();
        Repository superproject = Repository.clone(server.url(Fixture.superprojectRepositoryName(format)), target)) {
      String otherOrigin = server.otherOrigin();
      superproject.config().set("submodule.lib.url", server.otherOriginUrl(Fixture.privateRepositoryName(format)));
      Submodule lib = superproject.submodules().getFirst();

      assertThatThrownBy(() -> lib.update(options))
          .isInstanceOfSatisfying(
              GitException.class,
              e -> {
                assertThat(e.code()).isEqualTo(ErrorCode.AUTH);
                assertThat(e.getMessage()).contains(otherOrigin);
              });
      assertThat(server.authorizedRequests()).noneMatch(request -> request.startsWith(otherOrigin));
    }
  }

  @Test
  void submoduleCredentialsGoToAnyPathOnTheParentOrigin() {
    FetchOptions options = new FetchOptions().credentials(Fixture.USERNAME, Fixture.PASSWORD);

    try (Repository superproject =
        Repository.clone(fixture.url(Fixture.superprojectRepositoryName(format)), target)) {
      superproject.config().set("submodule.lib.url", fixture.url(Fixture.privateRepositoryName(format)));
      Submodule lib = superproject.submodules().getFirst();

      lib.update(options);

      assertThat(lib.workTreeId()).isEqualTo(lib.headId());
    }
  }

  @Test
  void retryingASubmoduleKeepsTheGitDirOfASiblingNamedLikeItsPath(@TempDir Path scratch)
      throws IOException {
    String refused = ConnectionFailureTest.refusedUrl();
    String submoduleUrl = fixture.url(Fixture.submoduleRepositoryName(format));
    Path workTree = scratch.resolve("work");
    git(scratch, "init", "-q", "--object-format=" + format, "-b", "main", workTree.toString());
    git(workTree, "submodule", "add", "-q", "--name", "lib", submoduleUrl, "a");
    git(workTree, "submodule", "add", "-q", "--name", "a", submoduleUrl, "b");
    git(workTree, "config", "-f", ".gitmodules", "submodule.a.url", refused);
    git(workTree, "commit", "-q", "-am", "submodules lib at a, a at b");
    String served = format + "-renamed-submodules.git";
    git(scratch, "clone", "-q", "--bare", "--no-local", workTree.toString(),
        root.resolve("served").resolve(served).toString());
    FetchOptions retrying =
        new FetchOptions()
            .retryer(new Retryer.Default(1, Duration.ZERO, Duration.ZERO))
            .logLevel(Logger.Level.NONE);

    try (Repository superproject = Repository.clone(fixture.url(served), target)) {
      Submodule lib = submodule(superproject, "lib");
      lib.update();
      git(target.resolve("a"), "update-ref", "refs/heads/marker", "HEAD");

      assertThatThrownBy(() -> submodule(superproject, "a").update(retrying))
          .isInstanceOfSatisfying(
              GitException.class, e -> assertThat(e.isTransientNetworkFailure()).isTrue());
    }
    try (Repository sibling = Repository.open(target.resolve("a"));
        GitObject marker = sibling.revParse("refs/heads/marker")) {
      assertThat(marker.id()).isEqualTo(Oid.fromString(fixture.history(format).tip()));
    }
  }

  @Test
  void aBareRepositoryListsNoSubmodules() {
    try (Repository superproject =
        new CloneBuilder()
            .bare(true)
            .clone(fixture.url(Fixture.superprojectRepositoryName(format)), target)) {
      assertThatThrownBy(superproject::submodules)
          .isInstanceOf(GitException.class)
          .hasMessageContaining("without a working tree");
    }
  }

  @Test
  void aCloneRefusesToCheckOutASymlinkedGitmodules(@TempDir Path scratch) throws IOException {
    Path workTree = scratch.resolve("work");
    git(scratch, "init", "-q", "--object-format=" + format, "-b", "main", workTree.toString());
    Files.writeString(workTree.resolve("modules"), "[submodule \"lib\"]\n\tpath = lib\n");
    Files.writeString(workTree.resolve("link"), "modules");
    ByteArrayOutputStream tree = new ByteArrayOutputStream();
    tree.writeBytes("120000 .gitmodules\0".getBytes(StandardCharsets.UTF_8));
    tree.writeBytes(Oid.fromString(git(workTree, "hash-object", "-w", "link")).toBytes());
    tree.writeBytes("100644 modules\0".getBytes(StandardCharsets.UTF_8));
    tree.writeBytes(Oid.fromString(git(workTree, "hash-object", "-w", "modules")).toBytes());
    Files.write(workTree.resolve("tree"), tree.toByteArray());
    String treeId = git(workTree, "hash-object", "-w", "-t", "tree", "--literally", "tree");
    String commit = git(workTree, "commit-tree", treeId, "-m", "symlinked .gitmodules");
    git(workTree, "update-ref", "refs/heads/main", commit);
    String served = format + "-symlinked-gitmodules.git";
    git(scratch, "clone", "-q", "--bare", "--no-local", workTree.toString(),
        root.resolve("served").resolve(served).toString());

    assertThatThrownBy(() -> Repository.clone(fixture.url(served), target))
        .isInstanceOfSatisfying(
            GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.GENERIC))
        .hasMessageContaining("invalid path '.gitmodules'");
  }

  @Test
  void pushesOverHttpUnlessTheRepositoryIsSha256() throws IOException {
    String served = format + "-push-target.git";
    Path origin = fixture.localPath(served);
    git(root, "init", "-q", "--bare", "--object-format=" + format, origin.toString());
    git(origin, "config", "http.receivepack", "true");
    Signature author = Signature.now("libgit4j", "libgit4j@example.invalid");

    try (Repository repository = Repository.init(target, new InitOptions().objectFormat(format));
        Index index = repository.index();
        Remote remote = repository.remoteAnonymous(fixture.url(served))) {
      Files.writeString(target.resolve("file"), "pushed\n");
      index.addAll();
      Oid commit = repository.commit("refs/heads/main", author, author, "pushed", index.writeTree(), List.of());
      List<String> refspecs = List.of("refs/heads/main:refs/heads/main");

      if (format == ObjectFormat.SHA256) {
        assertThatThrownBy(() -> remote.push(refspecs))
            .isInstanceOfSatisfying(
                GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.NOT_SUPPORTED));
      } else {
        remote.push(refspecs);
        assertThat(git(origin, "rev-parse", "refs/heads/main")).isEqualTo(commit.toString());
      }
    }
  }

  @Test
  void sendsPushOptionsToTheServerHooksLikeGitPushO() throws IOException {
    String served = format + "-push-options-target.git";
    Path origin = fixture.localPath(served);
    git(root, "init", "-q", "--bare", "--object-format=" + format, origin.toString());
    git(origin, "config", "http.receivepack", "true");
    Path hook = origin.resolve("hooks").resolve("pre-receive");
    Files.writeString(
        hook,
        "#!/bin/sh\n"
            + "printf '%s\\n' \"$GIT_PUSH_OPTION_COUNT\" \"$GIT_PUSH_OPTION_0\" \"$GIT_PUSH_OPTION_1\""
            + " > push-options\n");
    if (Files.getFileStore(hook).supportsFileAttributeView(PosixFileAttributeView.class)) {
      Files.setPosixFilePermissions(hook, PosixFilePermissions.fromString("rwxr-xr-x"));
    }
    Signature author = Signature.now("libgit4j", "libgit4j@example.invalid");

    try (Repository repository = Repository.init(target, new InitOptions().objectFormat(format));
        Index index = repository.index();
        Remote remote = repository.remoteAnonymous(fixture.url(served))) {
      Files.writeString(target.resolve("file"), "pushed\n");
      index.addAll();
      repository.commit("refs/heads/main", author, author, "pushed", index.writeTree(), List.of());
      List<String> refspecs = List.of("refs/heads/main:refs/heads/main");
      FetchOptions options = new FetchOptions().pushOptions(List.of("ci.skip", "topic=one two"));

      if (format == ObjectFormat.SHA256) {
        assertThatThrownBy(() -> remote.push(refspecs, options))
            .isInstanceOfSatisfying(
                GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.NOT_SUPPORTED));
        return;
      }
      assertThatThrownBy(() -> remote.push(refspecs, options))
          .hasMessageContaining("push-options not supported by remote")
          .isInstanceOfSatisfying(
              GitException.class,
              e -> {
                assertThat(e.code()).isEqualTo(ErrorCode.GENERIC);
                assertThat(e.errorClass()).isEqualTo(ErrorClass.INVALID);
              });
      assertThat(origin.resolve("push-options")).doesNotExist();

      git(origin, "config", "receive.advertisePushOptions", "true");
      remote.push(refspecs, options);
    }
    assertThat(origin.resolve("push-options")).hasContent("2\nci.skip\ntopic=one two");
  }

  @Test
  void pushesToThePushUrlWhenTheRemoteHasOne() throws IOException {
    String served = format + "-push-url-target.git";
    Path origin = fixture.localPath(served);
    git(root, "init", "-q", "--bare", "--object-format=" + format, origin.toString());
    git(origin, "config", "http.receivepack", "true");
    String pushUrl = fixture.url(served);
    Signature author = Signature.now("libgit4j", "libgit4j@example.invalid");
    List<String> refspecs = List.of("refs/heads/main:refs/heads/main");
    RecordingLogger logger = new RecordingLogger();
    FetchOptions options = new FetchOptions().logger(logger).logLevel(Logger.Level.BASIC);

    try (Repository repository = Repository.init(target, new InitOptions().objectFormat(format));
        Index index = repository.index()) {
      git(target, "remote", "add", "origin", root.resolve("never-pushed-to.git").toString());
      git(target, "remote", "set-url", "--push", "origin", pushUrl);
      Files.writeString(target.resolve("file"), "pushed\n");
      index.addAll();
      Oid commit = repository.commit("refs/heads/main", author, author, "pushed", index.writeTree(), List.of());

      try (Remote remote = repository.findRemote("origin")) {
        assertThat(remote.pushUrl()).isEqualTo(pushUrl);
        if (format == ObjectFormat.SHA256) {
          assertThatThrownBy(() -> remote.push(refspecs, options))
              .isInstanceOfSatisfying(
                  GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.NOT_SUPPORTED))
              .hasMessageContaining(pushUrl);
        } else {
          remote.push(refspecs, options);
          assertThat(git(origin, "rev-parse", "refs/heads/main")).isEqualTo(commit.toString());
          assertThat(logger.startedOperations).containsExactly(new Operation.Push(pushUrl, refspecs));
        }
      }
    }
  }

  private static Submodule submodule(Repository superproject, String name) {
    return superproject.submodules().stream().filter(s -> s.name().equals(name)).findFirst().orElseThrow();
  }
}
