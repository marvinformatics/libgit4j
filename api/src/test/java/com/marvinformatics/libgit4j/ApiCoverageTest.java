package com.marvinformatics.libgit4j;

import static org.assertj.core.api.Assertions.assertThat;

import com.marvinformatics.libgit4j.internal.ffi.Git2;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Checks that the public API wraps every libgit2 function libgit4j-libgit2 binds: each one is
 * called from {@code src/main/java} or listed in {@code not-wrapped.txt} with a reason.
 */
class ApiCoverageTest {

  private static final Path SOURCES = Path.of("src", "main", "java");
  private static final Path NOT_WRAPPED = Path.of("src", "test", "resources", "not-wrapped.txt");
  private static final Pattern CALL = Pattern.compile("\\bgit2(?:\\(\\))?\\s*\\.\\s*(git_[a-z0-9_]+)\\(");
  private static final Pattern FUNCTION = Pattern.compile("git_[a-z0-9_]+");

  private final Set<String> bound =
      Arrays.stream(Git2.class.getMethods())
          .map(Method::getName)
          .filter(name -> FUNCTION.matcher(name).matches())
          .collect(Collectors.toCollection(TreeSet::new));
  private final Set<String> called = calledFromTheApi();
  private final Map<String, String> notWrapped = notWrapped();

  @Test
  void everyBoundFunctionIsCalledOrListedAsNotWrapped() {
    List<String> missing =
        bound.stream().filter(f -> !called.contains(f) && !notWrapped.containsKey(f)).toList();

    assertThat(missing)
        .withFailMessage(
            "%d bound libgit2 functions are neither called by the api nor listed in %s. Wrap each, or"
                + " add it there with a reason:%n%s",
            missing.size(),
            NOT_WRAPPED,
            String.join(System.lineSeparator(), missing))
        .isEmpty();
  }

  @Test
  void listsOnlyBoundFunctionsTheApiDoesNotCall() {
    List<String> stale =
        notWrapped.keySet().stream().filter(f -> called.contains(f) || !bound.contains(f)).toList();

    assertThat(stale)
        .withFailMessage(
            "Remove these from %s; the api calls them or libgit4j-libgit2 does not bind them:%n%s",
            NOT_WRAPPED,
            String.join(System.lineSeparator(), stale))
        .isEmpty();
  }

  @Test
  void everyListedFunctionHasAReason() {
    assertThat(notWrapped).allSatisfy((function, reason) -> assertThat(reason).as(function).isNotBlank());
  }

  private static Set<String> calledFromTheApi() {
    try (Stream<Path> files = Files.walk(SOURCES)) {
      Set<String> called = new TreeSet<>();
      for (Path file : files.filter(f -> f.toString().endsWith(".java")).toList()) {
        Matcher call = CALL.matcher(Files.readString(file));
        while (call.find()) {
          called.add(call.group(1));
        }
      }
      return called;
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private static Map<String, String> notWrapped() {
    try {
      Map<String, String> notWrapped = new TreeMap<>();
      for (String line : Files.readAllLines(NOT_WRAPPED)) {
        if (!line.isBlank()) {
          int hash = line.indexOf('#');
          String function = (hash < 0 ? line : line.substring(0, hash)).strip();
          notWrapped.put(function, hash < 0 ? "" : line.substring(hash + 1).strip());
        }
      }
      return notWrapped;
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }
}
