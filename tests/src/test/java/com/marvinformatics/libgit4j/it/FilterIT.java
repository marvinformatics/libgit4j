package com.marvinformatics.libgit4j.it;

import static com.marvinformatics.libgit4j.it.GitCli.git;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.marvinformatics.libgit4j.CheckoutOptions;
import com.marvinformatics.libgit4j.ErrorClass;
import com.marvinformatics.libgit4j.ErrorCode;
import com.marvinformatics.libgit4j.Filter;
import com.marvinformatics.libgit4j.FilterRegistration;
import com.marvinformatics.libgit4j.FilterSource;
import com.marvinformatics.libgit4j.GitException;
import com.marvinformatics.libgit4j.Index;
import com.marvinformatics.libgit4j.InitOptions;
import com.marvinformatics.libgit4j.Libgit4j;
import com.marvinformatics.libgit4j.ObjectFormat;
import com.marvinformatics.libgit4j.Oid;
import com.marvinformatics.libgit4j.Repository;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.parallel.ResourceLock;
import org.junit.jupiter.params.Parameter;

/**
 * Registers a ROT13 filter through the public API and checks, on SHA-1 and SHA-256 repositories,
 * that libgit4j's add and checkout store and write the same content as git running {@code tr} as
 * the filter's clean and smudge commands.
 */
@BothFormats
class FilterIT {

  private static final String ROT13_COMMAND = "tr A-Za-z N-ZA-Mn-za-m";
  private static final String PLAIN = "Hello, filter\n";
  private static final String STORED = "Uryyb, svygre\n";
  private static final int WRITE_CHUNK = 1000;
  private static final AtomicInteger FILTER_NAMES = new AtomicInteger();

  @TempDir Path workTree;

  @Parameter ObjectFormat format;

  private String name;

  @BeforeEach
  void initARepositoryFilteringTxtFiles() throws IOException {
    workTree = workTree.toRealPath();
    name = "rot13-" + FILTER_NAMES.incrementAndGet();
    Repository.init(workTree, new InitOptions().objectFormat(format).initialBranch("main")).close();
    git(workTree, "config", "filter." + name + ".clean", ROT13_COMMAND);
    git(workTree, "config", "filter." + name + ".smudge", ROT13_COMMAND);
    write(".gitattributes", "*.txt filter=" + name + "\n");
    write("hello.txt", PLAIN);
    write("notes.md", PLAIN);
  }

  @Test
  void addStoresWhatGitsCleanCommandStores() {
    List<FilterSource> cleaned = new CopyOnWriteArrayList<>();

    try (FilterRegistration registration = Libgit4j.registerFilter(name, new Rot13(cleaned));
        Repository repository = Repository.open(workTree);
        Index index = repository.index()) {
      index.addPath("hello.txt");
      index.addPath("notes.md");
      index.write();
    }

    assertThat(git(workTree, "cat-file", "blob", ":hello.txt")).isEqualTo(STORED.strip());
    assertThat(git(workTree, "rev-parse", ":hello.txt"))
        .isEqualTo(git(workTree, "hash-object", "--path=hello.txt", "hello.txt"));
    assertThat(git(workTree, "cat-file", "blob", ":notes.md")).isEqualTo(PLAIN.strip());
    assertThat(cleaned)
        .containsExactly(
            new FilterSource(
                "hello.txt", Optional.empty(), workTree.resolve(".git"), workTree.resolve(".git"), Optional.of(workTree)));
  }

  @Test
  void checkoutWritesWhatGitsSmudgeCommandWrites() throws IOException {
    git(workTree, "add", "-A");
    git(workTree, "commit", "-q", "-m", "filtered");
    Oid blob = Oid.fromString(git(workTree, "rev-parse", "HEAD:hello.txt"));
    Files.delete(workTree.resolve("hello.txt"));
    List<FilterSource> smudged = new CopyOnWriteArrayList<>();

    try (FilterRegistration registration = Libgit4j.registerFilter(name, new Rot13(smudged));
        Repository repository = Repository.open(workTree)) {
      repository.checkoutHead(new CheckoutOptions().force(true));
    }

    assertThat(git(workTree, "cat-file", "blob", "HEAD:hello.txt")).isEqualTo(STORED.strip());
    assertThat(Files.readString(workTree.resolve("hello.txt"))).isEqualTo(PLAIN);
    assertThat(smudged)
        .containsExactly(
            new FilterSource(
                "hello.txt", Optional.of(blob), workTree.resolve(".git"), workTree.resolve(".git"), Optional.of(workTree)));
  }

  @Test
  void cloneSmudgesTheFilesItChecksOut(@TempDir Path clone) throws IOException {
    git(workTree, "add", "-A");
    git(workTree, "commit", "-q", "-m", "filtered");

    try (FilterRegistration registration = Libgit4j.registerFilter(name, new Rot13(new CopyOnWriteArrayList<>()));
        Repository cloned = Repository.clone(workTree.toString(), clone.resolve("copy"))) {
      assertThat(Files.readString(clone.resolve("copy").resolve("hello.txt"))).isEqualTo(PLAIN);
    }
  }

  @Test
  void aFilterThatThrowsFailsTheCheckoutWithItsExceptionAsCause() throws IOException {
    git(workTree, "add", "-A");
    git(workTree, "commit", "-q", "-m", "filtered");
    Files.delete(workTree.resolve("hello.txt"));
    IOException offline = new IOException("the object store is offline");

    try (FilterRegistration registration = Libgit4j.registerFilter(name, new Failing(offline));
        Repository repository = Repository.open(workTree)) {
      assertThatThrownBy(() -> repository.checkoutHead(new CheckoutOptions().force(true)))
          .isInstanceOfSatisfying(
              GitException.class,
              e -> {
                assertThat(e.code()).isEqualTo(ErrorCode.USER);
                assertThat(e.errorClass()).isEqualTo(ErrorClass.FILTER);
                assertThat(e)
                    .hasMessageContaining("filter " + name + " failed to smudge hello.txt: the object store is offline");
                assertThat(e).hasCause(offline);
              });
    }
  }

  @Test
  void anExceptionWhoseGetMessageThrowsStillFailsTheCheckoutCleanly() throws IOException {
    git(workTree, "add", "-A");
    git(workTree, "commit", "-q", "-m", "filtered");
    Files.delete(workTree.resolve("hello.txt"));
    IOException unprintable =
        new IOException() {
          @Override
          public String getMessage() {
            throw new IllegalStateException("getMessage runs user code");
          }

          @Override
          public String toString() {
            throw new IllegalStateException("toString runs user code");
          }
        };

    try (FilterRegistration registration = Libgit4j.registerFilter(name, new Failing(unprintable));
        Repository repository = Repository.open(workTree)) {
      assertThatThrownBy(() -> repository.checkoutHead(new CheckoutOptions().force(true)))
          .isInstanceOfSatisfying(
              GitException.class,
              e -> {
                assertThat(e.code()).isEqualTo(ErrorCode.USER);
                assertThat(e)
                    .hasMessageContaining(
                        "filter " + name + " failed to smudge hello.txt: " + unprintable.getClass().getName());
                assertThat(e).hasCause(unprintable);
              });
    }
  }

  @Test
  void aClosedRegistrationNoLongerFilters() {
    FilterRegistration registration = Libgit4j.registerFilter(name, new Rot13(new CopyOnWriteArrayList<>()));
    registration.close();
    registration.close();

    try (Repository repository = Repository.open(workTree);
        Index index = repository.index()) {
      index.addPath("hello.txt");
      index.write();
    }

    assertThat(git(workTree, "cat-file", "blob", ":hello.txt")).isEqualTo(PLAIN.strip());
  }

  @Test
  void refusesASecondFilterOfTheSameName() {
    try (FilterRegistration registration = Libgit4j.registerFilter(name, new Rot13(new CopyOnWriteArrayList<>()))) {
      assertThatThrownBy(() -> Libgit4j.registerFilter(name, new Rot13(new CopyOnWriteArrayList<>())))
          .isInstanceOfSatisfying(
              GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.EXISTS));
    }
  }

  @Test
  @ResourceLock("libgit4j.filter-temporary-files")
  void addAndCheckoutFilterALargeFileThenASmallerOneLikeGitsTr() throws IOException {
    String large = largeText();
    write("big.txt", large);
    git(workTree, "add", ".gitattributes", "notes.md");
    List<FilterSource> cleaned = new CopyOnWriteArrayList<>();
    Rot13 cleaning = new Rot13(cleaned);

    try (FilterRegistration registration = Libgit4j.registerFilter(name, cleaning);
        Repository repository = Repository.open(workTree);
        Index index = repository.index()) {
      index.addPath("big.txt");
      index.addPath("hello.txt");
      index.write();
    }
    assertThat(cleaned).extracting(FilterSource::path).containsExactly("big.txt", "hello.txt");
    assertThat(git(workTree, "rev-parse", ":big.txt", ":hello.txt"))
        .isEqualTo(
            git(workTree, "hash-object", "--path=big.txt", "big.txt")
                + "\n"
                + git(workTree, "hash-object", "--path=hello.txt", "hello.txt"));
    git(workTree, "commit", "-q", "-m", "large and small");
    Files.delete(workTree.resolve("big.txt"));
    Files.delete(workTree.resolve("hello.txt"));
    List<FilterSource> smudged = new CopyOnWriteArrayList<>();
    Rot13 smudging = new Rot13(smudged);

    try (FilterRegistration registration = Libgit4j.registerFilter(name, smudging);
        Repository repository = Repository.open(workTree)) {
      repository.checkoutHead(new CheckoutOptions().force(true));
    }

    assertThat(smudged).extracting(FilterSource::path).containsExactly("big.txt", "hello.txt");
    assertThat(Files.readString(workTree.resolve("big.txt"))).isEqualTo(large);
    assertThat(Files.readString(workTree.resolve("hello.txt"))).isEqualTo(PLAIN);
    for (Rot13 filter : List.of(cleaning, smudging)) {
      assertThat(filter.temporaryFilesWhileFiltering().get("big.txt")).hasSize(1);
      assertThat(filter.temporaryFilesWhileFiltering().get("hello.txt")).isEmpty();
    }
    assertThat(filterTemporaryFiles()).isEmpty();
  }

  private static List<Path> filterTemporaryFiles() throws IOException {
    String ofThisJvm = "libgit4j-filter-" + ProcessHandle.current().pid() + "-";
    try (Stream<Path> files = Files.list(Path.of(System.getProperty("java.io.tmpdir")))) {
      return files.filter(file -> file.getFileName().toString().startsWith(ofThisJvm)).toList();
    }
  }

  @Test
  void theStreamsThrowOnceTheFilterReturns() {
    List<InputStream> inputs = new CopyOnWriteArrayList<>();
    List<OutputStream> outputs = new CopyOnWriteArrayList<>();

    try (FilterRegistration registration = Libgit4j.registerFilter(name, new KeepingStreams(inputs, outputs));
        Repository repository = Repository.open(workTree);
        Index index = repository.index()) {
      index.addPath("hello.txt");
    }

    assertThat(inputs).hasSize(1);
    assertThatThrownBy(() -> inputs.getFirst().read()).isInstanceOf(IOException.class).hasMessage("stream closed");
    assertThatThrownBy(() -> outputs.getFirst().write('x'))
        .isInstanceOf(IOException.class)
        .hasMessage("stream closed");
    assertThatThrownBy(() -> outputs.getFirst().write(new byte[] {'x', 'y'}))
        .isInstanceOf(IOException.class)
        .hasMessage("stream closed");
  }

  @Test
  void theStreamsWorkOnlyOnTheFiltersThread() throws IOException {
    List<Throwable> failures = new CopyOnWriteArrayList<>();

    try (FilterRegistration registration = Libgit4j.registerFilter(name, new UsingStreamsOnAnotherThread(failures));
        Repository repository = Repository.open(workTree);
        Index index = repository.index()) {
      index.addPath("hello.txt");
      index.write();
    }

    assertThat(failures).hasSize(2).allSatisfy(failure -> assertThat(failure).isInstanceOf(WrongThreadException.class));
    assertThat(git(workTree, "cat-file", "blob", ":hello.txt")).isEqualTo(PLAIN.strip());
  }

  private static String largeText() {
    StringBuilder text = new StringBuilder();
    for (int line = 0; text.length() < 3 * 1024 * 1024; line++) {
      text.append("Line ").append(line).append(": The Quick Brown Fox Jumps Over The Lazy Dog\n");
    }
    return text.toString();
  }

  private void write(String path, String content) throws IOException {
    Files.writeString(workTree.resolve(path), content);
  }

  private record Rot13(List<FilterSource> sources, Map<String, List<Path>> temporaryFilesWhileFiltering)
      implements Filter {

    Rot13(List<FilterSource> sources) {
      this(sources, new ConcurrentHashMap<>());
    }

    @Override
    public void clean(FilterSource source, InputStream input, OutputStream output) throws IOException {
      rotate(source, input, output);
    }

    @Override
    public void smudge(FilterSource source, InputStream input, OutputStream output) throws IOException {
      rotate(source, input, output);
    }

    private void rotate(FilterSource source, InputStream input, OutputStream output) throws IOException {
      sources.add(source);
      temporaryFilesWhileFiltering.put(source.path(), filterTemporaryFiles());
      byte[] rotated = input.readAllBytes();
      for (int i = 0; i < rotated.length; i++) {
        byte b = rotated[i];
        if (b >= 'a' && b <= 'z') {
          rotated[i] = (byte) ('a' + (b - 'a' + 13) % 26);
        } else if (b >= 'A' && b <= 'Z') {
          rotated[i] = (byte) ('A' + (b - 'A' + 13) % 26);
        }
      }
      for (int offset = 0; offset < rotated.length; offset += WRITE_CHUNK) {
        int length = Math.min(WRITE_CHUNK, rotated.length - offset);
        output.write(rotated[offset]);
        output.write(rotated, offset + 1, length - 1);
      }
    }
  }

  private record KeepingStreams(List<InputStream> inputs, List<OutputStream> outputs) implements Filter {

    @Override
    public void clean(FilterSource source, InputStream input, OutputStream output) throws IOException {
      inputs.add(input);
      outputs.add(output);
      input.transferTo(output);
    }

    @Override
    public void smudge(FilterSource source, InputStream input, OutputStream output) throws IOException {
      clean(source, input, output);
    }
  }

  private record UsingStreamsOnAnotherThread(List<Throwable> failures) implements Filter {

    @Override
    public void clean(FilterSource source, InputStream input, OutputStream output) throws IOException {
      try {
        Thread.ofPlatform().start(() -> failures.add(failureOf(input::read))).join();
        Thread.ofPlatform().start(() -> failures.add(failureOf(() -> output.write('x')))).join();
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
        throw new IOException(e);
      }
      input.transferTo(output);
    }

    @Override
    public void smudge(FilterSource source, InputStream input, OutputStream output) throws IOException {
      clean(source, input, output);
    }

    private static Throwable failureOf(StreamCall call) {
      try {
        call.run();
        return null;
      } catch (IOException | RuntimeException e) {
        return e;
      }
    }

    @FunctionalInterface
    private interface StreamCall {
      void run() throws IOException;
    }
  }

  private record Failing(IOException failure) implements Filter {

    @Override
    public void clean(FilterSource source, InputStream input, OutputStream output) throws IOException {
      throw failure;
    }

    @Override
    public void smudge(FilterSource source, InputStream input, OutputStream output) throws IOException {
      throw failure;
    }
  }
}
