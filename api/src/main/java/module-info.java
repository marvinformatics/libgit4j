/**
 * libgit4j: Java bindings for libgit2 with an API modelled on git2-rs. Start with {@code Repository}
 * or {@code CloneBuilder}.
 */
module com.marvinformatics.libgit4j {
  requires com.marvinformatics.libgit4j.libgit2;

  exports com.marvinformatics.libgit4j;

  uses com.marvinformatics.libgit4j.Extension;
}
