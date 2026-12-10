# libgit4j-libgit2

This artifact holds libgit2 for every supported platform and the jextract bindings generated for
each OS family. It is internal to libgit4j: its packages are exported only to the
`com.marvinformatics.libgit4j` module, so it has no public Javadoc. Use the libgit4j API instead.

libgit2 is built from the `libgit2/libgit2` submodule of https://github.com/marvinformatics/libgit4j
at the tag named by this artifact's version; its license is in each platform directory's `COPYING`.
The Linux libraries link OpenSSL statically; its license is in their `OPENSSL-LICENSE.txt`.
