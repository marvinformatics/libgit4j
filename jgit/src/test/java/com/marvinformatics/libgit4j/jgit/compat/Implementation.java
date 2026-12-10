package com.marvinformatics.libgit4j.jgit.compat;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;

/// Runs one scenario class against an implementation of the `org.eclipse.jgit` API.
///
/// Both implementations share package names, so real JGit lives in its own class loader whose
/// parent is the platform loader: it sees the scenario bytecode and the pinned JGit jars, never
/// libgit4j-jgit. The same scenario bytecode, compiled against libgit4j-jgit, links against both.
public enum Implementation {
  JGIT,
  LIBGIT4J;

  private static ClassLoader referenceLoader;

  public Object run(Class<?> scenarios, String method, Object... args) {
    try {
      Class<?> loaded = Class.forName(scenarios.getName(), true, loader());
      Method target =
          Arrays.stream(loaded.getMethods())
              .filter(m -> m.getName().equals(method) && m.getParameterCount() == args.length)
              .findFirst()
              .orElseThrow(() -> new NoSuchMethodException(scenarios.getName() + "." + method));
      return target.invoke(null, args);
    } catch (InvocationTargetException e) {
      return "throws " + e.getCause().getClass().getName();
    } catch (ReflectiveOperationException e) {
      throw new IllegalStateException(e);
    }
  }

  private ClassLoader loader() {
    return this == LIBGIT4J ? Implementation.class.getClassLoader() : reference();
  }

  private static synchronized ClassLoader reference() {
    if (referenceLoader == null) {
      List<URL> urls = new ArrayList<>();
      urls.add(testClasses());
      Path jars = Path.of(System.getProperty("reference.jgit.directory"));
      try (Stream<Path> files = Files.list(jars)) {
        for (Path jar : files.filter(p -> p.toString().endsWith(".jar")).sorted().toList()) {
          urls.add(jar.toUri().toURL());
        }
      } catch (IOException e) {
        throw new UncheckedIOException(e);
      }
      referenceLoader =
          new URLClassLoader(
              "reference-jgit", urls.toArray(URL[]::new), ClassLoader.getPlatformClassLoader());
    }
    return referenceLoader;
  }

  private static URL testClasses() {
    return Implementation.class.getProtectionDomain().getCodeSource().getLocation();
  }
}
