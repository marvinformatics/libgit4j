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
  private final Set<String> constants = names(Symbols.CONSTANT);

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
                  staticMethodNames(git2h.get()).stream(),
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
  void everyOsFamilyBindsEveryConstant() {
    List<String> problems = new ArrayList<>();
    for (String os : OS_FAMILIES) {
      bindings(os)
          .ifPresent(
              git2h -> {
                Set<String> bound = staticMethodNames(git2h);
                constants.stream()
                    .filter(constant -> !bound.contains(constant))
                    .forEach(constant -> problems.add("constant " + constant + " has no binding on " + os));
              });
    }

    assertThat(problems)
        .withFailMessage("Constants are missing:%n%s", String.join(System.lineSeparator(), problems))
        .isEmpty();
  }

  @Test
  void git2MapsEveryFunctionAndConstant() {
    Set<String> mapped = Arrays.stream(Git2.class.getMethods()).map(Method::getName).collect(Collectors.toSet());

    List<String> unmapped =
        Stream.concat(
                functions.stream().filter(f -> !mapped.contains(f)).map(f -> "function " + f),
                constants.stream().filter(c -> !mapped.contains(c)).map(c -> "constant " + c))
            .map(symbol -> symbol + " is missing from Git2")
            .toList();

    assertThat(unmapped).withFailMessage(String.join(System.lineSeparator(), unmapped)).isEmpty();
  }

  @Test
  void git2MapsEveryStructAccessorOfEveryOsFamily() {
    Set<String> mapped =
        Arrays.stream(Git2.class.getMethods())
            .map(m -> m.getName() + "/" + m.getParameterCount())
            .collect(Collectors.toSet());
    List<String> problems = new ArrayList<>();
    for (String os : OS_FAMILIES) {
      for (String struct : structs) {
        type(PACKAGE + "." + os + "." + struct)
            .ifPresent(
                type ->
                    Arrays.stream(type.getDeclaredMethods())
                        .filter(m -> Modifier.isPublic(m.getModifiers()) && Modifier.isStatic(m.getModifiers()))
                        .filter(m -> !m.getName().contains("$"))
                        .map(m -> struct + "$" + m.getName() + "/" + m.getParameterCount())
                        .filter(accessor -> !mapped.contains(accessor))
                        .forEach(accessor -> problems.add(accessor + " of " + os + " is missing from Git2")));
      }
    }

    assertThat(problems)
        .withFailMessage("Struct accessors are missing:%n%s", String.join(System.lineSeparator(), problems))
        .isEmpty();
  }

  @Test
  void git2MapsEveryFunctionPointerFieldOfEveryOsFamily() {
    Set<String> mapped = Arrays.stream(Git2.class.getMethods()).map(Method::getName).collect(Collectors.toSet());
    Set<String> callbackTypes =
        Arrays.stream(Git2Callbacks.class.getClasses()).map(Class::getSimpleName).collect(Collectors.toSet());
    List<String> problems = new ArrayList<>();
    for (String os : OS_FAMILIES) {
      for (String struct : structs) {
        type(PACKAGE + "." + os + "." + struct).stream()
            .flatMap(type -> Arrays.stream(type.getClasses()))
            .filter(field -> Arrays.stream(field.getClasses()).anyMatch(c -> c.getSimpleName().equals("Function")))
            .map(field -> struct + "$" + field.getSimpleName())
            .forEach(
                field -> {
                  if (!callbackTypes.contains(field)) {
                    problems.add("Git2Callbacks." + field + " of " + os + " is missing");
                  }
                  Stream.of("$allocate", "$invoke", "$descriptor")
                      .map(suffix -> field + suffix)
                      .filter(method -> !mapped.contains(method))
                      .forEach(method -> problems.add(method + " of " + os + " is missing from Git2"));
                });
      }
    }

    assertThat(problems)
        .withFailMessage("Function pointer fields are missing:%n%s", String.join(System.lineSeparator(), problems))
        .isEmpty();
  }

  private static Set<String> staticMethodNames(Class<?> type) {
    return Arrays.stream(type.getMethods())
        .filter(m -> Modifier.isStatic(m.getModifiers()))
        .map(Method::getName)
        .collect(Collectors.toSet());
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
