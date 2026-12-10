package com.marvinformatics.libgit4j.it;

import static org.assertj.core.api.Assertions.assertThat;

import com.marvinformatics.libgit4j.CloneBuilder;
import com.marvinformatics.libgit4j.FetchOptions;
import com.marvinformatics.libgit4j.GitObject;
import com.marvinformatics.libgit4j.ObjectFormat;
import com.marvinformatics.libgit4j.Repository;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.Parameter;

/**
 * Starts libgit2 from an entry point whose first native call is not {@code git_libgit2_init}, in a
 * fresh JVM so nothing else has started it before, not even {@link IsolatedGitConfig}; only its
 * environment isolates the global and xdg config, and it still reads the system config.
 */
@BothFormats
class FirstLibgit2CallIT {

  @TempDir static Path root;
  @TempDir Path target;

  private static Fixture fixture;

  @Parameter ObjectFormat format;

  @BeforeAll
  static void createFixture() throws Exception {
    fixture = new Fixture(root);
  }

  @AfterAll
  static void stopGitHttpBackend() {
    fixture.close();
  }

  @Test
  void aShallowCloneOfAFullRevisionIdCanBeTheFirstCallInTheProcess() throws Exception {
    String middle = fixture.history(format).middle();
    ProcessBuilder clone =
        new ProcessBuilder(
                Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                "--enable-native-access=ALL-UNNAMED",
                "-cp",
                System.getProperty("java.class.path"),
                ShallowCloneOfRevision.class.getName(),
                fixture.url(Fixture.permissiveRepositoryName(format)),
                middle,
                target.toString())
            .redirectErrorStream(true);
    clone.environment().put("HOME", IsolatedGitConfig.HOME.toString());
    clone.environment().put("XDG_CONFIG_HOME", IsolatedGitConfig.HOME.resolve(".config").toString());
    clone.environment().put("USERPROFILE", IsolatedGitConfig.HOME.toString());
    Process process = clone.start();
    List<String> output = new String(process.getInputStream().readAllBytes()).lines().toList();

    assertThat(process.waitFor()).as(String.join("\n", output)).isZero();
    assertThat(output).contains("HEAD " + middle);
  }

  /** Clones the revision at depth 1 as the process's first libgit4j call and prints HEAD's id. */
  public static final class ShallowCloneOfRevision {
    public static void main(String[] arguments) {
      try (Repository repository =
              new CloneBuilder()
                  .revision(arguments[1])
                  .fetchOptions(new FetchOptions().depth(1))
                  .clone(arguments[0], Path.of(arguments[2]));
          GitObject head = repository.revParse("HEAD^{commit}")) {
        System.out.println("HEAD " + head.id());
      }
    }
  }
}
