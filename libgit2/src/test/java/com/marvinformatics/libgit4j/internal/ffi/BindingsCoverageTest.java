package com.marvinformatics.libgit4j.internal.ffi;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;

class BindingsCoverageTest {

  private final Map<String, String> declared = Symbols.declaredByLibgit2();
  private final Map<String, String> bound = Symbols.bound();
  private final Map<String, String> notBound = Symbols.notBound();

  @Test
  void findsLibgit2Headers() {
    assertThat(declared.keySet()).contains("function git_libgit2_init", "struct git_oid");
  }

  @Test
  void everyDeclaredSymbolIsBoundOrListedAsNotBound() {
    List<String> missing =
        declared.keySet().stream()
            .filter(symbol -> !bound.containsKey(symbol) && !notBound.containsKey(symbol))
            .map(symbol -> Symbols.line(symbol) + "   # " + declared.get(symbol))
            .toList();

    assertThat(missing)
        .withFailMessage(
            "libgit2 declares %d symbols that are neither bound nor listed as not bound. Add each line"
                + " to src/jextract/includes.txt to bind it, or to src/jextract/not-bound.txt with a"
                + " reason:%n%s",
            missing.size(),
            String.join(System.lineSeparator(), missing))
        .isEmpty();
  }

  @Test
  void listsOnlySymbolsLibgit2Declares() {
    TreeSet<String> stale = new TreeSet<>(bound.keySet());
    stale.addAll(notBound.keySet());
    stale.removeAll(declared.keySet());

    assertThat(stale)
        .withFailMessage(
            "libgit2 no longer declares these symbols; remove them from src/jextract/includes.txt or"
                + " not-bound.txt:%n%s",
            String.join(System.lineSeparator(), stale.stream().map(Symbols::line).toList()))
        .isEmpty();
  }

  @Test
  void neverListsASymbolAsBothBoundAndNotBound() {
    TreeSet<String> both = new TreeSet<>(bound.keySet());
    both.retainAll(notBound.keySet());

    assertThat(both)
        .withFailMessage(
            "These symbols are in both src/jextract/includes.txt and not-bound.txt:%n%s",
            String.join(System.lineSeparator(), both.stream().map(Symbols::line).toList()))
        .isEmpty();
  }

  @Test
  void givesAReasonForEverySymbolNotBound() {
    List<String> unexplained =
        notBound.entrySet().stream()
            .filter(entry -> entry.getValue().isBlank())
            .map(entry -> Symbols.line(entry.getKey()))
            .toList();

    assertThat(unexplained)
        .withFailMessage(
            "Add a `# reason` to these lines of src/jextract/not-bound.txt:%n%s",
            String.join(System.lineSeparator(), unexplained))
        .isEmpty();
  }
}
