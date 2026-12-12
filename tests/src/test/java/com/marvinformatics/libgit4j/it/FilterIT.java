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
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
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

  @TempDir Path workTree;

  @Parameter ObjectFormat format;

  private String name;

  @BeforeEach
  void initARepositoryFilteringTxtFiles() throws IOException {
    workTree = workTree.toRealPath();
    name = "rot13-" + format.name().toLowerCase(Locale.ROOT);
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
            new FilterSource("hello.txt", Optional.empty(), workTree.resolve(".git"), Optional.of(workTree)));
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
            new FilterSource("hello.txt", Optional.of(blob), workTree.resolve(".git"), Optional.of(workTree)));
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
                assertThat(e).hasMessageContaining("filter " + name + " failed to smudge hello.txt");
                assertThat(e).hasCause(offline);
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

  private void write(String path, String content) throws IOException {
    Files.writeString(workTree.resolve(path), content);
  }

  private record Rot13(List<FilterSource> sources) implements Filter {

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
      StringBuilder rotated = new StringBuilder();
      for (char c : new String(input.readAllBytes(), StandardCharsets.UTF_8).toCharArray()) {
        if (c >= 'a' && c <= 'z') {
          rotated.append((char) ('a' + (c - 'a' + 13) % 26));
        } else if (c >= 'A' && c <= 'Z') {
          rotated.append((char) ('A' + (c - 'A' + 13) % 26));
        } else {
          rotated.append(c);
        }
      }
      output.write(rotated.toString().getBytes(StandardCharsets.UTF_8));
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
