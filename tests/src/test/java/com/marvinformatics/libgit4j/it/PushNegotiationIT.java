package com.marvinformatics.libgit4j.it;

import static com.marvinformatics.libgit4j.it.GitCli.git;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.marvinformatics.libgit4j.ErrorClass;
import com.marvinformatics.libgit4j.ErrorCode;
import com.marvinformatics.libgit4j.FetchOptions;
import com.marvinformatics.libgit4j.GitException;
import com.marvinformatics.libgit4j.InitOptions;
import com.marvinformatics.libgit4j.ObjectFormat;
import com.marvinformatics.libgit4j.Oid;
import com.marvinformatics.libgit4j.PushUpdate;
import com.marvinformatics.libgit4j.Remote;
import com.marvinformatics.libgit4j.Repository;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.Parameter;

/**
 * Pushes to a local bare repository on SHA-1 and SHA-256 with a push negotiation callback, checking
 * that it sees git's pre-push updates before any reference moves and that throwing aborts the push.
 */
@BothFormats
class PushNegotiationIT {

  @TempDir Path directory;

  @Parameter ObjectFormat format;

  private Path workTree;
  private Path origin;
  private Oid main;
  private Oid zero;

  @BeforeEach
  void commitAndCreateAnEmptyBareRepository() throws IOException {
    workTree = directory.resolve("work");
    origin = directory.resolve("origin.git");
    Repository.init(workTree, new InitOptions().objectFormat(format).initialBranch("main")).close();
    Repository.init(origin, new InitOptions().objectFormat(format).bare(true)).close();
    Files.writeString(workTree.resolve("a.txt"), "a\n");
    git(workTree, "add", "a.txt");
    git(workTree, "commit", "-q", "-m", "one");
    git(workTree, "branch", "feature");
    main = Oid.fromString(git(workTree, "rev-parse", "main"));
    zero = Oid.fromString("0".repeat(main.toString().length()));
  }

  @Test
  void seesTheUpdatesBeforeAnyReferenceMoves() {
    List<PushUpdate> seen = new ArrayList<>();
    List<String> remoteBranchesDuringNegotiation = new ArrayList<>();

    push(
        List.of("refs/heads/main:refs/heads/main", "refs/heads/feature:refs/heads/topic"),
        new FetchOptions()
            .pushNegotiation(
                updates -> {
                  seen.addAll(updates);
                  remoteBranchesDuringNegotiation.add(git(origin, "for-each-ref", "refs/heads"));
                }));

    assertThat(seen)
        .containsExactlyInAnyOrder(
            new PushUpdate("refs/heads/main", "refs/heads/main", zero, main),
            new PushUpdate("refs/heads/feature", "refs/heads/topic", zero, main));
    assertThat(remoteBranchesDuringNegotiation).containsExactly("");
    assertThat(git(origin, "rev-parse", "main", "topic")).isEqualTo(main + "\n" + main);
  }

  @Test
  void seesTheRemotesCurrentIdAndDeletions() throws IOException {
    push(List.of("refs/heads/main:refs/heads/main", "refs/heads/feature:refs/heads/feature"), new FetchOptions());
    Files.writeString(workTree.resolve("a.txt"), "b\n");
    git(workTree, "commit", "-q", "-am", "two");
    Oid two = Oid.fromString(git(workTree, "rev-parse", "main"));
    List<PushUpdate> seen = new ArrayList<>();

    push(
        List.of("refs/heads/main:refs/heads/main", ":refs/heads/feature"),
        new FetchOptions().pushNegotiation(seen::addAll));

    assertThat(seen)
        .containsExactlyInAnyOrder(
            new PushUpdate("refs/heads/main", "refs/heads/main", main, two),
            new PushUpdate("", "refs/heads/feature", main, zero));
  }

  @Test
  void throwingAbortsThePushBeforeAnyReferenceMoves() {
    IOException refused = new IOException("objects not uploaded");

    assertThatThrownBy(
            () ->
                push(
                    List.of("refs/heads/main:refs/heads/main"),
                    new FetchOptions()
                        .pushNegotiation(
                            updates -> {
                              throw refused;
                            })))
        .isInstanceOfSatisfying(
            GitException.class,
            e -> {
              assertThat(e.code()).isEqualTo(ErrorCode.USER);
              assertThat(e.errorClass()).isEqualTo(ErrorClass.CALLBACK);
              assertThat(e).hasCause(refused);
            });

    assertThat(git(origin, "for-each-ref", "refs/heads")).isEmpty();
    assertThat(git(origin, "count-objects")).startsWith("0 objects");
  }

  private void push(List<String> refspecs, FetchOptions options) {
    try (Repository repository = Repository.open(workTree);
        Remote remote = repository.remoteAnonymous(origin.toString())) {
      remote.push(refspecs, options);
    }
  }
}
