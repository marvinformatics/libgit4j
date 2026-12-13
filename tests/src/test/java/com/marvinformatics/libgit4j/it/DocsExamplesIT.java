package com.marvinformatics.libgit4j.it;

import static java.nio.charset.StandardCharsets.UTF_8;
import static java.util.Locale.ROOT;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import com.marvinformatics.libgit4j.AnnotatedCommit;
import com.marvinformatics.libgit4j.ApplyLocation;
import com.marvinformatics.libgit4j.ArchiveFormat;
import com.marvinformatics.libgit4j.ArchiveOptions;
import com.marvinformatics.libgit4j.Blob;
import com.marvinformatics.libgit4j.CheckoutOptions;
import com.marvinformatics.libgit4j.CheckoutResult;
import com.marvinformatics.libgit4j.CloneBuilder;
import com.marvinformatics.libgit4j.CloneOptions;
import com.marvinformatics.libgit4j.Commit;
import com.marvinformatics.libgit4j.CommitGraphWriter;
import com.marvinformatics.libgit4j.CommitResult;
import com.marvinformatics.libgit4j.CommitSignature;
import com.marvinformatics.libgit4j.Config;
import com.marvinformatics.libgit4j.Diff;
import com.marvinformatics.libgit4j.DiffFormat;
import com.marvinformatics.libgit4j.DiffLine;
import com.marvinformatics.libgit4j.DiffLineStats;
import com.marvinformatics.libgit4j.DiffLineType;
import com.marvinformatics.libgit4j.DiffOptions;
import com.marvinformatics.libgit4j.DiffResult;
import com.marvinformatics.libgit4j.DiffStats;
import com.marvinformatics.libgit4j.ErrorClass;
import com.marvinformatics.libgit4j.ErrorCode;
import com.marvinformatics.libgit4j.FetchOptions;
import com.marvinformatics.libgit4j.FetchResult;
import com.marvinformatics.libgit4j.FileMode;
import com.marvinformatics.libgit4j.Filter;
import com.marvinformatics.libgit4j.FilterRegistration;
import com.marvinformatics.libgit4j.FilterSource;
import com.marvinformatics.libgit4j.Git;
import com.marvinformatics.libgit4j.GitBuilder;
import com.marvinformatics.libgit4j.GitException;
import com.marvinformatics.libgit4j.GitObject;
import com.marvinformatics.libgit4j.Index;
import com.marvinformatics.libgit4j.IndexEntry;
import com.marvinformatics.libgit4j.InitOptions;
import com.marvinformatics.libgit4j.Libgit4j;
import com.marvinformatics.libgit4j.LogResult;
import com.marvinformatics.libgit4j.Logger;
import com.marvinformatics.libgit4j.MergeAnalysis;
import com.marvinformatics.libgit4j.MergeAnalysisResult;
import com.marvinformatics.libgit4j.MergeOptions;
import com.marvinformatics.libgit4j.MergeResult;
import com.marvinformatics.libgit4j.NameRevOptions;
import com.marvinformatics.libgit4j.ObjectFormat;
import com.marvinformatics.libgit4j.ObjectType;
import com.marvinformatics.libgit4j.Oid;
import com.marvinformatics.libgit4j.Operation;
import com.marvinformatics.libgit4j.PackBuilder;
import com.marvinformatics.libgit4j.Patch;
import com.marvinformatics.libgit4j.PullResult;
import com.marvinformatics.libgit4j.PushOptions;
import com.marvinformatics.libgit4j.PushResult;
import com.marvinformatics.libgit4j.PushUpdate;
import com.marvinformatics.libgit4j.Rebase;
import com.marvinformatics.libgit4j.Reference;
import com.marvinformatics.libgit4j.Remote;
import com.marvinformatics.libgit4j.RemoteResult;
import com.marvinformatics.libgit4j.Repository;
import com.marvinformatics.libgit4j.ResetType;
import com.marvinformatics.libgit4j.Retryer;
import com.marvinformatics.libgit4j.Revwalk;
import com.marvinformatics.libgit4j.RmResult;
import com.marvinformatics.libgit4j.ShowResult;
import com.marvinformatics.libgit4j.Signature;
import com.marvinformatics.libgit4j.Signer;
import com.marvinformatics.libgit4j.Sort;
import com.marvinformatics.libgit4j.SshKey;
import com.marvinformatics.libgit4j.StashResult;
import com.marvinformatics.libgit4j.Status;
import com.marvinformatics.libgit4j.StatusEntry;
import com.marvinformatics.libgit4j.StatusResult;
import com.marvinformatics.libgit4j.Submodule;
import com.marvinformatics.libgit4j.SubmoduleUpdateResult;
import com.marvinformatics.libgit4j.Tags;
import com.marvinformatics.libgit4j.Tree;
import com.marvinformatics.libgit4j.TreeBuilder;
import com.marvinformatics.libgit4j.TreeEntry;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import org.apache.sshd.common.config.keys.KeyUtils;
import org.apache.sshd.common.digest.BuiltinDigests;
import org.apache.sshd.common.keyprovider.KeyPairProvider;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.parallel.ResourceLock;
import org.junit.jupiter.params.Parameter;

/**
 * The examples on the docs site's Examples and Going deeper pages. {@link DocsExamplesTest} checks
 * that each method body here is the code block a page shows under the method's name, so the pages
 * cannot drift.
 */
@BothFormats
class DocsExamplesIT {

  @TempDir static Path root;
  @TempDir Path directory;

  private static Fixture fixture;
  private static SshSigner sshSigner;
  private static SshGitServer sshServer;
  private static Path keyFile;
  private static String pinnedFingerprint;

  @Parameter ObjectFormat format;

  private String sshUrl;
  private String url;
  private String privateUrl;
  private String superprojectUrl;
  private String token;
  private String commitId;
  private Path localSubmodule;

  @BeforeAll
  static void startGitHttpBackendAndSshServer() throws IOException, GeneralSecurityException {
    fixture = new Fixture(root);
    sshSigner = SshSigner.generate(root);
    KeyPair hostKey = KeyUtils.generateKeyPair(KeyPairProvider.SSH_ED25519, 256);
    pinnedFingerprint = KeyUtils.getFingerPrint(BuiltinDigests.sha256, hostKey.getPublic());
    sshServer = new SshGitServer(fixture.localPath("").normalize(), hostKey);
    KeyPair clientKey = KeyUtils.generateKeyPair(KeyPairProvider.SSH_ED25519, 256);
    sshServer.authorize(clientKey.getPublic());
    keyFile = root.resolve("id_ed25519");
    SshGitServer.writePrivateKey(clientKey, null, keyFile);
  }

  @AfterAll
  static void stopGitHttpBackendAndSshServer() throws IOException {
    sshServer.close();
    fixture.close();
  }

  @BeforeEach
  void nameTheFixture() throws IOException {
    directory = directory.toRealPath();
    url =fixture.url(Fixture.permissiveRepositoryName(format));
    sshUrl = sshServer.url(Fixture.permissiveRepositoryName(format));
    privateUrl = fixture.url(Fixture.privateRepositoryName(format));
    superprojectUrl = fixture.url(Fixture.superprojectRepositoryName(format));
    token = Fixture.PASSWORD;
    commitId = fixture.history(format).middle();
    localSubmodule = fixture.localPath(Fixture.submoduleRepositoryName(format));
  }

  @Test
  void initARepository() {
    try (Repository repository = Repository.init(directory)) {
      assertThat(repository.isBare()).isFalse();
      assertThat(repository.workTree()).contains(directory);
    }
  }

  @Test
  void initABareSha256RepositoryOnItsOwnBranch() throws IOException {
    InitOptions options =
        new InitOptions().bare(true).objectFormat(ObjectFormat.SHA256).initialBranch("trunk");

    try (Repository repository = Repository.init(directory, options)) {
      assertThat(repository.isBare()).isTrue();
      assertThat(repository.objectFormat()).isEqualTo(ObjectFormat.SHA256);
      assertThat(Files.readString(repository.gitDir().resolve("HEAD")))
          .isEqualTo("ref: refs/heads/trunk\n");
    }
  }

  @Test
  void openARepository() {
    Repository.init(directory).close();

    try (Repository repository = Repository.open(directory)) {
      assertThat(repository.gitDir()).isEqualTo(directory.resolve(".git"));
    }
  }

  @Test
  void cloneARepository() {
    try (Repository repository = Repository.clone(url, directory);
        Reference head = repository.head();
        Commit commit = head.peelToCommit()) {
      assertThat(head.name()).isEqualTo("refs/heads/main");
      assertThat(commit.summary()).isEqualTo("three");
    }
  }

  @Test
  void cloneTheObjectFormatTheServerUses() {
    try (Repository repository = Repository.clone(url, directory)) {
      assertThat(repository.objectFormat()).isEqualTo(format);
    }
  }

  @Test
  void cloneABranch() {
    try (Repository repository = new CloneBuilder().branch("feature").clone(url, directory);
        Reference head = repository.head()) {
      assertThat(head.name()).isEqualTo("refs/heads/feature");
    }
  }

  @Test
  void cloneOneCommitShallow() {
    try (Repository repository =
            new CloneBuilder()
                .revision(commitId)
                .fetchOptions(new FetchOptions().depth(1))
                .clone(url, directory);
        GitObject head = repository.revParse("HEAD")) {
      assertThat(head.id()).hasToString(commitId);
      assertThat(repository.isShallow()).isTrue();
    }
  }

  @Test
  void cloneBare() {
    try (Repository repository = new CloneBuilder().bare(true).clone(url, directory)) {
      assertThat(repository.isBare()).isTrue();
      assertThat(repository.workTree()).isEmpty();
    }
  }

  @Test
  void cloneWithCredentials() {
    FetchOptions options = new FetchOptions().credentials("x-access-token", token);

    try (Repository repository =
        new CloneBuilder().fetchOptions(options).clone(privateUrl, directory)) {
      assertThat(repository.isShallow()).isFalse();
    }
  }

  @Test
  void cloneOverSshWithAKeyFile() {
    FetchOptions options = new FetchOptions()
        .sshKey(SshKey.fromFile(keyFile))
        .hostKeyCheck(hostKey -> hostKey.knownHost() || hostKey.fingerprint().equals(Optional.of(pinnedFingerprint)));

    try (Repository repository = new CloneBuilder().fetchOptions(options).clone(sshUrl, directory)) {
      assertThat(repository.isShallow()).isFalse();
    }
  }

  @Test
  void retryTransientNetworkFailures() {
    Retryer retryer = new Retryer.Default(3, Duration.ofSeconds(1), Duration.ofSeconds(30));
    FetchOptions options = new FetchOptions().retryer(retryer);

    try (Repository repository = new CloneBuilder().fetchOptions(options).clone(url, directory)) {
      assertThat(repository.isShallow()).isFalse();
    }
  }

  @Test
  void logProgressToYourOwnLogger() {
    List<String> lines = new ArrayList<>();
    Logger logger =
        new Logger() {
          @Override
          protected void log(Operation operation, String template, Object... args) {
            lines.add(template.formatted(args));
          }
        };

    new CloneBuilder()
        .fetchOptions(new FetchOptions().logger(logger).logLevel(Logger.Level.BASIC))
        .clone(url, directory)
        .close();

    assertThat(lines).anyMatch(line -> line.startsWith("HEAD is now at "));
  }

  @Test
  void resolveARevision() {
    try (Repository repository = Repository.clone(url, directory);
        GitObject parent = repository.revParse("HEAD~1");
        Commit commit = parent.peelToCommit()) {
      assertThat(parent.type()).isEqualTo(ObjectType.COMMIT);
      assertThat(parent.id()).isEqualTo(Oid.fromString(commitId));
      assertThat(commit.message()).isEqualTo("two\n");
    }
  }

  @Test
  void nameACommit() {
    try (Repository repository = Repository.clone(url, directory)) {
      Oid middle = Oid.fromString(commitId);
      assertThat(repository.nameRev(middle)).contains("main~1");

      repository.tagLightweight("v1", middle, false);
      assertThat(repository.nameRev(middle)).contains("tags/v1");
      assertThat(repository.nameRev(middle, new NameRevOptions().tags(true))).contains("v1");
    }
  }

  @Test
  void readFilesAtACommit() {
    try (Repository repository = Repository.clone(url, directory);
        GitObject parent = repository.revParse("HEAD~1");
        Tree tree = parent.peelToTree();
        GitObject file = repository.revParse("HEAD~1:two");
        Blob blob = file.peelToBlob()) {
      assertThat(tree.entries())
          .extracting(TreeEntry::name, TreeEntry::mode)
          .containsExactly(tuple("one", FileMode.BLOB), tuple("two", FileMode.BLOB));
      assertThat(new String(blob.content(), StandardCharsets.UTF_8)).isEqualTo("two\n");
    }
  }

  @Test
  void readAndWriteConfig() {
    try (Repository repository = Repository.clone(url, directory);
        Config config = repository.config()) {
      assertThat(config.get("remote.origin.url")).contains(url);

      config.set("core.autocrlf", "false");

      assertThat(config.get("core.autocrlf")).contains("false");
    }
  }

  @Test
  void readAConfigFile() throws IOException {
    Path file = Files.writeString(directory.resolve("settings"), "[user]\n\tname = Ada\n");

    try (Config config = Config.open(file)) {
      assertThat(config.get("user.name")).contains("Ada");
    }
  }

  @Test
  void addARemoteAndFetch() {
    try (Repository repository = Repository.init(directory, new InitOptions().objectFormat(format));
        Remote origin = repository.addRemote("origin", url)) {
      origin.fetch(new FetchOptions().tags(Tags.NONE));

      try (GitObject main = repository.revParse("refs/remotes/origin/main")) {
        assertThat(main.type()).isEqualTo(ObjectType.COMMIT);
      }
    }
  }

  @Test
  void fetchOneCommitShallow() {
    try (Repository repository = Repository.init(directory, new InitOptions().objectFormat(format));
        Remote origin = repository.addRemote("origin", url)) {
      origin.fetch(List.of(commitId + ":refs/remotes/origin/pinned"), new FetchOptions().depth(1));

      assertThat(repository.isShallow()).isTrue();
    }
  }

  @Test
  void manageRemotesAndFetchWithPrune() {
    try (Repository repository = Repository.init(directory, new InitOptions().objectFormat(format))) {
      repository.addRemote("origin", "https://example.com/old.git").close();
      repository.remoteSetUrl("origin", url);
      repository.addRemote("backup", url).close();
      repository.remoteDelete("backup");

      assertThat(repository.remotes()).containsExactly("origin");
      try (Remote origin = repository.findRemote("origin")) {
        origin.fetch(new FetchOptions().prune(true));
      }
    }
  }

  @Test
  void pull() {
    try (Repository repository = Repository.clone(url, directory)) {
      try (GitObject behind = repository.revParse(commitId)) {
        repository.reset(behind, ResetType.HARD);
      }

      try (Remote origin = repository.findRemote("origin")) {
        origin.fetch();
      }
      try (Reference head = repository.head();
          AnnotatedCommit theirs = repository.annotatedCommitFromRevspec("refs/remotes/origin/main")) {
        MergeAnalysisResult analysis = repository.mergeAnalysis(List.of(theirs));
        if (analysis.analysis().contains(MergeAnalysis.FASTFORWARD)) {
          try (GitObject target = repository.revParse(theirs.id().toString())) {
            repository.checkoutTree(target);
          }
          head.setTarget(theirs.id(), "pull: Fast-forward").close();
        } else if (analysis.analysis().contains(MergeAnalysis.NORMAL)) {
          repository.merge(List.of(theirs), new MergeOptions(), new CheckoutOptions());
          try (Index index = repository.index()) {
            if (!index.hasConflicts()) {
              Signature me = Signature.now("Jane Doe", "jane@example.com");
              List<Oid> parents = List.of(head.target().orElseThrow(), theirs.id());
              repository.commit("HEAD", me, me, "Merge origin/main", index.writeTree(), parents);
              repository.stateCleanup();
            }
          }
        }
      }
    }
    assertThat(directory.resolve("three")).exists();
  }

  @Test
  void fetchACustomRefspecAndCheckItOut() {
    try (Repository repository = Repository.clone(url, directory);
        Remote origin = repository.findRemote("origin")) {
      origin.fetch(List.of("+refs/heads/feature:refs/remotes/origin/review"));

      try (GitObject review = repository.revParse("refs/remotes/origin/review")) {
        repository.checkoutTree(review);
        repository.setHeadDetached(review.id());
      }
    }
    assertThat(directory.resolve("feature")).exists();
  }

  @Test
  void checkOutACommitDetached() {
    try (Repository repository = Repository.clone(url, directory);
        GitObject commit = repository.revParse(commitId)) {
      repository.checkoutTree(commit);
      repository.setHeadDetached(commit.id());

      try (Reference head = repository.head()) {
        assertThat(head.name()).isEqualTo("HEAD");
      }
    }
    assertThat(directory.resolve("three")).doesNotExist();
  }

  @Test
  void updateSubmodules() {
    try (Repository superproject = Repository.clone(superprojectUrl, directory)) {
      for (Submodule submodule : superproject.submodules()) {
        submodule.update();

        assertThat(submodule.workTreeId()).isEqualTo(submodule.headId());
      }
    }
  }

  @Test
  void updateASubmoduleShallow() {
    try (Repository superproject = Repository.clone(superprojectUrl, directory)) {
      Submodule lib = superproject.submodules().getFirst();

      lib.update(new FetchOptions().depth(1));

      try (Repository submodule = Repository.open(directory.resolve(lib.path()))) {
        assertThat(submodule.isShallow()).isTrue();
      }
    }
  }

  @Test
  void allowASubmoduleFromALocalPath() {
    try (Repository superproject = Repository.clone(superprojectUrl, directory);
        Config config = superproject.config()) {
      config.set("submodule.lib.url", localSubmodule.toString());
      Submodule lib = superproject.submodules().getFirst();

      lib.update(new FetchOptions().allowFileProtocol(true));

      assertThat(lib.workTreeId()).isEqualTo(lib.headId());
    }
  }

  @Test
  void addASubmoduleAndCommitIt() {
    try (Repository superproject = Repository.init(directory, new InitOptions().objectFormat(format));
        Index index = superproject.index()) {
      Submodule lib = superproject.addSubmodule(url, "lib");
      Signature author = Signature.now("Jane Doe", "jane@example.com");

      superproject.commit("HEAD", author, author, "Add lib", index.writeTree(), List.of());

      assertThat(lib.headId()).isEqualTo(lib.workTreeId());
    }
  }

  @Test
  void syncAndDeinitASubmodule() {
    try (Repository superproject = Repository.clone(superprojectUrl, directory)) {
      Submodule lib = superproject.submodules().getFirst();
      lib.update();
      lib.sync();

      lib.deinit(false);
      assertThat(lib.workTreeId()).isEmpty();
      assertThat(directory.resolve(lib.path())).isEmptyDirectory();

      lib.update();
      assertThat(lib.workTreeId()).isEqualTo(lib.headId());
    }
  }

  @Test
  void packReferencesAndObjects() {
    try (Repository repository = Repository.clone(url, directory);
        PackBuilder pack = repository.packBuilder();
        Revwalk everyReference = repository.revwalk().pushGlob("*")) {
      repository.packRefs();
      pack.insertWalk(everyReference).write();

      assertThat(directory.resolve(".git/refs/remotes/origin/main")).doesNotExist();
      assertThat(directory.resolve(".git/objects/pack/pack-" + pack.name().orElseThrow() + ".pack")).exists();
      assertThat(pack.written()).isEqualTo(pack.objectCount());
    }
  }

  @Test
  void stageAndCommit() throws IOException {
    InitOptions options = new InitOptions().objectFormat(format).initialBranch("main");
    Signature author = new Signature("Jane Doe", "jane@example.com", OffsetDateTime.parse("2026-01-02T03:04:05Z"));

    try (Repository repository = Repository.init(directory, options);
        Index index = repository.index()) {
      Files.writeString(directory.resolve("README.md"), "# Hello\n");
      index.addAll();
      index.write();

      Oid commit = repository.commit("HEAD", author, author, "Add README", index.writeTree(), List.of());

      try (Reference head = repository.head()) {
        assertThat(head.name()).isEqualTo("refs/heads/main");
        assertThat(head.target()).contains(commit);
      }
    }
  }

  @Test
  void amendACommit() throws IOException {
    Signature committer = new Signature("Jane Doe", "jane@example.com", OffsetDateTime.parse("2026-01-02T03:04:05Z"));

    try (Repository repository = Repository.clone(url, directory);
        Index index = repository.index();
        Reference head = repository.head();
        Commit tip = head.peelToCommit()) {
      Files.writeString(directory.resolve("three"), "three, fixed\n");
      index.addPath("three");
      index.write();

      Oid amended = tip.amend("HEAD", null, committer, "three, fixed\n", index.writeTree());

      try (Commit commit = repository.findCommit(amended)) {
        assertThat(commit.parentIds()).isEqualTo(tip.parentIds());
        assertThat(commit.author()).isEqualTo(tip.author());
        assertThat(commit.summary()).isEqualTo("three, fixed");
      }
    }
  }

  @Test
  void cloneCommitAndPush() throws IOException {
    Path origin = directory.resolve("origin.git");
    Path work = directory.resolve("work");
    GitBuilder jane = Git.local().withIdentity(Signature.now("Jane Doe", "jane@example.com"));

    try (Git bare = jane.clone(url, origin, new CloneOptions().bare());
        Git git = jane.clone(origin.toString(), work)) {
      Files.writeString(work.resolve("README.md"), "# Hello\n");
      git.addAll();
      System.out.println(git.commit().all().message("Add README").call());
      git.push();

      assertThat(bare.head()).isEqualTo(git.head());
    }
  }

  @Test
  void cloneCommitSignAndPush() throws IOException {
    Path origin = directory.resolve("origin.git");
    Path work = directory.resolve("work");
    GitBuilder janeSigning = Git.local()
        .withIdentity(Signature.now("Jane Doe", "jane@example.com"))
        .withSigner(Signer.ssh(sshKey()));

    try (Repository bare = new CloneBuilder().bare(true).clone(url, origin);
        Git git = janeSigning.clone(origin.toString(), work)) {
      Files.writeString(work.resolve("README.md"), "# Hello\n");

      git.addAll();
      CommitResult commit = git.commit().signed().signOff().message("Add README").call();
      PushResult push = git.push();

      assertThat(commit.toString()).startsWith("$ git commit -S -s -m 'Add README'\n[main ");
      assertThat(push.updates()).singleElement().extracting(PushUpdate::newId).isEqualTo(commit.id());
      assertThat(bare.extractSignature(commit.id())).isPresent();
    }
  }

  @Test
  void commitAsTheConfiguredUser() throws IOException {
    GitBuilder jane = Git.builder().withConfigs(Map.of("user.name", "Jane Doe", "user.email", "jane@example.com"));

    try (Git git = jane.clone(url, directory)) {
      Files.writeString(directory.resolve("README.md"), "# Hello\n");
      assertThat(git.status().call().untracked()).containsExactly("README.md");

      git.add("README.md");
      CommitResult commit = git.commit("Add README");

      try (Commit added = git.repo().findCommit(commit.id())) {
        assertThat(added.author().name()).isEqualTo("Jane Doe");
        assertThat(added.committer().email()).isEqualTo("jane@example.com");
      }
    }
  }

  @Test
  void openWithGitLocal() {
    new CloneBuilder().clone(url, directory).close();

    try (Git git = Git.local().open(directory)) {
      assertThat(git.currentBranch()).contains("refs/heads/main");
      assertThat(git.objectFormat()).isEqualTo(format);
    }
  }

  @Test
  void buildYourOwnGit() {
    GitBuilder builder = Git.builder()
        .withIdentity(Signature.now("Jane Doe", "jane@example.com"))
        .withSigner(Signer.ssh(sshKey()))
        .withConfigs(Map.of("core.autocrlf", "false"))
        .withCredentials("x-access-token", token);

    try (Git git = builder.clone(privateUrl, directory);
        Config config = git.repo().config()) {
      CommitResult commit = git.commit().allowEmpty().signed().message("Signed").call();

      assertThat(git.repo().extractSignature(commit.id())).isPresent();
      assertThat(config.get("core.autocrlf")).contains("false");
    }
  }

  @Test
  void initWithGit() throws IOException {
    GitBuilder jane = Git.builder().withIdentity(Signature.now("Jane Doe", "jane@example.com"));

    try (Git git = jane.init(directory, new InitOptions().objectFormat(format).initialBranch("main"))) {
      Files.writeString(directory.resolve("README.md"), "# Hello\n");
      git.addAll();
      CommitResult first = git.commit("Add README");

      assertThat(first.output()).startsWith("[main (root-commit) ");
    }
  }

  @Test
  void cloneABranchShallowWithGit() {
    try (Git git = Git.local().clone(url, directory, new CloneOptions().branch("feature").depth(1))) {
      assertThat(git.currentBranch()).contains("refs/heads/feature");
      assertThat(git.isShallow()).isTrue();
    }
  }

  @Test
  void addAndRemoveFilesWithGit() throws IOException {
    try (Git git = Git.local().clone(url, directory)) {
      Files.writeString(directory.resolve("four"), "four\n");

      git.add("four");
      RmResult removed = git.rm("one");
      git.rm().cached().paths("two").call();

      assertThat(removed.removed()).containsExactly("one");
      assertThat(git.status().call().staged()).containsExactly("four", "one", "two");
      assertThat(directory.resolve("two")).exists();
    }
  }

  @Test
  void commitAllAndAmendWithGit() throws IOException {
    GitBuilder jane = Git.local().withIdentity(Signature.now("Jane Doe", "jane@example.com"));

    try (Git git = jane.clone(url, directory)) {
      Oid parent = git.head();
      Files.writeString(directory.resolve("three"), "three, changed\n");
      git.commit().all().signOff().message("Change three").call();

      CommitResult amended = git.commit().amend().message("Change three, reworded").call();

      assertThat(amended.command()).isEqualTo("git commit --amend -m 'Change three, reworded'");
      try (Commit commit = git.repo().findCommit(amended.id())) {
        assertThat(commit.parentIds()).containsExactly(parent);
      }
    }
  }

  @Test
  void readTheStatusWithGit() throws IOException {
    try (Git git = Git.local().clone(url, directory)) {
      Files.writeString(directory.resolve("one"), "one, changed\n");
      Files.writeString(directory.resolve("new"), "new\n");

      StatusResult status = git.status().call();

      assertThat(status.unstaged()).containsExactly("one");
      assertThat(status.untracked()).containsExactly("new");
      assertThat(status.output()).isEqualTo("## main\n M one\n?? new");
    }
  }

  @Test
  void readTheHistoryAndChangesWithGit() throws IOException {
    try (Git git = Git.local().clone(url, directory)) {
      Files.writeString(directory.resolve("one"), "one, changed\n");

      LogResult log = git.log().maxCount(2).call();
      ShowResult head = git.show("HEAD");
      DiffResult diff = git.diff().call();

      assertThat(log.entries()).hasSize(2);
      assertThat(head.id()).isEqualTo(git.head());
      assertThat(diff.deltas()).extracting(delta -> delta.newFile().path()).containsExactly("one");
    }
  }

  @Test
  void branchTagSwitchAndUndoWithGit() throws IOException {
    try (Git git = Git.local().withIdentity(Signature.now("Jane Doe", "jane@example.com")).clone(url, directory)) {
      git.branch().name("topic").startPoint("HEAD~1").call();
      git.tag().name("v1").message("First release").call();
      CheckoutResult switched = git.checkout("topic");
      Files.writeString(directory.resolve("one"), "scratch\n");
      git.restore("one");
      git.reset().hard().target("main").call();

      assertThat(switched.output()).isEqualTo("Switched to branch 'topic'");
      assertThat(git.status().call().unstaged()).isEmpty();
      assertThat(git.currentBranch()).contains("refs/heads/topic");
      assertThat(git.head()).isEqualTo(git.show("v1").id());
    }
  }

  @Test
  void mergeStashAndAddARemoteWithGit() throws IOException {
    try (Git git = Git.local().withIdentity(Signature.now("Jane Doe", "jane@example.com")).clone(url, directory)) {
      git.checkout().create().name("topic").startPoint("HEAD~1").call();
      Files.writeString(directory.resolve("topic.txt"), "topic\n");
      git.add("topic.txt");
      git.commit("Add topic");
      git.checkout("main");
      Files.writeString(directory.resolve("one"), "scratch\n");

      StashResult stashed = git.stash().message("scratch").call();
      MergeResult merged = git.merge("topic");
      git.stash().pop().call();
      git.remote("upstream", "https://example.com/upstream.git");

      assertThat(stashed.output()).isEqualTo("Saved working directory and index state On main: scratch");
      assertThat(merged.outcome()).isEqualTo(MergeResult.Outcome.MERGED);
      assertThat(git.log().maxCount(1).call().entries().getFirst().summary()).isEqualTo("Merge branch 'topic'");
      assertThat(directory.resolve("one")).hasContent("scratch");
      assertThat(git.remote().call().remotes())
          .extracting(RemoteResult.Entry::name)
          .containsExactly("origin", "upstream");
    }
  }

  @Test
  void pushWithOptions() {
    Path origin = directory.resolve("origin.git");
    GitBuilder jane = Git.local().withIdentity(Signature.now("Jane Doe", "jane@example.com"));

    try (Repository bare = new CloneBuilder().bare(true).clone(url, origin);
        Git git = jane.clone(origin.toString(), directory.resolve("work"))) {
      git.commit().allowEmpty().message("Release").call();

      PushResult pushed = git.push(new PushOptions().refspecs("main:release"));

      assertThat(pushed.command()).isEqualTo("git push origin main:release");
      assertThat(bare.referenceNameToId("refs/heads/release")).isEqualTo(git.head());
    }
  }

  @Test
  void fetchAndPullWithGit() {
    Path origin = directory.resolve("origin.git");
    new CloneBuilder().bare(true).clone(url, origin).close();
    GitBuilder jane = Git.local().withIdentity(Signature.now("Jane Doe", "jane@example.com"));

    try (Git mine = jane.clone(origin.toString(), directory.resolve("mine"));
        Git theirs = jane.clone(origin.toString(), directory.resolve("theirs"))) {
      Oid pushed = theirs.commit().allowEmpty().message("From theirs").call().id();
      theirs.push();

      FetchResult fetched = mine.fetch();
      PullResult pulled = mine.pull();

      assertThat(fetched.updates()).extracting(FetchResult.Update::newId).containsExactly(pushed);
      assertThat(pulled.outcome()).isEqualTo(PullResult.Outcome.FAST_FORWARD);
      assertThat(mine.head()).isEqualTo(pushed);
    }
  }

  @Test
  void updateSubmodulesWithGit() {
    try (Git git = Git.local().clone(superprojectUrl, directory)) {
      SubmoduleUpdateResult updated = git.submoduleUpdate();

      assertThat(updated.updates()).extracting(SubmoduleUpdateResult.Update::path).containsExactly("lib");
      for (Submodule submodule : git.submodules()) {
        assertThat(submodule.workTreeId()).isEqualTo(submodule.headId());
      }
    }
  }

  @Test
  void printAResultAndReadItsFields() throws IOException {
    try (Git git = Git.local().withIdentity(Signature.now("Jane Doe", "jane@example.com")).clone(url, directory)) {
      Files.writeString(directory.resolve("README.md"), "# Hello\n");
      git.addAll();
      CommitResult commit = git.commit("Add README");

      System.out.println(commit);
      assertThat(commit).hasToString("$ git commit -m 'Add README'\n[main " + commit.id().toString().substring(0, 7)
          + "] Add README\n 1 file changed, 1 insertion(+)");
      assertThat(commit.branch()).isEqualTo("main");
      assertThat(commit.filesChanged()).isEqualTo(1);
    }
  }

  @Test
  void ownTheRepositoryThroughGit() {
    Repository repository;
    try (Git git = Git.local().clone(url, directory)) {
      repository = git.repo();
      try (Reference head = repository.head();
          Commit tip = head.peelToCommit()) {
        assertThat(tip.id()).isEqualTo(git.head());
      }
    }

    assertThatThrownBy(repository::head).isInstanceOf(IllegalStateException.class);
  }

  @Test
  void closeEveryHandle() {
    Reference leftOpen;
    try (Git git = Git.local().clone(url, directory)) {
      try (Reference head = git.repo().head()) {
        assertThat(head.name()).isEqualTo("refs/heads/main");
      }
      leftOpen = git.repo().head();
    }

    assertThat(leftOpen).hasToString("Reference (closed)");
    assertThatThrownBy(leftOpen::name).isInstanceOf(IllegalStateException.class);
  }

  @Test
  void openOneRepositoryPerThread() throws InterruptedException {
    new CloneBuilder().clone(url, directory).close();
    List<Oid> seen = new ArrayList<>();

    Thread worker = Thread.ofPlatform().start(() -> {
      try (Git git = Git.local().open(directory)) {
        seen.add(git.head());
      }
    });
    worker.join();

    try (Git git = Git.local().open(directory)) {
      assertThat(seen).containsExactly(git.head());
    }
  }

  @Test
  void mergeInMemoryAndFindConflicts() throws IOException {
    Signature jane = Signature.now("Jane Doe", "jane@example.com");

    try (Git git = Git.builder().withIdentity(jane).init(directory, new InitOptions().objectFormat(format))) {
      Files.writeString(directory.resolve("a.txt"), "base\n");
      git.addAll();
      Oid base = git.commit("base").id();
      Files.writeString(directory.resolve("a.txt"), "ours\n");
      Oid ours = git.commit().all().message("ours").call().id();
      Repository repository = git.repo();
      Oid theirs;
      try (TreeBuilder tree = repository.treeBuilder()) {
        tree.insert("a.txt", repository.blob("theirs\n".getBytes(StandardCharsets.UTF_8)), FileMode.BLOB);
        theirs = repository.commit(null, jane, jane, "theirs", tree.write(), List.of(base));
      }

      try (Index merged = repository.mergeCommits(ours, theirs, new MergeOptions());
          Index index = repository.index()) {
        assertThat(merged.hasConflicts()).isTrue();
        assertThat(index.hasConflicts()).isFalse();
      }
    }
  }

  @Test
  void commitDeterministically() {
    Signature author = new Signature("Jane Doe", "jane@example.com", OffsetDateTime.parse("2026-01-02T03:04:05Z"));

    try (Git git = Git.local().clone(url, directory);
        Index index = git.repo().index()) {
      Oid parent = git.head();
      Oid tree = index.writeTree();

      Oid first = git.repo().commit(null, author, author, "Same input\n", tree, List.of(parent));
      Oid second = git.repo().commit(null, author, author, "Same input\n", tree, List.of(parent));

      assertThat(first).isEqualTo(second);
      assertThat(git.head()).isEqualTo(parent);
    }
  }

  @Test
  void signACommitByHand() {
    Signature author = Signature.now("Jane Doe", "jane@example.com");

    try (Git git = Git.local().clone(url, directory);
        Commit tip = git.repo().findCommit(git.head())) {
      String content = git.repo().commitCreateBuffer(author, author, "Signed\n", tip.treeId(), List.of(tip.id()));
      Oid signed = git.repo().commitSigned(content, sshSign(content));

      assertThat(sshVerifies(git.repo().extractSignature(signed).orElseThrow())).isTrue();
    }
  }

  @Test
  void fetchWithCredentialsAndALogger() {
    List<String> lines = new ArrayList<>();
    Logger logger =
        new Logger() {
          @Override
          protected void log(Operation operation, String template, Object... args) {
            lines.add(template.formatted(args));
          }
        };
    FetchOptions options = new FetchOptions().credentials("x-access-token", token).logger(logger);

    try (Git git = Git.builder().withFetchOptions(options).clone(privateUrl, directory);
        Remote origin = git.repo().findRemote("origin")) {
      lines.clear();
      origin.fetch(List.of(), options);

      assertThat(lines).isNotEmpty().noneMatch(line -> line.contains(token));
    }
  }

  @Test
  void pushSha256OnlyToALocalPath() {
    GitBuilder jane = Git.local().withIdentity(Signature.now("Jane Doe", "jane@example.com"));

    Path bare = directory.resolve("local.git");

    try (Git local = jane.clone(url, bare, new CloneOptions().bare());
        Git git = jane.clone(url, directory.resolve("work"))) {
      Oid commit = git.commit().allowEmpty().message("Local only").call().id();
      git.repo().addRemote("local", bare.toString()).close();

      git.push(new PushOptions().remote("local"));
      assertThat(local.head()).isEqualTo(commit);

      if (git.objectFormat() == ObjectFormat.SHA256) {
        assertThatThrownBy(git::push)
            .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.NOT_SUPPORTED));
      }
    }
  }

  @Test
  void readErrorCodesAndClasses() {
    try (Git git = Git.local().clone(url, directory)) {
      assertThatThrownBy(() -> git.repo().revParse("no-such-branch"))
          .isInstanceOfSatisfying(GitException.class, e -> {
            assertThat(e.code()).isEqualTo(ErrorCode.NOT_FOUND);
            assertThat(e.errorClass()).isEqualTo(ErrorClass.REFERENCE);
          });
    }
  }

  @Test
  void cloneARevisionWithGit() {
    try (Git git = Git.local().clone(url, directory, new CloneOptions().revision(commitId).depth(1))) {
      assertThat(git.head().toString()).isEqualTo(commitId);
      assertThat(git.currentBranch()).isEmpty();
      assertThat(git.isShallow()).isTrue();
    }
  }

  @Test
  void signACommit() {
    Signature author = Signature.now("Jane Doe", "jane@example.com");

    try (Repository repository = Repository.clone(url, directory);
        Reference head = repository.head();
        Commit tip = head.peelToCommit()) {
      String content = repository.commitCreateBuffer(author, author, "Signed\n", tip.treeId(), List.of(tip.id()));
      Oid signed = repository.commitSigned(content, sshSign(content));

      CommitSignature signature = repository.extractSignature(signed).orElseThrow();
      assertThat(signature.signedData()).isEqualTo(content.getBytes(StandardCharsets.UTF_8));
      assertThat(sshVerifies(signature)).isTrue();
    }
  }

  @Test
  void readAndChangeIndexEntries() {
    try (Repository repository = Repository.clone(url, directory);
        Index index = repository.index()) {
      assertThat(index.entries()).extracting(IndexEntry::path).containsExactly("one", "three", "two");
      IndexEntry three = index.entry("three").orElseThrow();

      index.add(new IndexEntry("copy-of-three", three.id(), FileMode.BLOB_EXECUTABLE));
      index.remove("one", 0);
      index.write();

      assertThat(index.entry("copy-of-three").map(IndexEntry::id)).contains(three.id());
      assertThat(index.entryCount()).isEqualTo(3);
    }
  }

  @Test
  void createABranchAndTags() {
    Signature tagger = Signature.now("Jane Doe", "jane@example.com");

    try (Repository repository = Repository.clone(url, directory);
        GitObject tip = repository.revParse("HEAD");
        Reference branch = repository.branch("release", tip.id(), false)) {
      repository.tagLightweight("latest", tip.id(), true);
      Oid tag = repository.tag("release-1.0", tip.id(), tagger, "Release 1.0\n", false);

      assertThat(branch.name()).isEqualTo("refs/heads/release");
      try (GitObject annotated = repository.revParse("release-1.0")) {
        assertThat(annotated.id()).isEqualTo(tag);
        assertThat(annotated.type()).isEqualTo(ObjectType.TAG);
      }
    }
  }

  @Test
  void commitATreeWithoutAWorkTree() {
    Signature author = Signature.now("Jane Doe", "jane@example.com");

    try (Repository repository = Repository.init(directory, new InitOptions().bare(true).objectFormat(format));
        TreeBuilder tree = repository.treeBuilder()) {
      Oid readme = repository.blob("# Hello\n".getBytes(StandardCharsets.UTF_8));
      tree.insert("README.md", readme, FileMode.BLOB);

      Oid commit = repository.commit("HEAD", author, author, "Add README", tree.write(), List.of());

      try (Reference head = repository.head()) {
        assertThat(head.target()).contains(commit);
      }
    }
  }

  @Test
  void readTheStatus() throws IOException {
    try (Repository repository = Repository.clone(url, directory)) {
      Files.writeString(directory.resolve("notes.txt"), "draft\n");

      assertThat(repository.statuses()).containsExactly(new StatusEntry("notes.txt", null, Set.of(Status.WORKTREE_NEW)));
      assertThat(repository.statusFile("notes.txt")).containsExactly(Status.WORKTREE_NEW);
    }
  }

  @Test
  void walkTheHistory() {
    List<String> log = new ArrayList<>();

    try (Repository repository = Repository.clone(url, directory);
        Revwalk walk = repository.revwalk().pushHead().sorting(EnumSet.of(Sort.TOPOLOGICAL))) {
      for (Oid id : walk) {
        try (Commit commit = repository.findCommit(id)) {
          log.add(commit.summary() + " by " + commit.author().name() + ", " + commit.parentIds().size() + " parent(s)");
        }
      }
    }

    assertThat(log).containsExactly("three by libgit4j, 1 parent(s)", "two by libgit4j, 1 parent(s)", "one by libgit4j, 0 parent(s)");
  }

  @Test
  void logThePathsACommitChanged() {
    List<String> log = new ArrayList<>();

    try (Repository repository = Repository.clone(url, directory);
        Revwalk walk = repository.revwalk().pushHead().paths(List.of("two"))) {
      for (Oid id : walk) {
        try (Commit commit = repository.findCommit(id)) {
          log.add(commit.summary());
        }
      }
    }

    assertThat(log).containsExactly("two");
  }

  @Test
  void showACommit() {
    try (Repository repository = Repository.clone(url, directory);
        GitObject head = repository.revParse("HEAD");
        Commit commit = head.peelToCommit();
        Commit parent = commit.parent(0);
        Diff diff = repository.diffTreeToTree(parent.treeId(), commit.treeId(), new DiffOptions())) {
      String shown =
          "commit " + head.shortId() + "\nAuthor: " + commit.author().name() + "\n\n    " + commit.summary()
              + "\n\n" + diff.toText(DiffFormat.PATCH);

      assertThat(shown).startsWith("commit " + commit.id().abbrev(7) + "\nAuthor: libgit4j\n\n    three\n");
      assertThat(shown).contains("+three\n");
      assertThat(commit.body()).isEmpty();
      assertThat(commit.rawHeader()).startsWith("tree " + commit.treeId() + "\n");
    }
  }

  @Test
  void findTheChildrenOfACommit() {
    Oid two = Oid.fromString(commitId);
    List<Oid> children = new ArrayList<>();

    try (Repository repository = Repository.clone(url, directory);
        Revwalk everyReference = repository.revwalk().pushGlob("*")) {
      for (Oid id : everyReference) {
        try (Commit commit = repository.findCommit(id)) {
          if (commit.parentIds().contains(two)) {
            children.add(id);
          }
        }
      }
    }

    assertThat(children).hasSize(2);
  }

  @Test
  void writeACommitGraph() {
    try (Repository repository = Repository.clone(url, directory)) {
      if (repository.objectFormat() == ObjectFormat.SHA256) {
        assertThatThrownBy(repository::commitGraphWriter)
            .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.NOT_SUPPORTED));
      } else {
        try (CommitGraphWriter writer = repository.commitGraphWriter();
            Revwalk walk = repository.revwalk().pushGlob("*")) {
          writer.addRevwalk(walk).write();
        }
        assertThat(repository.gitDir().resolve("objects/info/commit-graph")).isRegularFile();
      }
    }
  }

  @Test
  void listTheTagsABranchReaches() {
    List<String> reachable = new ArrayList<>();

    try (Repository repository = Repository.clone(url, directory);
        GitObject main = repository.revParse("refs/remotes/origin/main");
        GitObject feature = repository.revParse("refs/remotes/origin/feature")) {
      repository.tagLightweight("v2", Oid.fromString(commitId), false);
      repository.tagLightweight("feature-1", feature.id(), false);

      for (String tag : repository.tagNames(null)) {
        try (GitObject tagged = repository.revParse("refs/tags/" + tag + "^{commit}")) {
          if (repository.graphReachableFromAny(tagged.id(), List.of(main.id()))) {
            reachable.add(tag);
          }
        }
      }
    }

    assertThat(reachable).containsExactly("v2");
  }

  @Test
  void diffTwoCommits() {
    try (Repository repository = Repository.clone(url, directory);
        GitObject head = repository.revParse("HEAD");
        Commit newer = head.peelToCommit();
        Commit older = repository.findCommit(newer.parentIds().getFirst());
        Diff diff = repository.diffTreeToTree(older.treeId(), newer.treeId(), new DiffOptions()).findSimilar()) {
      assertThat(diff.toText(DiffFormat.NAME_STATUS)).isEqualTo("A\tthree\n");
      assertThat(diff.stats()).isEqualTo(new DiffStats(1, 1, 0));
      assertThat(diff.toText(DiffFormat.PATCH)).contains("+three\n");
    }
  }

  @Test
  void archiveACommit() throws IOException {
    ByteArrayOutputStream zip = new ByteArrayOutputStream();

    try (Repository repository = Repository.clone(url, directory);
        GitObject head = repository.revParse("HEAD")) {
      repository.archive(head, zip, new ArchiveOptions().format(ArchiveFormat.ZIP).prefix("project/"));
    }

    List<String> names = new ArrayList<>();
    try (ZipInputStream entries = new ZipInputStream(new ByteArrayInputStream(zip.toByteArray()))) {
      for (ZipEntry entry = entries.getNextEntry(); entry != null; entry = entries.getNextEntry()) {
        names.add(entry.getName());
      }
    }
    assertThat(names).containsExactly("project/", "project/one", "project/three", "project/two");
  }

  @Test
  void squashTheLastTwoCommits() {
    Signature committer = Signature.now("Jane Doe", "jane@example.com");

    try (Repository repository = Repository.clone(url, directory);
        AnnotatedCommit upstream = repository.annotatedCommitFromRevspec("HEAD~2");
        Rebase rebase = repository.rebase(null, upstream, null)) {
      rebase.next();
      rebase.commit(null, committer, "two, reworded\n");
      rebase.next();
      Oid squashed = rebase.squash(committer, null);
      rebase.finish(null);

      try (Commit commit = repository.findCommit(squashed);
          GitObject head = repository.revParse("HEAD")) {
        assertThat(commit.message()).isEqualTo("two, reworded\n\nthree\n");
        assertThat(head.id()).isEqualTo(squashed);
      }
    }
  }

  @Test
  void readADiffHunkByHunkAndLineByLine() {
    try (Repository repository = Repository.clone(url, directory);
        GitObject head = repository.revParse("HEAD");
        Commit newer = head.peelToCommit();
        Commit older = repository.findCommit(newer.parentIds().getFirst());
        Diff diff = repository.diffTreeToTree(older.treeId(), newer.treeId(), new DiffOptions());
        Patch patch = Patch.fromDiff(diff, 0).orElseThrow()) {
      assertThat(patch.delta().newFile().path()).isEqualTo("three");
      assertThat(patch.hunk(0).header()).isEqualTo("@@ -0,0 +1 @@\n");
      DiffLine line = patch.lineInHunk(0, 0);
      assertThat(line.type()).isEqualTo(DiffLineType.ADDITION);
      assertThat(line.newLineNumber()).isEqualTo(1);
      assertThat(line.content()).isEqualTo("three\n");
    }
  }

  @Test
  void diffTwoBuffers() {
    byte[] before = "one\ntwo\n".getBytes(StandardCharsets.UTF_8);
    byte[] after = "one\n2\n".getBytes(StandardCharsets.UTF_8);

    try (Patch patch = Patch.fromBuffers(before, "file.txt", after, "file.txt", new DiffOptions())) {
      List<String> lines = new ArrayList<>();
      for (int i = 0; i < patch.lineCountInHunk(0); i++) {
        DiffLine line = patch.lineInHunk(0, i);
        lines.add(line.type().origin() + line.content());
      }
      assertThat(lines).containsExactly(" one\n", "-two\n", "+2\n");
      assertThat(patch.lineStats()).isEqualTo(new DiffLineStats(1, 1, 1));
    }
  }

  @Test
  void applyAPatch() throws IOException {
    byte[] patch =
        """
        diff --git a/two b/two
        --- a/two
        +++ b/two
        @@ -1 +1 @@
        -two
        +2
        """
            .getBytes(StandardCharsets.UTF_8);

    try (Repository repository = Repository.clone(url, directory);
        Diff diff = repository.diffFromBuffer(patch)) {
      repository.apply(diff, ApplyLocation.BOTH);

      assertThat(Files.readString(directory.resolve("two"))).isEqualTo("2\n");
      assertThat(repository.statusFile("two")).containsExactly(Status.INDEX_MODIFIED);
    }
  }

  @Test
  void forcePushToALocalBareRepository() {
    Path origin = directory.resolve("origin.git");

    try (Repository bare = Repository.init(origin, new InitOptions().bare(true).objectFormat(format));
        Repository repository = Repository.clone(url, directory.resolve("work"));
        Remote remote = repository.remoteAnonymous(origin.toString())) {
      remote.push(List.of("+refs/heads/main:refs/heads/main"));

      try (GitObject pushed = bare.revParse("main");
          GitObject local = repository.revParse("main")) {
        assertThat(pushed.id()).isEqualTo(local.id());
      }
    }
  }

  @Test
  void runWorkBeforeAPushSendsItsReferences() {
    Path origin = directory.resolve("origin.git");
    List<PushUpdate> updates = new ArrayList<>();

    try (Repository bare = Repository.init(origin, new InitOptions().bare(true).objectFormat(format));
        Repository repository = Repository.clone(url, directory.resolve("work"));
        Remote remote = repository.remoteAnonymous(origin.toString());
        GitObject main = repository.revParse("main")) {
      remote.push(
          List.of("refs/heads/main:refs/heads/main"),
          new FetchOptions().pushNegotiation(updates::addAll));

      assertThat(updates)
          .singleElement()
          .satisfies(
              update -> {
                assertThat(update.destinationRefname()).isEqualTo("refs/heads/main");
                assertThat(update.oldId().isZero()).isTrue();
                assertThat(update.newId()).isEqualTo(main.id());
              });
    }
  }

  @ResourceLock("libgit4j.filter-shout")
  @Test
  void filterFilesOnAddAndCheckout() throws IOException {
    Filter shout =
        new Filter() {
          @Override
          public void clean(FilterSource source, InputStream input, OutputStream output)
              throws IOException {
            output.write(new String(input.readAllBytes(), UTF_8).toLowerCase(ROOT).getBytes(UTF_8));
          }

          @Override
          public void smudge(FilterSource source, InputStream input, OutputStream output)
              throws IOException {
            output.write(new String(input.readAllBytes(), UTF_8).toUpperCase(ROOT).getBytes(UTF_8));
          }
        };
    Files.writeString(directory.resolve(".gitattributes"), "*.txt filter=shout\n");
    Files.writeString(directory.resolve("a.txt"), "Hello\n");

    try (FilterRegistration registration = Libgit4j.registerFilter("shout", shout);
        Repository repository = Repository.init(directory, new InitOptions().objectFormat(format));
        Index index = repository.index()) {
      index.addPath("a.txt");
      index.write();
      Files.delete(directory.resolve("a.txt"));
      repository.checkoutIndex(index, new CheckoutOptions().force(true));

      assertThat(Files.readString(directory.resolve("a.txt"))).isEqualTo("HELLO\n");
    }
  }

  @Test
  void handleErrors() {
    Path missing = directory.resolve("missing");

    assertThatThrownBy(() -> Repository.open(missing))
        .isInstanceOfSatisfying(
            GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.NOT_FOUND));
  }

  @Test
  void readTheLibgit2Version() {
    Libgit4j.Version version = Libgit4j.version();

    assertThat(version.major()).isGreaterThanOrEqualTo(2);
  }

  private static String sshSign(String content) {
    return sshSigner.sign(content);
  }

  private static Path sshKey() {
    return sshSigner.key();
  }

  private static boolean sshVerifies(CommitSignature signature) {
    return sshSigner.verifies(signature.signedData(), signature.signature());
  }
}
