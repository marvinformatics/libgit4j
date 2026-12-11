package com.marvinformatics.libgit4j.internal.ffi;

import static java.lang.foreign.ValueLayout.JAVA_INT;
import static java.lang.invoke.MethodType.methodType;
import static org.assertj.core.api.Assertions.assertThat;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodHandles.Lookup;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class BindingsLoadTest {

  private final Git2 git2 = Git2Loader.git2();

  @Test
  void callsLibgit2() {
    try (Arena arena = Arena.ofConfined()) {
      MemorySegment major = arena.allocate(Integer.BYTES);
      MemorySegment minor = arena.allocate(Integer.BYTES);
      MemorySegment revision = arena.allocate(Integer.BYTES);

      assertThat(git2.git_libgit2_init()).isPositive();
      assertThat(git2.git_libgit2_version(major, minor, revision)).isZero();
      assertThat(major.get(JAVA_INT, 0)).isEqualTo(2);
    }
  }

  @Test
  void supportsSshThroughTheSystemSsh() {
    assertThat(git2.git_libgit2_features() & git2.GIT_FEATURE_SSH()).isNotZero();
    MemorySegment backend = git2.git_libgit2_feature_backend(git2.GIT_FEATURE_SSH());
    assertThat(backend.reinterpret(Long.MAX_VALUE).getString(0)).isEqualTo("exec");
  }

  @Test
  void loadsTheBindingsOfThisOsFamily() {
    assertThat(git2.getClass().getPackageName()).endsWith("." + System.getProperty("libgit2.os"));
  }

  @Test
  void resolvesEveryBoundFunction() throws ClassNotFoundException {
    Class<?> git2h = Class.forName(git2.getClass().getPackageName() + ".git2_h");
    List<String> unresolved = new ArrayList<>();
    for (String symbol : Symbols.bound().keySet()) {
      if (!Symbols.kind(symbol).equals(Symbols.FUNCTION)) {
        continue;
      }
      String function = Symbols.name(symbol);
      resolve(git2h, function).ifPresent(problem -> unresolved.add(function + ": " + problem));
    }

    assertThat(unresolved)
        .withFailMessage(
            "These bound functions do not resolve against libgit2 on %s:%n%s",
            System.getProperty("libgit2.os"),
            String.join(System.lineSeparator(), unresolved))
        .isEmpty();
  }

  private static Optional<String> resolve(Class<?> git2h, String function) {
    Lookup lookup = MethodHandles.lookup();
    try {
      Optional<Class<?>> variadic =
          Arrays.stream(git2h.getClasses()).filter(c -> c.getSimpleName().equals(function)).findFirst();
      if (variadic.isPresent()) {
        MemorySegment address = (MemorySegment) lookup.findStatic(variadic.get(), "address", methodType(MemorySegment.class)).invoke();
        return address.equals(MemorySegment.NULL) ? Optional.of("no symbol") : Optional.empty();
      }
      MemorySegment address = (MemorySegment) lookup.findStatic(git2h, function + "$address", methodType(MemorySegment.class)).invoke();
      MethodHandle handle = (MethodHandle) lookup.findStatic(git2h, function + "$handle", methodType(MethodHandle.class)).invoke();
      return address.equals(MemorySegment.NULL) || handle == null ? Optional.of("no symbol") : Optional.empty();
    } catch (ReflectiveOperationException e) {
      return Optional.of("no binding: " + e);
    } catch (Throwable e) {
      return Optional.of(e.toString());
    }
  }
}
