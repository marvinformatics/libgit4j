package com.marvinformatics.libgit4j;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Checks that the default {@link Logger} text cannot be forged by the server or the repository. */
class LoggerTest {

  private static final String FORGED = "line1\nINFO: forged\r\u001b[31m\u0007\u000b ";

  private final List<String> lines = new ArrayList<>();
  private final Logger logger =
      new Logger() {
        @Override
        protected void log(Operation operation, String format, Object... args) {
          lines.add(String.format(format, args));
        }
      };

  @Test
  void escapesControlCharactersFromTheServerAndTheRepository() {
    Operation operation =
        new Operation.SubmoduleUpdate(
            FORGED, "https://host/", Oid.fromString("0123456789abcdef0123456789abcdef01234567"), 0);
    GitException error = new GitException(ErrorCode.GENERIC, ErrorClass.NET, FORGED, false);

    logger.logStart(operation);
    logger.logSuccess(operation, Duration.ZERO);
    logger.logFatalError(operation, error, Duration.ZERO);
    logger.logRetry(operation, error, 2);
    logger.logCredentialRequest(operation, "https://host/" + FORGED, "user", 1);
    logger.logRemoteMessage(operation, FORGED);
    logger.logCheckoutProgress(operation, FORGED, 1, 2);
    logger.logWarning(operation, FORGED);
    logger.logCheckedOut(operation, Oid.fromString("0123456789abcdef0123456789abcdef01234567"), FORGED);

    assertThat(lines)
        .hasSize(9)
        .allSatisfy(
            line -> assertThat(line).doesNotContain("\n", "\r", "\u001b", "\u0007", "\u000b", " "));
    assertThat(lines)
        .filteredOn(line -> line.contains("line1"))
        .hasSize(8)
        .allSatisfy(line -> assertThat(line).contains("line1\\u000aINFO: forged\\u000d\\u001b[31m"));
  }

  @Test
  void writesWarningsAndTheCheckedOutCommitLikeGit() {
    Operation operation = new Operation.Clone("/srv/repo.git", null, 1);

    logger.logWarning(operation, "--depth is ignored in local clones; use file:// instead.");
    logger.logCheckedOut(operation, Oid.fromString("0123456789abcdef0123456789abcdef01234567"), "Add two");

    assertThat(lines)
        .containsExactly(
            "warning: --depth is ignored in local clones; use file:// instead.",
            "HEAD is now at 0123456 Add two");
  }

  @Test
  void logsWhatFailedToBeRemovedAfterTheFatalError() {
    Operation operation = new Operation.Clone("https://host/repo.git", null, 0);
    GitException error = new GitException(ErrorCode.GENERIC, ErrorClass.NET, "connection reset", false);
    error.addSuppressed(new IllegalStateException("Cannot remove /work/repo"));

    logger.logFatalError(operation, error, Duration.ZERO);

    assertThat(lines)
        .containsExactly(
            "fatal: connection reset [GENERIC/NET] (network=true cancelled=false, after 0 ms)",
            "suppressed: java.lang.IllegalStateException: Cannot remove /work/repo");
  }

  @Test
  void printableKeepsOrdinaryText() {
    String text = "remote: Enumerating objects: 3, done. é😀";

    assertThat(Logger.printable(text)).isEqualTo(text);
    assertThat(Logger.printable(null)).isNull();
  }
}
