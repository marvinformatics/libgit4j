# libgit4j

libgit4j is a Java 25 library for git repositories, SHA-1 and SHA-256 alike. It calls
[libgit2](https://libgit2.org) 2.x through the Foreign Function & Memory API, with no JNI, and ships libgit2 for every
supported platform inside one jar, so no system git or libgit2 is needed. `Git` runs git's everyday commands on one
repository; under it, `Repository` is the whole of libgit2 with an API modelled on
[git2-rs](https://github.com/rust-lang/git2-rs).

## Maven coordinates

```xml
<dependency>
  <groupId>com.marvinformatics.libgit4j</groupId>
  <artifactId>libgit4j-api</artifactId>
  <version>0.3.0</version>
</dependency>
```

`libgit4j-api` is the only dependency to add; it brings `libgit4j-libgit2`, the native libraries. Run with
`--enable-native-access=ALL-UNNAMED` on the class path, or name the two modules on the module path; see
[Getting started](https://marvinformatics.github.io/libgit4j/introduction.html#getting-started).

## Quick start

```java
GitBuilder me = Git.local().withCredentials("x-access-token", token);

Path hello = Path.of("hello");
try (Git git = me.clone("https://github.com/octo/hello.git", hello)) {
  Files.writeString(hello.resolve("README.md"), "# Hello\n");
  git.addAll();
  CommitResult commit = git.commit("Add README");
  System.out.println(commit);
  git.push();
}
```

`Git.local()` is git as this machine runs it: the identity from its config, and its credential helpers when no
credentials are given. `Git.builder()` starts from nothing but the repository's config. Every command returns a result
that prints as the git command line and its output, such as `$ git commit -m 'Add README'`. SSH remotes use the
ssh-agent, `~/.ssh/id_ed25519` or `~/.ssh/id_ecdsa`, and check `~/.ssh/known_hosts`.

## Platforms

One jar carries libgit2 for eight platforms: Linux with glibc and with musl (Alpine), macOS and Windows, each on x86_64
and aarch64. The library for the running OS, C library and architecture is picked and extracted on first use. Every platform builds and passes the
integration tests on its own runner before a release.

## Documentation

- [Introduction](https://marvinformatics.github.io/libgit4j/introduction.html): getting started and the design
- [Examples](https://marvinformatics.github.io/libgit4j/examples.html): every `Git` command, each one a tested example
- [Going deeper](https://marvinformatics.github.io/libgit4j/advanced.html): the `Repository` API, its handles and limits
- [Coming from JGit](https://marvinformatics.github.io/libgit4j/coming-from-jgit.html): JGit calls and their
  libgit4j equivalents
- [API reference](https://marvinformatics.github.io/libgit4j/api/): the Javadoc of `main`; each release's is on Maven
  Central as `libgit4j-api-<version>-javadoc.jar`

## Why

GitHub serves SHA-256 repositories, in
[public preview since 2026-12-03](https://github.blog/changelog/2026-12-03-sha-256-git-repositories-are-now-in-public-preview/),
and JGit cannot read them: as of JGit 8.0.0 its `ObjectId` is still fixed at 20 bytes
([eclipse-jgit/jgit#73](https://github.com/eclipse-jgit/jgit/issues/73)). libgit2 2.x supports SHA-256, and libgit4j
brings it to Java.

## License

Apache License 2.0. `libgit4j-libgit2` includes the licenses of libgit2, OpenSSL and libssh2, which it bundles on every
platform.
