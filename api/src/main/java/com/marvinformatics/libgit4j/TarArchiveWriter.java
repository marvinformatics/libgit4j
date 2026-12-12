package com.marvinformatics.libgit4j;

import com.marvinformatics.libgit4j.Archiver.Entry;
import com.marvinformatics.libgit4j.Archiver.Kind;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Arrays;

/**
 * The tar of {@code git archive --format=tar}: ustar headers owned by {@code root}, modes masked
 * with git's default {@code tar.umask} of {@code 0002}, pax headers for long names, sizes past 8 GiB
 * and the commit id, and 10240-byte records.
 */
final class TarArchiveWriter implements Archiver.ArchiveWriter {

  private static final int BLOCK = 512;
  private static final int RECORD = 20 * BLOCK;
  private static final int NAME_SIZE = 100;
  private static final int PREFIX_SIZE = 155;
  private static final long USTAR_MAX_SIZE = 077777777777L;

  private final OutputStream out;
  private final long mtime;
  private long written;

  TarArchiveWriter(OutputStream out, Instant time, Oid commit) throws IOException {
    this.out = out;
    this.mtime = time.getEpochSecond();
    if (commit != null) {
      byte[] comment = paxRecord("comment", ascii(commit.toString()));
      writeHeaderAndContent(header(ascii("pax_global_header"), 0666, comment.length, 'g'), comment);
    }
  }

  @Override
  public void write(Entry entry, MemorySegment content, boolean streamed) throws IOException {
    byte[] path = entry.path().getBytes(StandardCharsets.UTF_8);
    ByteArrayOutputStream pax = new ByteArrayOutputStream();
    byte[] name = path;
    byte[] prefix = new byte[0];
    if (path.length > NAME_SIZE) {
      int prefixLength = prefixLength(path);
      int rest = path.length - prefixLength - 1;
      if (prefixLength > 0 && rest <= NAME_SIZE) {
        prefix = Arrays.copyOfRange(path, 0, prefixLength);
        name = Arrays.copyOfRange(path, prefixLength + 1, path.length);
      } else {
        name = ascii(entry.id() + ".data");
        pax.writeBytes(paxRecord("path", path));
      }
    }
    byte[] linkName = new byte[0];
    if (entry.kind() == Kind.SYMLINK) {
      linkName = content.toArray(ValueLayout.JAVA_BYTE);
      if (linkName.length > NAME_SIZE) {
        pax.writeBytes(paxRecord("linkpath", linkName));
        linkName = ascii("see " + entry.id() + ".paxheader");
      }
    }
    long size = entry.kind() == Kind.SYMLINK ? 0 : content.byteSize();
    long sizeInHeader = size;
    if (size > USTAR_MAX_SIZE) {
      sizeInHeader = 0;
      pax.writeBytes(paxRecord("size", ascii(Long.toString(size))));
    }
    if (pax.size() > 0) {
      byte[] records = pax.toByteArray();
      writeHeaderAndContent(header(ascii(entry.id() + ".paxheader"), 0666, records.length, 'x'), records);
    }
    int mode =
        switch (entry.kind()) {
          case DIRECTORY, EXECUTABLE -> 0775;
          case SYMLINK -> 0777;
          case FILE -> 0664;
        };
    char type =
        switch (entry.kind()) {
          case DIRECTORY -> '5';
          case SYMLINK -> '2';
          case FILE, EXECUTABLE -> '0';
        };
    writePadded(header(name, prefix, mode, sizeInHeader, type, linkName));
    if (entry.kind() != Kind.SYMLINK) {
      Archiver.forEachChunk(content, (chunk, length) -> out.write(chunk, 0, length));
      pad(size);
    }
  }

  @Override
  public void finish() throws IOException {
    writePadded(new byte[2 * BLOCK]);
    long tail = (RECORD - written % RECORD) % RECORD;
    out.write(new byte[(int) tail]);
    out.flush();
  }

  private static int prefixLength(byte[] path) {
    int i = path.length;
    if (i > 1 && path[i - 1] == '/') {
      i--;
    }
    if (i > PREFIX_SIZE) {
      i = PREFIX_SIZE;
    }
    do {
      i--;
    } while (i > 0 && path[i] != '/');
    return i;
  }

  private byte[] header(byte[] name, int mode, long size, char type) {
    return header(name, new byte[0], mode, size, type, new byte[0]);
  }

  private byte[] header(byte[] name, byte[] prefix, int mode, long size, char type, byte[] linkName) {
    byte[] header = new byte[BLOCK];
    System.arraycopy(name, 0, header, 0, name.length);
    octal(header, 100, 8, mode);
    octal(header, 108, 8, 0);
    octal(header, 116, 8, 0);
    octal(header, 124, 12, size);
    octal(header, 136, 12, mtime);
    header[156] = (byte) type;
    System.arraycopy(linkName, 0, header, 157, linkName.length);
    System.arraycopy(ascii("ustar\u000000"), 0, header, 257, 8);
    System.arraycopy(ascii("root"), 0, header, 265, 4);
    System.arraycopy(ascii("root"), 0, header, 297, 4);
    octal(header, 329, 8, 0);
    octal(header, 337, 8, 0);
    System.arraycopy(prefix, 0, header, 345, prefix.length);
    Arrays.fill(header, 148, 156, (byte) ' ');
    long checksum = 0;
    for (byte b : header) {
      checksum += b & 0xff;
    }
    octal(header, 148, 8, checksum);
    return header;
  }

  private static void octal(byte[] header, int offset, int length, long value) {
    byte[] digits = ascii(String.format("%0" + (length - 1) + "o", value));
    System.arraycopy(digits, 0, header, offset, length - 1);
    header[offset + length - 1] = 0;
  }

  private static byte[] paxRecord(String keyword, byte[] value) {
    int length = keyword.length() + value.length + 4;
    for (int power = 1; length / 10 >= power; power *= 10) {
      length++;
    }
    ByteArrayOutputStream record = new ByteArrayOutputStream();
    record.writeBytes(ascii(length + " " + keyword + "="));
    record.writeBytes(value);
    record.write('\n');
    return record.toByteArray();
  }

  private void writeHeaderAndContent(byte[] header, byte[] content) throws IOException {
    writePadded(header);
    writePadded(content);
  }

  private void writePadded(byte[] bytes) throws IOException {
    out.write(bytes);
    pad(bytes.length);
  }

  private void pad(long length) throws IOException {
    int padding = (int) ((BLOCK - length % BLOCK) % BLOCK);
    out.write(new byte[padding]);
    written += length + padding;
  }

  private static byte[] ascii(String text) {
    return text.getBytes(StandardCharsets.US_ASCII);
  }
}
