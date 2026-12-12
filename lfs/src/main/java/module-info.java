/**
 * Git LFS for libgit4j. With this module on the class path or module path, files whose gitattributes
 * say {@code filter=lfs} are stored as LFS pointers on add, replaced by their content on checkout,
 * and uploaded before a push sends its references.
 */
module com.marvinformatics.libgit4j.lfs {
  requires com.marvinformatics.libgit4j;
  requires feign.core;
  requires feign.java11;
  requires feign.gson;
  requires com.google.gson;
  requires java.net.http;

  exports com.marvinformatics.libgit4j.lfs;

  opens com.marvinformatics.libgit4j.lfs to
      com.google.gson,
      feign.core;

  provides com.marvinformatics.libgit4j.Extension with
      com.marvinformatics.libgit4j.lfs.Lfs;
}
