package com.marvinformatics.libgit4j.internal.ffi;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

class BindingsParityTest {

  private static final List<String> OS_FAMILIES = List.of("linux", "macos", "windows");
  private static final String PACKAGE = Git2.class.getPackageName();

  private final Set<String> functions = names(Symbols.FUNCTION);
  private final Set<String> structs = names(Symbols.STRUCT);

  @Test
  void buildsTheBindingsOfThisOsFamily() {
    String os = System.getProperty("libgit2.os");

    assertThat(bindings(os)).withFailMessage("No bindings generated for %s", os).isPresent();
  }

  @Test
  void everyOsFamilyBindsEveryFunctionAndStruct() {
    List<String> problems = new ArrayList<>();
    for (String os : OS_FAMILIES) {
      Optional<Class<?>> git2h = bindings(os);
      if (git2h.isEmpty()) {
        continue;
      }
      Set<String> bound =
          Stream.concat(
                  Arrays.stream(git2h.get().getMethods())
                      .filter(m -> Modifier.isStatic(m.getModifiers()))
                      .map(Method::getName),
                  Arrays.stream(git2h.get().getClasses()).map(Class::getSimpleName))
              .collect(Collectors.toSet());
      functions.stream()
          .filter(function -> !bound.contains(function))
          .forEach(function -> problems.add("function " + function + " has no binding on " + os));
      structs.stream()
          .filter(struct -> type(PACKAGE + "." + os + "." + struct).isEmpty())
          .forEach(struct -> problems.add("struct " + struct + " has no binding on " + os));
      Optional<Class<?>> implementation = type(PACKAGE + "." + os + ".Git2Impl");
      if (implementation.isEmpty() || !Git2.class.isAssignableFrom(implementation.get())) {
        problems.add("Git2Impl is missing on " + os);
      }
    }

    assertThat(problems)
        .withFailMessage("Bindings are incomplete:%n%s", String.join(System.lineSeparator(), problems))
        .isEmpty();
  }

  @Test
  void git2MapsEveryFunction() {
    Set<String> mapped = Arrays.stream(Git2.class.getMethods()).map(Method::getName).collect(Collectors.toSet());

    List<String> unmapped =
        functions.stream().filter(function -> !mapped.contains(function)).map(f -> "function " + f + " is missing from Git2").toList();

    assertThat(unmapped).withFailMessage(String.join(System.lineSeparator(), unmapped)).isEmpty();
  }

  private static Set<String> names(String kind) {
    return Symbols.bound().keySet().stream()
        .filter(symbol -> Symbols.kind(symbol).equals(kind))
        .map(Symbols::name)
        .collect(Collectors.toSet());
  }

  private static Optional<Class<?>> bindings(String os) {
    return type(PACKAGE + "." + os + ".git2_h");
  }

  private static Optional<Class<?>> type(String name) {
    try {
      return Optional.of(Class.forName(name, false, BindingsParityTest.class.getClassLoader()));
    } catch (ClassNotFoundException e) {
      return Optional.empty();
    }
  }
}
