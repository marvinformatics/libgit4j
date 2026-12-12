package com.marvinformatics.libgit4j.it;

import static com.marvinformatics.libgit4j.it.GitCli.git;
import static com.marvinformatics.libgit4j.it.GitCli.gitWithInput;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.marvinformatics.libgit4j.ArchiveFormat;
import com.marvinformatics.libgit4j.ArchiveOptions;
import com.marvinformatics.libgit4j.ErrorCode;
import com.marvinformatics.libgit4j.GitException;
import com.marvinformatics.libgit4j.GitObject;
import com.marvinformatics.libgit4j.ObjectFormat;
import com.marvinformatics.libgit4j.Repository;
import com.marvinformatics.libgit4j.it.FastImport.Entry;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.zip.GZIPInputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.Parameter;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Archives SHA-1 and SHA-256 commits and trees with {@link Repository#archive} and compares each
 * archive with what {@code git archive} writes for the same tree-ish: tars byte for byte, zips entry
 * by entry, since two zlib builds may deflate differently.
 */
@BothFormats
class ArchiveIT {

  private static final String LONG_DIRECTORY = "d".repeat(60) + "/" + "e".repeat(70);
  private static final String LONG_NAME = "dir/" + "f".repeat(120);

  @TempDir Path scratch;

  @Parameter ObjectFormat format;

  private Path workTree;

  @BeforeEach
  void commitEveryKindOfEntry() throws IOException {
    workTree = scratch.resolve("work");
    String objectFormat = "--object-format=" + format.name().toLowerCase(Locale.ROOT);
    git(scratch, "init", "-q", objectFormat, "-b", "main", workTree.toString());
    FastImport everything = new FastImport();
    List<Entry> entries =
        List.of(
            file(
                everything,
                "100644",
                ".gitattributes",
                "*.txt text eol=crlf\nsecret export-ignore\nprivate export-ignore\n"),
            file(everything, "100644", "a.txt", "one\ntwo\n"),
            file(everything, "100755", "run.sh", "#!/bin/sh\necho run\n"),
            file(everything, "120000", "link", "a.txt"),
            file(everything, "120000", "far", "../".repeat(40) + "target"),
            file(everything, "100644", "dir/sub/n", "n\n"),
            file(everything, "100644", LONG_DIRECTORY + "/long", "long\n"),
            file(everything, "100644", LONG_NAME, "very long\n"),
            file(everything, "100644", "café/menu", "crème brûlée\n"),
            file(everything, "100644", "big.log", "line\n".repeat(2000)),
            file(everything, "100644", "bin.dat", "\0binary\0".repeat(100)),
            file(everything, "100644", "secret", "hidden\n"),
            file(everything, "100644", "private/key", "hidden\n"),
            Entry.gitlink("module", "1".repeat(format == ObjectFormat.SHA1 ? 40 : 64)));
    everything.commit("refs/heads/main", List.of(), entries, 1_700_000_000L, "everything\n");
    everything.run(workTree);
    git(workTree, "read-tree", "main");
  }

  private static Entry file(FastImport history, String mode, String path, String content) {
    return Entry.file(mode, path, history.blob(content));
  }

  @ParameterizedTest
  @ValueSource(strings = {"", "project/", "release-"})
  void writesTheTarGitArchiveWrites(String prefix) throws IOException {
    byte[] ours = archive("HEAD", new ArchiveOptions().prefix(prefix));
    byte[] theirs = gitArchive("--format=tar", "--prefix=" + prefix, "HEAD");

    assertThat(tarEntries(ours)).isEqualTo(tarEntries(theirs));
    assertThat(ours).isEqualTo(theirs);
  }

  @Test
  void leavesOutADirectoryAnExportIgnorePatternWithASlashMatchesLikeGit() throws IOException {
    stage("100644", ".gitattributes", "build/ export-ignore\n");
    stage("100644", "build/output", "built\n");
    git(workTree, "commit", "-q", "-m", "build output");

    assertThat(archive("HEAD", new ArchiveOptions())).isEqualTo(gitArchive("--format=tar", "HEAD"));
    assertThat(tarEntries(archive("HEAD", new ArchiveOptions()))).noneMatch(entry -> entry.contains(" build/"));
  }

  @Test
  void readsAttributesFromTheArchivedCommitAloneLikeGit() throws IOException {
    String archived = git(workTree, "rev-parse", "HEAD");
    stage("100644", ".gitattributes", "");
    git(workTree, "commit", "-q", "-m", "no attributes");
    stage("100644", ".gitattributes", "*.txt -text\nrun.sh export-ignore\n");
    Files.writeString(workTree.resolve(".gitattributes"), "*.txt -text\na.txt export-ignore\n");

    byte[] ours = archive(archived, new ArchiveOptions());

    assertThat(ours).isEqualTo(gitArchive("--format=tar", archived));
    assertThat(tarEntries(ours))
        .anyMatch(entry -> entry.startsWith("0 run.sh "))
        .anyMatch(entry -> entry.startsWith("0 a.txt "))
        .noneMatch(entry -> entry.startsWith("0 secret "));
  }

  @Test
  void archivesATagOfATreeAsATree() throws IOException {
    git(workTree, "tag", "-a", "-m", "a tree", "tree-tag", "HEAD^{tree}");

    long before = Instant.now().getEpochSecond();
    byte[] ours = archive("tree-tag", new ArchiveOptions());
    long after = Instant.now().getEpochSecond();

    assertThat(tarEntries(withoutTimes(ours)))
        .isEqualTo(tarEntries(withoutTimes(gitArchive("--format=tar", "tree-tag"))))
        .noneMatch(entry -> entry.startsWith("g pax_global_header "));
    assertThat(Long.parseLong(new String(ours, 136, 11, StandardCharsets.US_ASCII), 8)).isBetween(before, after);
  }

  @Test
  void refusesAPathThatMatchesNothingLikeGit() {
    assertThatThrownBy(() -> gitArchive("--format=tar", "HEAD", "missing")).hasMessageContaining("did not match");
    assertThatThrownBy(() -> archive("HEAD", new ArchiveOptions().paths(List.of("a.txt", "missing"))))
        .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.NOT_FOUND))
        .hasMessageContaining("pathspec 'missing' did not match any files");
  }

  @Test
  void refusesATreeWithADotDotEntryBeforeCreatingAnything() {
    String escaped = "libgit4j-escaped-" + System.nanoTime();
    String inner = mktree("040000 tree " + mktree("100644 blob " + blob("x\n") + "\tf") + "\t" + escaped);
    String tree = mktree("040000 tree " + inner + "\t..");

    assertThatThrownBy(() -> archive(tree, new ArchiveOptions()))
        .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.INVALID))
        .hasMessageContaining("'..'");
    assertThat(Path.of(System.getProperty("java.io.tmpdir")).resolve(escaped)).doesNotExist();
  }

  @Test
  void archivesADirectoryNamedWithAColonOnEveryPlatform() {
    String file = "100644 blob " + blob("kept\n");
    String colon = mktree(file + "\tkept\n" + file + "\tdrop.log");
    String tree =
        mktree(
            "100644 blob " + blob("*.log export-ignore\n") + "\t.gitattributes\n040000 tree " + colon + "\ta:b");

    byte[] ours = archive(tree, new ArchiveOptions());

    assertThat(tarEntries(ours))
        .extracting(entry -> entry.split(" ")[0] + " " + entry.split(" ")[1])
        .containsExactly("0 .gitattributes", "5 a:b/", "0 a:b/kept");
  }

  @Test
  void archivesDirectoriesNamedLikeWindowsDevicesOnEveryPlatform() {
    String file = "100644 blob " + blob("kept\n");
    String directory = "040000 tree " + mktree(file + "\tkept\n" + file + "\tdrop.log");
    String tree =
        mktree(
            "100644 blob " + blob("*.log export-ignore\n") + "\t.gitattributes\n"
                + directory + "\tnul\n" + directory + "\tcon\n" + directory + "\taux");

    byte[] ours = archive(tree, new ArchiveOptions());

    assertThat(tarEntries(ours))
        .extracting(entry -> entry.split(" ")[0] + " " + entry.split(" ")[1])
        .containsExactly(
            "0 .gitattributes", "5 aux/", "0 aux/kept", "5 con/", "0 con/kept", "5 nul/", "0 nul/kept");
  }

  @Test
  void streamsABlobOverTheBigFileThresholdUnfilteredLikeGit() throws IOException {
    git(workTree, "config", "core.bigFileThreshold", "1k");
    stage("100644", "large.txt", "line\n".repeat(500));
    git(workTree, "commit", "-q", "-m", "large");

    byte[] zip = archive("HEAD", new ArchiveOptions().format(ArchiveFormat.ZIP));
    byte[] gitZip = gitArchive("--format=zip", "HEAD");

    assertThat(archive("HEAD", new ArchiveOptions())).isEqualTo(gitArchive("--format=tar", "HEAD"));
    assertThat(zipEntries(zip)).isEqualTo(zipEntries(gitZip));
    assertThat(zipEntries(zip))
        .anyMatch(entry -> entry.startsWith("large.txt ") && entry.contains(" flags=8 "))
        .anyMatch(entry -> entry.startsWith("a.txt ") && entry.contains(" flags=0 "));
    assertThat(localHeaderAndDataDescriptor(zip, "large.txt"))
        .isEqualTo(localHeaderAndDataDescriptor(gitZip, "large.txt"))
        .endsWith(" compressedSizeMatchesCentral=true");
  }

  @Test
  void refusesANegativeBigFileThresholdLikeGit() {
    git(workTree, "config", "core.bigFileThreshold", "-1");

    assertThatThrownBy(() -> gitArchive("--format=zip", "HEAD")).hasMessageContaining("bad numeric config value");
    assertThatThrownBy(() -> archive("HEAD", new ArchiveOptions()))
        .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.INVALID))
        .hasMessageContaining("bad numeric config value '-1' for 'core.bigfilethreshold'");
  }

  @Test
  void writesTheZip64GitArchiveWritesPast65535Entries() throws IOException {
    String file = "100644 blob " + blob("x\n") + "\tf";
    String tree = mktree(IntStream.rangeClosed(0, 0xffff).mapToObj(i -> file + i).collect(Collectors.joining("\n")));
    String commit = git(workTree, "commit-tree", "-m", "many", tree);

    byte[] ours = archive(commit, new ArchiveOptions().format(ArchiveFormat.ZIP));

    assertThat(Arrays.mismatch(ours, gitArchive("--format=zip", commit))).isEqualTo(-1);
    Path written = Files.write(scratch.resolve("many.zip"), ours);
    try (ZipFile zip = new ZipFile(written.toString())) {
      assertThat(zip.size()).isEqualTo(0x10000);
    }
  }

  @Test
  void archivesAPathUnderAnExportIgnoredDirectoryAsNothingLikeGit() throws IOException {
    ArchiveOptions options = new ArchiveOptions().paths(List.of("private/key"));

    byte[] ours = archive("HEAD", options);

    assertThat(ours).isEqualTo(gitArchive("--format=tar", "HEAD", "private/key"));
    assertThat(tarEntries(ours)).noneMatch(entry -> entry.contains("private"));
  }

  @Test
  void writesTheTarOfATreeWithoutACommitComment() throws IOException {
    String tree = git(workTree, "rev-parse", "HEAD^{tree}");

    long before = Instant.now().getEpochSecond();
    byte[] ours = archive(tree, new ArchiveOptions());
    long after = Instant.now().getEpochSecond();

    assertThat(tarEntries(withoutTimes(ours)))
        .isEqualTo(tarEntries(withoutTimes(gitArchive("--format=tar", tree))))
        .noneMatch(entry -> entry.startsWith("g pax_global_header "));
    assertThat(Long.parseLong(new String(ours, 136, 11, StandardCharsets.US_ASCII), 8)).isBetween(before, after);
  }

  private static byte[] withoutTimes(byte[] tar) {
    byte[] copy = tar.clone();
    for (int offset = 0; offset + 512 <= copy.length; ) {
      if (copy[offset] == 0) {
        offset += 512;
        continue;
      }
      long size = Long.parseLong(new String(copy, offset + 124, 11, StandardCharsets.US_ASCII), 8);
      Arrays.fill(copy, offset + 136, offset + 156, (byte) ' ');
      offset += 512 + (int) ((size + 511) / 512 * 512);
    }
    return copy;
  }

  @Test
  void writesOnlyTheGivenPathsWithTheirDirectoriesLikeGitArchive() throws IOException {
    assertThat(archive("HEAD", new ArchiveOptions().paths(List.of("dir/sub", "a.txt", LONG_DIRECTORY))))
        .isEqualTo(gitArchive("--format=tar", "HEAD", "dir/sub", "a.txt", LONG_DIRECTORY));
  }

  @Test
  void writesTheTarGzGitArchiveWritesOnceUncompressed() throws IOException {
    byte[] ours = archive("HEAD", new ArchiveOptions().format(ArchiveFormat.TGZ));

    assertThat(gunzip(ours)).isEqualTo(gunzip(gitArchive("--format=tar.gz", "HEAD")));
  }

  @ParameterizedTest
  @ValueSource(strings = {"", "project/"})
  void writesTheZipEntriesGitArchiveWrites(String prefix) throws IOException {
    byte[] ours = archive("HEAD", new ArchiveOptions().format(ArchiveFormat.ZIP).prefix(prefix));
    byte[] theirs = gitArchive("--format=zip", "--prefix=" + prefix, "HEAD");

    assertThat(zipEntries(ours)).isEqualTo(zipEntries(theirs)).isNotEmpty();
    assertThat(zipComment(ours)).isEqualTo(zipComment(theirs)).isEqualTo(git(workTree, "rev-parse", "HEAD"));
  }

  @Test
  void archivesABareRepositoryLikeGit() throws IOException {
    Path bare = scratch.resolve("bare.git");
    git(scratch, "clone", "-q", "--bare", workTree.toString(), bare.toString());
    ByteArrayOutputStream ours = new ByteArrayOutputStream();

    try (Repository repository = Repository.open(bare);
        GitObject head = repository.revParse("HEAD")) {
      repository.archive(head, ours);
    }

    Path theirs = scratch.resolve("bare.tar");
    git(bare, "archive", "-o", theirs.toString(), "HEAD");
    assertThat(ours.toByteArray()).isEqualTo(Files.readAllBytes(theirs));
  }

  private void stage(String mode, String path, String content) {
    git(workTree, "update-index", "--add", "--cacheinfo", mode + "," + blob(content) + "," + path);
  }

  private String blob(String content) {
    return gitWithInput(workTree, content, "hash-object", "-w", "--stdin");
  }

  private String mktree(String entries) {
    return gitWithInput(workTree, entries + "\n", "mktree");
  }

  private byte[] archive(String revision, ArchiveOptions options) {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    try (Repository repository = Repository.open(workTree);
        GitObject treeish = repository.revParse(revision)) {
      repository.archive(treeish, out, options);
    }
    return out.toByteArray();
  }

  private byte[] gitArchive(String... arguments) throws IOException {
    Path file = Files.createTempFile(scratch, "git-archive", "");
    List<String> command = new ArrayList<>(List.of("archive", "-o", file.toString()));
    command.addAll(List.of(arguments));
    git(workTree, command.toArray(String[]::new));
    return Files.readAllBytes(file);
  }

  private static byte[] gunzip(byte[] compressed) throws IOException {
    try (InputStream in = new GZIPInputStream(new ByteArrayInputStream(compressed))) {
      return in.readAllBytes();
    }
  }

  private static List<String> tarEntries(byte[] tar) {
    List<String> entries = new ArrayList<>();
    for (int offset = 0; offset + 512 <= tar.length; ) {
      if (tar[offset] == 0) {
        offset += 512;
        continue;
      }
      String name = new String(tar, offset, 100, StandardCharsets.UTF_8).replace("\0", "");
      long size = Long.parseLong(new String(tar, offset + 124, 11, StandardCharsets.US_ASCII), 8);
      String prefix = new String(tar, offset + 345, 155, StandardCharsets.UTF_8).replace("\0", "");
      String header = HexFormat.of().formatHex(tar, offset + 100, offset + 345);
      entries.add((char) tar[offset + 156] + " " + (prefix.isEmpty() ? "" : prefix + "/") + name + " " + header);
      offset += 512 + (int) ((size + 511) / 512 * 512);
    }
    return entries;
  }

  private List<String> zipEntries(byte[] zip) throws IOException {
    Path file = Files.createTempFile(scratch, "archive", ".zip");
    Files.write(file, zip);
    List<String> entries = new ArrayList<>();
    ByteBuffer bytes = ByteBuffer.wrap(zip).order(ByteOrder.LITTLE_ENDIAN);
    int offset = bytes.getInt(zip.length - 22 - zipComment(zip).length() + 16);
    try (ZipFile zipFile = new ZipFile(file.toString())) {
      while (bytes.getInt(offset) == 0x02014b50) {
        int nameLength = Short.toUnsignedInt(bytes.getShort(offset + 28));
        int extraEnd = offset + 46 + nameLength + Short.toUnsignedInt(bytes.getShort(offset + 30));
        String name = new String(zip, offset + 46, nameLength, StandardCharsets.UTF_8);
        ZipEntry entry = zipFile.getEntry(name);
        byte[] content;
        try (InputStream in = zipFile.getInputStream(entry)) {
          content = in.readAllBytes();
        }
        entries.add(
            String.join(
                " ",
                name,
                "madeBy=" + Integer.toHexString(Short.toUnsignedInt(bytes.getShort(offset + 4))),
                "needed=" + bytes.getShort(offset + 6),
                "flags=" + bytes.getShort(offset + 8),
                "time=" + Integer.toHexString(bytes.getInt(offset + 12)),
                "crc=" + Integer.toHexString(bytes.getInt(offset + 16)),
                "size=" + bytes.getInt(offset + 24),
                "internal=" + bytes.getShort(offset + 36),
                "external=" + Integer.toHexString(bytes.getInt(offset + 38)),
                "extra=" + HexFormat.of().formatHex(zip, offset + 46 + nameLength, extraEnd),
                "content=" + HexFormat.of().formatHex(content)));
        offset = extraEnd + Short.toUnsignedInt(bytes.getShort(offset + 32));
      }
    }
    return entries;
  }

  private static String localHeaderAndDataDescriptor(byte[] zip, String name) {
    ByteBuffer bytes = ByteBuffer.wrap(zip).order(ByteOrder.LITTLE_ENDIAN);
    int offset = bytes.getInt(zip.length - 22 - zipComment(zip).length() + 16);
    while (bytes.getInt(offset) == 0x02014b50) {
      int nameLength = Short.toUnsignedInt(bytes.getShort(offset + 28));
      if (new String(zip, offset + 46, nameLength, StandardCharsets.UTF_8).equals(name)) {
        int compressedSize = bytes.getInt(offset + 20);
        int local = bytes.getInt(offset + 42);
        int localEnd = local + 30 + nameLength + Short.toUnsignedInt(bytes.getShort(local + 28));
        int descriptor = localEnd + compressedSize;
        return HexFormat.of().formatHex(zip, local, localEnd)
            + " descriptor "
            + HexFormat.of().formatHex(zip, descriptor, descriptor + 8)
            + HexFormat.of().formatHex(zip, descriptor + 12, descriptor + 16)
            + " compressedSizeMatchesCentral="
            + (bytes.getInt(descriptor + 8) == compressedSize);
      }
      offset +=
          46
              + nameLength
              + Short.toUnsignedInt(bytes.getShort(offset + 30))
              + Short.toUnsignedInt(bytes.getShort(offset + 32));
    }
    throw new IllegalStateException(name + " is not in the zip");
  }

  private static String zipComment(byte[] zip) {
    for (int end = zip.length - 22; end >= 0; end--) {
      if (zip[end] == 0x50 && zip[end + 1] == 0x4b && zip[end + 2] == 5 && zip[end + 3] == 6) {
        int length = Short.toUnsignedInt(ByteBuffer.wrap(zip, end + 20, 2).order(ByteOrder.LITTLE_ENDIAN).getShort());
        return new String(zip, end + 22, length, StandardCharsets.US_ASCII);
      }
    }
    throw new IllegalStateException("no end of central directory");
  }
}
