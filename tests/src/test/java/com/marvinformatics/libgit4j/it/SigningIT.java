package com.marvinformatics.libgit4j.it;

import static com.marvinformatics.libgit4j.it.GitCli.git;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.marvinformatics.libgit4j.CommitSignature;
import com.marvinformatics.libgit4j.ErrorCode;
import com.marvinformatics.libgit4j.GitException;
import com.marvinformatics.libgit4j.ObjectFormat;
import com.marvinformatics.libgit4j.Oid;
import com.marvinformatics.libgit4j.Repository;
import com.marvinformatics.libgit4j.Signature;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.Parameter;

/**
 * Signs SHA-1 and SHA-256 commits with {@link Repository#commitCreateBuffer} and {@link
 * Repository#commitSigned} and an ed25519 SSH key, checks them with {@code git verify-commit}, and
 * reads the signatures {@code git commit -S} writes with {@link Repository#extractSignature}.
 */
@BothFormats
class SigningIT {

  private static final Signature AUTHOR =
      new Signature("Jane Doe", "jane@example.com", OffsetDateTime.parse("2026-01-02T03:04:05-03:00"));

  @TempDir Path scratch;

  @Parameter ObjectFormat format;

  private Path workTree;
  private SshSigner signer;
  private Oid head;
  private Oid tree;

  @BeforeEach
  void commitAFile() throws IOException {
    workTree = scratch.resolve("work");
    String objectFormat = "--object-format=" + format.name().toLowerCase(Locale.ROOT);
    git(scratch, "init", "-q", objectFormat, "-b", "main", workTree.toString());
    Files.writeString(workTree.resolve("a.txt"), "a\n");
    git(workTree, "add", "a.txt");
    git(workTree, "commit", "-q", "-m", "first");
    head = Oid.fromString(git(workTree, "rev-parse", "HEAD"));
    tree = Oid.fromString(git(workTree, "rev-parse", "HEAD^{tree}"));
    signer = SshSigner.generate(scratch);
  }

  @Test
  void createsTheCommitObjectCommitWouldWrite() {
    try (Repository repository = Repository.open(workTree)) {
      String content = repository.commitCreateBuffer(AUTHOR, AUTHOR, "second\n", tree, List.of(head));
      Oid written = repository.commit(null, AUTHOR, AUTHOR, "second\n", tree, List.of(head));

      assertThat(content).isEqualTo(git(workTree, "cat-file", "commit", written.toString()) + "\n");
      assertThat(git(workTree, "rev-parse", "HEAD")).isEqualTo(head.toString());
    }
  }

  @Test
  void signsACommitThatGitVerifies() {
    try (Repository repository = Repository.open(workTree)) {
      String content = repository.commitCreateBuffer(AUTHOR, AUTHOR, "signed\n", tree, List.of(head));
      String signature = signer.sign(content);

      Oid signed = repository.commitSigned(content, signature);

      git(workTree, verifyCommit(signed));
      String field = format == ObjectFormat.SHA256 ? "gpgsig-sha256" : "gpgsig";
      assertThat(git(workTree, "cat-file", "commit", signed.toString()))
          .startsWith("tree " + tree)
          .contains("\n" + field + " -----BEGIN SSH SIGNATURE-----");
      CommitSignature extracted = repository.extractSignature(signed).orElseThrow();
      assertThat(extracted.signedData()).isEqualTo(content.getBytes(StandardCharsets.UTF_8));
      assertThat(signer.verifies(extracted.signedData(), extracted.signature())).isTrue();
    }
  }

  @Test
  void extractsTheSignatureGitCommitDashSWrites() throws IOException {
    Files.writeString(workTree.resolve("a.txt"), "b\n");
    List<String> commit = new ArrayList<>(List.of(signer.gitConfig()));
    commit.addAll(List.of("commit", "-q", "-S", "-am", "signed by git"));
    git(workTree, commit.toArray(String[]::new));
    Oid signed = Oid.fromString(git(workTree, "rev-parse", "HEAD"));

    try (Repository repository = Repository.open(workTree)) {
      CommitSignature extracted = repository.extractSignature(signed).orElseThrow();

      assertThat(extracted.signature()).startsWith("-----BEGIN SSH SIGNATURE-----");
      assertThat(signer.verifies(extracted.signedData(), extracted.signature())).isTrue();
      byte[] tampered = new String(extracted.signedData(), StandardCharsets.UTF_8)
          .replace("signed by git", "signed by someone")
          .getBytes(StandardCharsets.UTF_8);
      assertThat(signer.verifies(tampered, extracted.signature())).isFalse();
    }
  }

  @Test
  void signsInAndReadsFromTheGivenHeader() {
    try (Repository repository = Repository.open(workTree)) {
      String content = repository.commitCreateBuffer(AUTHOR, AUTHOR, "custom header\n", tree, List.of(head));
      String signature = signer.sign(content);

      Oid signed = repository.commitSigned(content, signature, "x-signature");

      assertThat(repository.extractSignature(signed)).isEmpty();
      CommitSignature extracted = repository.extractSignature(signed, "x-signature").orElseThrow();
      assertThat(signer.verifies(extracted.signedData(), extracted.signature())).isTrue();
      assertThat(git(workTree, "cat-file", "commit", signed.toString())).contains("\nx-signature -----BEGIN");
    }
  }

  @Test
  void extractsNothingFromAnUnsignedCommitAndRefusesAMissingOne() {
    try (Repository repository = Repository.open(workTree)) {
      assertThat(repository.extractSignature(head)).isEmpty();
      Oid missing = Oid.fromString("1".repeat(format == ObjectFormat.SHA1 ? 40 : 64));
      assertThatThrownBy(() -> repository.extractSignature(missing))
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.NOT_FOUND));
    }
  }

  private String[] verifyCommit(Oid commit) {
    List<String> command = new ArrayList<>(List.of(signer.gitConfig()));
    command.addAll(List.of("verify-commit", commit.toString()));
    return command.toArray(String[]::new);
  }
}
