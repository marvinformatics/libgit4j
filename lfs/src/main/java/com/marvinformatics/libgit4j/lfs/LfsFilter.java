package com.marvinformatics.libgit4j.lfs;

import com.marvinformatics.libgit4j.Filter;
import com.marvinformatics.libgit4j.FilterSource;
import com.marvinformatics.libgit4j.Repository;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.SequenceInputStream;
import java.nio.file.Files;
import java.util.Optional;

/**
 * The {@code lfs} filter: clean stores the content in the local store and stages its pointer; smudge
 * writes the content of a pointer, downloading it through the batch API when the store lacks it.
 * Content that is already a pointer passes clean unchanged, and content that is not one passes smudge
 * unchanged, as git-lfs does.
 */
final class LfsFilter implements Filter {

  @Override
  public void clean(FilterSource source, InputStream in, OutputStream out) throws IOException {
    byte[] head = in.readNBytes(Pointer.MAX_SIZE);
    if (Pointer.parse(head).isPresent()) {
      out.write(head);
      return;
    }
    Pointer pointer =
        new LocalStore(source.gitDir()).insert(new SequenceInputStream(new ByteArrayInputStream(head), in));
    out.write(pointer.toBytes());
  }

  @Override
  public void smudge(FilterSource source, InputStream in, OutputStream out) throws IOException {
    byte[] head = in.readNBytes(Pointer.MAX_SIZE);
    Optional<Pointer> pointer = Pointer.parse(head);
    if (pointer.isEmpty()) {
      out.write(head);
      in.transferTo(out);
      return;
    }
    LocalStore store = new LocalStore(source.gitDir());
    if (!store.contains(pointer.get())) {
      download(source, pointer.get(), store);
    }
    Files.copy(store.path(pointer.get().oid()), out);
  }

  private static void download(FilterSource source, Pointer pointer, LocalStore store) throws IOException {
    String endpoint;
    try (Repository repository = Repository.open(source.gitDir())) {
      Optional<String> remote = Optional.of(Endpoint.DEFAULT_REMOTE);
      endpoint =
          Endpoint.resolve(repository, remote, Endpoint.remoteUrl(repository, Endpoint.DEFAULT_REMOTE).orElse(null));
    }
    new LfsClient(endpoint, source::credentialsFor).download(pointer, store);
  }
}
