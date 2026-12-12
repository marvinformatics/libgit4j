package com.marvinformatics.libgit4j.it;

import static com.marvinformatics.libgit4j.it.GitCli.git;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.marvinformatics.libgit4j.CheckoutOptions;
import com.marvinformatics.libgit4j.CloneBuilder;
import com.marvinformatics.libgit4j.ErrorCode;
import com.marvinformatics.libgit4j.FetchOptions;
import com.marvinformatics.libgit4j.GitException;
import com.marvinformatics.libgit4j.Index;
import com.marvinformatics.libgit4j.InitOptions;
import com.marvinformatics.libgit4j.ObjectFormat;
import com.marvinformatics.libgit4j.Remote;
import com.marvinformatics.libgit4j.Repository;
import com.marvinformatics.libgit4j.Status;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import java.util.List;
import java.util.Random;
import java.util.function.Function;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.Parameter;

/**
 * Git LFS through libgit4j-lfs, found on the class path with no setup: add stores objects and stages
 * pointers, push uploads the objects before the references go, and clone downloads them, against
 * {@link LfsServer} under the repository's {@code /info/lfs} or at {@code lfs.url}, on SHA-1 and
 * SHA-256.
 */
@BothFormats
class LfsIT {

  private static final String REPOSITORY = "lfs.git";
  private static final String USERNAME = "x-access-token";
  private static final String PASSWORD = "lfs-s3cret";

  @TempDir Path directory;

  @Parameter ObjectFormat format;

  private final LfsServer lfs = new LfsServer();
  private GitHttpBackend gitServer;
  private Path workTree;
  private Path bare;
  private byte[] content;
  private String oid;

  @BeforeEach
  void addAnLfsFileToANewRepository() throws IOException {
    directory = directory.toRealPath();
    Path served = Files.createDirectories(directory.resolve("served"));
    bare = served.resolve(REPOSITORY);
    Repository.init(bare, new InitOptions().objectFormat(format).bare(true).initialBranch("main")).close();
    git(bare, "config", "http.receivepack", "true");
    gitServer = new GitHttpBackend(served, directory.resolve("http-backend.log"));
    gitServer.serveLfs(REPOSITORY, lfs);

    workTree = directory.resolve("work");
    Repository.init(workTree, new InitOptions().objectFormat(format).initialBranch("main")).close();
    content = new byte[300 * 1024];
    new Random(42).nextBytes(content);
    oid = sha256(content);
    Files.writeString(workTree.resolve(".gitattributes"), "*.bin filter=lfs diff=lfs merge=lfs -text\n");
    Files.write(workTree.resolve("data.bin"), content);
    Files.writeString(workTree.resolve("readme.txt"), "not in LFS\n");
    try (Repository repository = Repository.open(workTree);
        Index index = repository.index()) {
      index.addPath(".gitattributes");
      index.addPath("data.bin");
      index.addPath("readme.txt");
      index.write();
    }
    git(workTree, "commit", "-q", "-m", "add data");
  }

  @AfterEach
  void stopServers() {
    gitServer.close();
    lfs.close();
  }

  @Test
  void addStoresTheContentAndStagesItsPointer() throws IOException {
    assertThat(git(workTree, "cat-file", "-p", "HEAD:data.bin") + "\n").isEqualTo(pointer());
    assertThat(git(workTree, "cat-file", "-p", "HEAD:readme.txt")).isEqualTo("not in LFS");
    assertThat(workTree.resolve(".git/lfs/objects/" + oid.substring(0, 2) + "/" + oid.substring(2, 4) + "/" + oid))
        .hasBinaryContent(content);
  }

  @Test
  void addingAPointerStagesItUnchanged() throws IOException {
    Files.writeString(workTree.resolve("copy.bin"), pointer());
    try (Repository repository = Repository.open(workTree);
        Index index = repository.index()) {
      index.addPath("copy.bin");
      index.write();
    }

    assertThat(git(workTree, "cat-file", "-p", ":copy.bin") + "\n").isEqualTo(pointer());
  }

  @Test
  void pushUploadsTheObjectsToLfsUrlAndCloneDownloadsThemFromTheRemotesInfoLfs() {
    git(workTree, "config", "lfs.url", lfsEndpoint());

    push(bare.toString(), new FetchOptions());

    assertThat(lfs.objects()).containsOnlyKeys(oid);
    assertThat(lfs.objects().get(oid)).isEqualTo(content);
    assertThat(lfs.requests())
        .containsExactly(
            "POST /" + REPOSITORY + "/info/lfs/objects/batch upload",
            "PUT /" + REPOSITORY + "/info/lfs/objects/" + oid,
            "POST /" + REPOSITORY + "/info/lfs/objects/" + oid + "/verify");

    Path clone = directory.resolve("clone");
    try (Repository cloned = new CloneBuilder().clone(gitServer.url(REPOSITORY), clone)) {
      assertThat(clone.resolve("data.bin")).hasBinaryContent(content);
      assertThat(clone.resolve("readme.txt")).hasContent("not in LFS");
      assertThat(cloned.statuses()).isEmpty();
    }
  }

  @Test
  void statusSeesAnEditedLfsFileAsModifiedAndAnUntouchedOneAsClean() throws IOException {
    try (Repository repository = Repository.open(workTree)) {
      Files.write(workTree.resolve("data.bin"), content);
      assertThat(repository.statuses()).isEmpty();

      Files.writeString(workTree.resolve("data.bin"), "edited\n");
      assertThat(repository.statusFile("data.bin")).containsExactly(Status.WORKTREE_MODIFIED);
    }
  }

  @Test
  void aSecondPushUploadsNothingTheRemoteHas() throws IOException {
    git(workTree, "config", "lfs.url", lfsEndpoint());
    push(bare.toString(), new FetchOptions());
    Files.writeString(workTree.resolve("readme.txt"), "changed\n");
    git(workTree, "add", "readme.txt");
    git(workTree, "commit", "-q", "-m", "change readme");

    push(bare.toString(), new FetchOptions());

    assertThat(git(workTree, "cat-file", "-p", "HEAD:data.bin")).isEqualTo(pointer().strip());
    assertThat(lfs.requests()).hasSize(3);
  }

  @Test
  void forcePushingAnUnrelatedHistoryUploadsItsObjects() throws IOException {
    git(workTree, "config", "lfs.url", lfsEndpoint());
    Path other = directory.resolve("other");
    Repository.init(other, new InitOptions().objectFormat(format).initialBranch("main")).close();
    Files.writeString(other.resolve("other.txt"), "other\n");
    git(other, "add", "other.txt");
    git(other, "commit", "-q", "-m", "unrelated");
    git(other, "push", "-q", bare.toString(), "main:main");

    try (Repository repository = Repository.open(workTree);
        Remote remote = repository.remoteAnonymous(bare.toString())) {
      assertThatThrownBy(() -> remote.push(List.of("refs/heads/main:refs/heads/main"), new FetchOptions()))
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.NOT_FAST_FORWARD));
      remote.push(List.of("+refs/heads/main:refs/heads/main"), new FetchOptions());
    }

    assertThat(lfs.objects()).containsOnlyKeys(oid);
  }

  @Test
  void cloneSendsItsCredentialsToTheLfsServerOfTheSameOrigin() {
    git(workTree, "push", "-q", bare.toString(), "main:main");
    lfs.objects().put(oid, content);
    gitServer.requireBasicAuth(REPOSITORY, USERNAME, PASSWORD);
    lfs.requireBasicAuth(USERNAME, PASSWORD);

    Path clone = directory.resolve("clone");
    new CloneBuilder()
        .fetchOptions(new FetchOptions().credentials(USERNAME, PASSWORD))
        .clone(gitServer.url(REPOSITORY), clone)
        .close();

    assertThat(clone.resolve("data.bin")).hasBinaryContent(content);
    assertThat(lfs.authorizedRequests())
        .containsExactly(
            "POST /" + REPOSITORY + "/info/lfs/objects/batch", "GET /" + REPOSITORY + "/info/lfs/objects/" + oid);
  }

  @Test
  void pushSendsItsCredentialsToTheLfsServerOfTheSameOrigin() {
    gitServer.requireBasicAuth(REPOSITORY, USERNAME, PASSWORD);
    lfs.requireBasicAuth(USERNAME, PASSWORD);
    FetchOptions options = new FetchOptions().credentials(USERNAME, PASSWORD);

    if (format == ObjectFormat.SHA256) {
      assertThatThrownBy(() -> push(gitServer.url(REPOSITORY), options))
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.NOT_SUPPORTED));
      assertThat(lfs.requests()).isEmpty();
      return;
    }
    push(gitServer.url(REPOSITORY), options);

    assertThat(lfs.objects()).containsOnlyKeys(oid);
    assertThat(lfs.authorizedRequests())
        .containsExactly(
            "POST /" + REPOSITORY + "/info/lfs/objects/batch",
            "PUT /" + REPOSITORY + "/info/lfs/objects/" + oid,
            "POST /" + REPOSITORY + "/info/lfs/objects/" + oid + "/verify");
  }

  @Test
  void credentialsStayAwayFromAnLfsServerOfAnotherOrigin() throws IOException {
    Files.writeString(workTree.resolve(".lfsconfig"), "[lfs]\n\turl = " + lfs.start() + "\n");
    git(workTree, "add", ".lfsconfig");
    git(workTree, "commit", "-q", "-m", "use another LFS server");
    git(workTree, "push", "-q", bare.toString(), "main:main");
    lfs.objects().put(oid, content);
    gitServer.requireBasicAuth(REPOSITORY, USERNAME, PASSWORD);

    Path clone = directory.resolve("clone");
    new CloneBuilder()
        .fetchOptions(new FetchOptions().credentials(USERNAME, PASSWORD))
        .clone(gitServer.url(REPOSITORY), clone)
        .close();

    assertThat(clone.resolve("data.bin")).hasBinaryContent(content);
    assertThat(lfs.requests()).containsExactly("POST /lfs/objects/batch download", "GET /lfs/objects/" + oid);
    assertThat(lfs.authorizedRequests()).isEmpty();
  }

  @Test
  void anLfsconfigMissingFromTheWorkTreeIsReadFromHead() throws IOException {
    Files.writeString(workTree.resolve(".lfsconfig"), "[lfs]\n\turl = " + lfs.start() + "\n");
    git(workTree, "add", ".lfsconfig");
    git(workTree, "commit", "-q", "-m", "use another LFS server");
    Files.delete(workTree.resolve(".lfsconfig"));

    push(bare.toString(), new FetchOptions());

    assertThat(lfs.objects()).containsOnlyKeys(oid);
    assertThat(lfs.requests())
        .containsExactly(
            "POST /lfs/objects/batch upload", "PUT /lfs/objects/" + oid, "POST /lfs/objects/" + oid + "/verify");
  }

  @Test
  void anLfsconfigStagedInTheIndexWinsOverHeads() throws IOException {
    Files.writeString(workTree.resolve(".lfsconfig"), "[lfs]\n\turl = http://127.0.0.1:1/nothing-listens-here\n");
    git(workTree, "add", ".lfsconfig");
    git(workTree, "commit", "-q", "-m", "use an LFS server that is gone");
    Files.writeString(workTree.resolve(".lfsconfig"), "[lfs]\n\turl = " + lfs.start() + "\n");
    git(workTree, "add", ".lfsconfig");
    Files.delete(workTree.resolve(".lfsconfig"));

    push(bare.toString(), new FetchOptions());

    assertThat(lfs.objects()).containsOnlyKeys(oid);
  }

  @Test
  void pushingTagsOfATreeAndABlobUploadsNothing() {
    git(workTree, "config", "lfs.url", lfsEndpoint());
    git(workTree, "tag", "-a", "tree-tag", "-m", "a tree", "HEAD^{tree}");
    git(workTree, "tag", "blob-tag", "HEAD:readme.txt");

    try (Repository repository = Repository.open(workTree);
        Remote remote = repository.remoteAnonymous(bare.toString())) {
      remote.push(List.of("refs/tags/tree-tag:refs/tags/tree-tag", "refs/tags/blob-tag:refs/tags/blob-tag"), new FetchOptions());
    }

    assertThat(git(bare, "for-each-ref", "--format=%(refname)")).isEqualTo("refs/tags/blob-tag\nrefs/tags/tree-tag");
    assertThat(lfs.requests()).isEmpty();
  }

  @Test
  void aFailedUploadStopsThePushBeforeItsReferencesMove() {
    git(workTree, "config", "lfs.url", lfsEndpoint());
    lfs.answerBatchRequestsWith(403);

    assertThatThrownBy(() -> push(bare.toString(), new FetchOptions()))
        .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.USER))
        .cause()
        .isInstanceOf(IOException.class)
        .hasMessage("Git LFS server answered 403 to POST: batch refused by the test server");
    assertThat(git(bare, "for-each-ref")).isEmpty();
  }

  @Test
  void anObjectOverTheUploadLimitFailsThePushWithAClearError() throws IOException {
    String bigOid = "b".repeat(64);
    long size = Integer.MAX_VALUE - 7L;
    Path object = workTree.resolve(".git/lfs/objects/bb/bb/" + bigOid);
    Files.createDirectories(object.getParent());
    try (FileChannel sparse = FileChannel.open(object, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE, StandardOpenOption.SPARSE)) {
      sparse.write(ByteBuffer.wrap(new byte[] {0}), size - 1);
    }
    Files.writeString(
        workTree.resolve("huge.bin"),
        "version https://git-lfs.github.com/spec/v1\noid sha256:" + bigOid + "\nsize " + size + "\n");
    git(workTree, "add", "huge.bin");
    git(workTree, "commit", "-q", "-m", "add a huge file");
    git(workTree, "config", "lfs.url", lfsEndpoint());

    assertThatThrownBy(() -> push(bare.toString(), new FetchOptions()))
        .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.USER))
        .cause()
        .hasMessage(
            "Git LFS object " + bigOid + " is 2147483640 bytes; libgit4j-lfs uploads at most 2147483639 bytes, as"
                + " Feign sends a request body from one byte array (https://github.com/OpenFeign/feign/issues/2734)");
    assertThat(lfs.requests()).doesNotContain("PUT /" + REPOSITORY + "/info/lfs/objects/" + bigOid);
    assertThat(git(bare, "for-each-ref")).isEmpty();
  }

  @Test
  void aServerAnsweringForAnObjectItWasNotAskedForGetsNoFile() throws IOException {
    Path secret = Files.writeString(directory.resolve("secret.txt"), "not for the server\n");
    git(workTree, "config", "lfs.url", lfsEndpoint());
    lfs.answerUploadsAlsoFor(secret.toString(), Files.size(secret));

    assertThatThrownBy(() -> push(bare.toString(), new FetchOptions()))
        .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.USER))
        .cause()
        .hasMessage("Git LFS server answered the upload batch request for an object it was not asked for");
    assertThat(lfs.requests()).containsExactly("POST /" + REPOSITORY + "/info/lfs/objects/batch upload");
    assertThat(lfs.objects()).isEmpty();
    assertThat(git(bare, "for-each-ref")).isEmpty();
  }

  @Test
  void aDownloadWhoseContentDoesNotMatchItsPointerIsRejected() {
    git(workTree, "push", "-q", bare.toString(), "main:main");
    lfs.objects().put(oid, content);
    lfs.corruptDownloads();
    Path clone = directory.resolve("clone");

    assertThatThrownBy(() -> new CloneBuilder().clone(gitServer.url(REPOSITORY), clone))
        .isInstanceOf(GitException.class)
        .rootCause()
        .hasMessageStartingWith("Git LFS object " + oid + " of " + content.length + " bytes arrived as ")
        .hasMessageEndingWith(" of " + content.length + " bytes");
    assertThat(clone).doesNotExist();
  }

  @Test
  void aDownloadLongerThanItsPointerStopsOneBytePastTheObjectsSize() throws IOException {
    git(workTree, "config", "lfs.url", lfsEndpoint());
    lfs.objects().put(oid, content);
    lfs.padDownloadsEndlessly();
    Files.delete(workTree.resolve(".git/lfs/objects/" + oid.substring(0, 2) + "/" + oid.substring(2, 4) + "/" + oid));
    Files.delete(workTree.resolve("data.bin"));

    try (Repository repository = Repository.open(workTree)) {
      assertThatThrownBy(() -> repository.checkoutHead(new CheckoutOptions().force(true)))
          .isInstanceOf(GitException.class)
          .rootCause()
          .hasMessage("Git LFS server sent more than the " + content.length + " bytes of object " + oid);
    }
    assertThat(workTree.resolve(".git/lfs/tmp")).isEmptyDirectory();
  }

  @Test
  void aPushWhoseAttributesNeverMentionLfsLooksForNoObjects() throws IOException {
    Path plain = directory.resolve("plain");
    Repository.init(plain, new InitOptions().objectFormat(format).initialBranch("main")).close();
    Files.writeString(plain.resolve("looks-like-a-pointer.txt"), pointer());
    git(plain, "add", "looks-like-a-pointer.txt");
    git(plain, "commit", "-q", "-m", "a pointer nobody filters");
    git(plain, "config", "lfs.url", lfsEndpoint());

    try (Repository repository = Repository.open(plain);
        Remote remote = repository.remoteAnonymous(bare.toString())) {
      remote.push(List.of("refs/heads/main:refs/heads/main"), new FetchOptions());
    }

    assertThat(lfs.requests()).isEmpty();
    assertThat(git(bare, "rev-parse", "main")).isEqualTo(git(plain, "rev-parse", "main"));
  }

  @Test
  void aPushUploadsTheObjectsOfACommitWhoseAttributesALaterPushedCommitRemoved() {
    git(workTree, "config", "lfs.url", lfsEndpoint());
    git(workTree, "rm", "-q", "--cached", ".gitattributes");
    git(workTree, "commit", "-q", "-m", "drop the attributes, keep the pointer");

    push(bare.toString(), new FetchOptions());

    assertThat(lfs.objects()).containsOnlyKeys(oid);
  }

  @Test
  void aPushUploadsWhenOnlyInfoAttributesMentionsLfs() throws IOException {
    assertAPushUploadsWhenOnlyThisFileMentionsLfs(plain -> plain.resolve(".git/info/attributes"));
  }

  @Test
  void aPushUploadsWhenOnlyTheUsersXdgAttributesFileMentionsLfs() throws IOException {
    assertAPushUploadsWhenOnlyThisFileMentionsLfs(
        plain -> IsolatedGitConfig.HOME.resolve(".config").resolve("git").resolve("attributes"));
  }

  @Test
  void aPushUploadsWhenOnlyTheCoreAttributesFileMentionsLfs() throws IOException {
    assertAPushUploadsWhenOnlyThisFileMentionsLfs(
        plain -> {
          Path file = directory.resolve("lfs-attributes");
          git(plain, "config", "core.attributesFile", file.toString());
          return file;
        });
  }

  @Test
  void aCoreAttributesFileUnderHomeIsNeverSkippedAsLibgit4jCannotSeeLibgit2sHomeDirectory() throws IOException {
    git(workTree, "config", "lfs.url", lfsEndpoint());
    git(workTree, "config", "core.attributesFile", "~/libgit4j-no-such-attributes");
    git(workTree, "rm", "-q", "--cached", ".gitattributes");
    git(workTree, "commit", "-q", "--amend", "-m", "a pointer with no attributes in the tree");

    push(bare.toString(), new FetchOptions());

    assertThat(lfs.requests()).first().isEqualTo("POST /" + REPOSITORY + "/info/lfs/objects/batch upload");
  }

  private void assertAPushUploadsWhenOnlyThisFileMentionsLfs(Function<Path, Path> attributesFile) throws IOException {
    Path plain = directory.resolve("plain");
    Repository.init(plain, new InitOptions().objectFormat(format).initialBranch("main")).close();
    Path file = attributesFile.apply(plain);
    Files.createDirectories(file.getParent());
    Files.writeString(file, "*.bin filter=lfs diff=lfs merge=lfs -text\n");
    try {
      Files.write(plain.resolve("data.bin"), content);
      try (Repository repository = Repository.open(plain);
          Index index = repository.index()) {
        index.addPath("data.bin");
        index.write();
      }
      git(plain, "commit", "-q", "-m", "data under attributes outside the tree");
      git(plain, "config", "lfs.url", lfsEndpoint());

      try (Repository repository = Repository.open(plain);
          Remote remote = repository.remoteAnonymous(bare.toString())) {
        remote.push(List.of("refs/heads/main:refs/heads/main"), new FetchOptions());
      }

      assertThat(git(plain, "cat-file", "-p", "HEAD:data.bin") + "\n").isEqualTo(pointer());
      assertThat(lfs.objects()).containsOnlyKeys(oid);
    } finally {
      Files.delete(file);
    }
  }

  @Test
  void anUploadOrVerifyHrefThatIsNotAnHttpUrlFailsThePushWithoutNamingIt() {
    git(workTree, "config", "lfs.url", lfsEndpoint());

    for (String operation : List.of("upload", "verify")) {
      lfs.giveHref(operation, "file:///etc/passwd?token=s3cret");

      assertThatThrownBy(() -> push(bare.toString(), new FetchOptions()))
          .isInstanceOf(GitException.class)
          .satisfies(e -> assertThat(messagesOf(e)).doesNotContain("passwd", "s3cret"))
          .rootCause()
          .hasMessage("Git LFS server gave an invalid href for object " + oid);
      lfs.giveRealHref(operation);
    }
    assertThat(lfs.requests()).allMatch(request -> request.startsWith("POST ") && request.endsWith(" upload"));
    assertThat(lfs.objects()).isEmpty();
    assertThat(git(bare, "for-each-ref")).isEmpty();
  }

  @Test
  void aDownloadHrefThatIsNotAnHttpUrlFailsWithoutNamingIt() throws IOException {
    git(workTree, "config", "lfs.url", lfsEndpoint());
    lfs.objects().put(oid, content);
    Files.delete(workTree.resolve(".git/lfs/objects/" + oid.substring(0, 2) + "/" + oid.substring(2, 4) + "/" + oid));

    for (String href : List.of("file:///etc/passwd", "http://[not-a-host/secret?token=s3cret", "/objects/relative", "")) {
      lfs.giveHref("download", href);
      Files.deleteIfExists(workTree.resolve("data.bin"));

      try (Repository repository = Repository.open(workTree)) {
        assertThatThrownBy(() -> repository.checkoutHead(new CheckoutOptions().force(true)))
            .isInstanceOf(GitException.class)
            .satisfies(e -> assertThat(messagesOf(e)).doesNotContain("passwd", "not-a-host", "s3cret", "relative"))
            .rootCause()
            .hasMessage("Git LFS server gave an invalid href for object " + oid);
      }
    }
    assertThat(lfs.requests()).allMatch(request -> request.startsWith("POST "));
  }

  @Test
  void aRequestCarryingCredentialsFollowsNoRedirect() {
    git(workTree, "push", "-q", bare.toString(), "main:main");
    lfs.objects().put(oid, content);
    lfs.redirectDownloads();
    gitServer.requireBasicAuth(REPOSITORY, USERNAME, PASSWORD);
    lfs.requireBasicAuth(USERNAME, PASSWORD);
    FetchOptions options = new FetchOptions().credentials(USERNAME, PASSWORD);

    assertThatThrownBy(
            () -> new CloneBuilder().fetchOptions(options).clone(gitServer.url(REPOSITORY), directory.resolve("clone")))
        .isInstanceOf(GitException.class)
        .rootCause()
        .hasMessage("Git LFS server answered 302 to GET");
    assertThat(lfs.requests())
        .containsExactly(
            "POST /" + REPOSITORY + "/info/lfs/objects/batch download",
            "GET /" + REPOSITORY + "/info/lfs/objects/redirect/" + oid);
  }

  @Test
  void pushUploadsToTheRemotesLfsurl() throws IOException {
    String endpoint = lfs.start();
    try (Repository repository = Repository.open(workTree);
        Remote origin = repository.addRemote("origin", bare.toString())) {
      git(workTree, "config", "remote.origin.lfsurl", endpoint);

      origin.push(List.of("refs/heads/main:refs/heads/main"), new FetchOptions());
    }

    assertThat(lfs.objects()).containsOnlyKeys(oid);
    assertThat(lfs.requests()).first().isEqualTo("POST /lfs/objects/batch upload");
  }

  @Test
  void anUploadMayTakeLongerThanTheActivityTimeout() {
    git(workTree, "config", "lfs.url", lfsEndpoint());
    git(workTree, "config", "lfs.activitytimeout", "1");
    lfs.delayUploads(Duration.ofSeconds(2));

    push(bare.toString(), new FetchOptions());

    assertThat(lfs.objects()).containsOnlyKeys(oid);
  }

  @Test
  void aBatchRequestSlowerThanTheActivityTimeoutFailsThePush() {
    git(workTree, "config", "lfs.url", lfsEndpoint());
    git(workTree, "config", "lfs.activitytimeout", "1");
    lfs.delayBatches(Duration.ofSeconds(2));

    assertThatThrownBy(() -> push(bare.toString(), new FetchOptions()))
        .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.USER))
        .cause()
        .hasMessage(
            "cannot reach the Git LFS server at " + gitServer.url("").replaceAll("/$", "")
                + ": java.net.http.HttpTimeoutException: request timed out");
    assertThat(git(bare, "for-each-ref")).isEmpty();
  }

  @Test
  void pushSendsBatchesOfAHundredObjects() throws IOException {
    git(workTree, "config", "lfs.url", lfsEndpoint());
    try (Repository repository = Repository.open(workTree);
        Index index = repository.index()) {
      for (int i = 0; i < 150; i++) {
        Files.writeString(workTree.resolve("small-" + i + ".bin"), "object " + i + "\n");
        index.addPath("small-" + i + ".bin");
      }
      index.write();
    }
    git(workTree, "commit", "-q", "-m", "add small files");

    push(bare.toString(), new FetchOptions());

    assertThat(lfs.batchSizes()).containsExactly(100, 51);
    assertThat(lfs.objects()).hasSize(151);
  }

  @Test
  void aLinkedWorktreeSharesTheMainWorktreesObjects() throws IOException {
    Path linked = directory.resolve("linked");
    git(workTree, "worktree", "add", "-q", linked.toString(), "-b", "side");
    Files.writeString(linked.resolve("side.bin"), "made in the linked worktree\n");

    try (Repository repository = Repository.open(linked);
        Index index = repository.index()) {
      assertThat(repository.commonDir()).isEqualTo(workTree.resolve(".git"));
      index.addPath("side.bin");
      index.write();
      Files.delete(linked.resolve("data.bin"));
      repository.checkoutHead(new CheckoutOptions().force(true));
    }

    String sideOid = sha256("made in the linked worktree\n".getBytes(StandardCharsets.UTF_8));
    assertThat(workTree.resolve(".git/lfs/objects/" + sideOid.substring(0, 2) + "/" + sideOid.substring(2, 4) + "/" + sideOid))
        .hasContent("made in the linked worktree");
    assertThat(linked.resolve("data.bin")).hasBinaryContent(content);
    assertThat(linked.resolve(".git")).isRegularFile();
    assertThat(lfs.requests()).isEmpty();
  }

  @Test
  void checkoutFailsWhenTheServerLacksTheObject() {
    git(workTree, "push", "-q", bare.toString(), "main:main");

    assertThatThrownBy(() -> new CloneBuilder().clone(gitServer.url(REPOSITORY), directory.resolve("clone")))
        .isInstanceOf(GitException.class)
        .hasMessageContaining("filter lfs failed to smudge data.bin")
        .rootCause()
        .hasMessage("Git LFS server cannot download object " + oid + ": 404 Object does not exist");
  }

  private static String messagesOf(Throwable failure) {
    StringBuilder messages = new StringBuilder();
    for (Throwable t = failure; t != null; t = t.getCause()) {
      messages.append(t.getMessage()).append('\n');
    }
    return messages.toString();
  }

  private String lfsEndpoint() {
    return gitServer.url(REPOSITORY) + "/info/lfs";
  }

  private void push(String url, FetchOptions options) {
    try (Repository repository = Repository.open(workTree);
        Remote remote = repository.remoteAnonymous(url)) {
      remote.push(List.of("refs/heads/main:refs/heads/main"), options);
    }
  }

  private String pointer() {
    return "version https://git-lfs.github.com/spec/v1\noid sha256:" + oid + "\nsize " + content.length + "\n";
  }

  private static String sha256(byte[] bytes) {
    try {
      return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }
}
