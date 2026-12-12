package com.marvinformatics.libgit4j;

import com.marvinformatics.libgit4j.Archiver.ChunkConsumer;
import com.marvinformatics.libgit4j.Archiver.Entry;
import com.marvinformatics.libgit4j.Archiver.Kind;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.zip.CRC32;
import java.util.zip.Deflater;

/**
 * The zip of {@code git archive --format=zip}: files deflated only where that saves space, local
 * DOS times plus an extended timestamp, Unix modes for executables and symlinks, and the commit id
 * as the archive comment. Like git, a streamed blob is always deflated and followed by a data
 * descriptor, and ZIP64 fields and end records appear only where a size, an offset or the entry
 * count outgrows the classic ones.
 */
final class ZipArchiveWriter implements Archiver.ArchiveWriter {

  private static final int VERSION_NEEDED = 10;
  private static final int ZIP64_VERSION_NEEDED = 45;
  private static final int UNIX_VERSION_MADE_BY = 0x0317;
  private static final int STREAMED = 1 << 3;
  private static final int UTF8_NAMES = 1 << 11;
  private static final int STORED = 0;
  private static final int DEFLATED = 8;
  private static final int BINARY_CHECK_LENGTH = 8000;
  private static final int TIMESTAMP_SIZE = 9;
  private static final int ZIP64_EXTRA_SIZE = 20;
  private static final long MAX_16 = 0xffff;
  private static final long MAX_32 = 0xffffffffL;

  private record LocalHeader(int method, long crc, long compressedSize, int versionNeeded) {}

  private final OutputStream out;
  private final int unixTime;
  private final int dosTime;
  private final int dosDate;
  private final Oid commit;
  private final ByteArrayOutputStream centralDirectory = new ByteArrayOutputStream();
  private int maxVersionMadeBy;
  private long entries;
  private long written;

  ZipArchiveWriter(OutputStream out, Instant time, Oid commit) {
    this.out = out;
    this.commit = commit;
    this.unixTime = (int) time.getEpochSecond();
    LocalDateTime local = LocalDateTime.ofInstant(time, ZoneId.systemDefault());
    this.dosTime = local.getHour() << 11 | local.getMinute() << 5 | local.getSecond() / 2;
    this.dosDate = (local.getYear() - 1980) << 9 | local.getMonthValue() << 5 | local.getDayOfMonth();
  }

  @Override
  public void write(Entry entry, MemorySegment content, boolean streamed) throws IOException {
    byte[] name = entry.path().getBytes(StandardCharsets.UTF_8);
    boolean regular = entry.kind() == Kind.FILE || entry.kind() == Kind.EXECUTABLE;
    int flags = (name.length == entry.path().length() ? 0 : UTF8_NAMES) | (streamed ? STREAMED : 0);
    int unixMode =
        switch (entry.kind()) {
          case EXECUTABLE -> 0100755;
          case SYMLINK -> 0120777;
          default -> 0;
        };
    int versionMadeBy = unixMode == 0 ? 0 : UNIX_VERSION_MADE_BY;
    maxVersionMadeBy = Math.max(maxVersionMadeBy, versionMadeBy);
    long externalAttributes = unixMode != 0 ? (long) unixMode << 16 : entry.kind() == Kind.DIRECTORY ? 0x10 : 0;
    int internalAttributes = entry.kind() == Kind.DIRECTORY || isBinary(content) ? 0 : 1;
    long size = content.byteSize();
    long offset = written;

    LocalHeader local =
        streamed ? writeStreamed(name, flags, content, regular) : writeBuffered(name, flags, content, regular);

    ByteBuffer zip64 = buffer(24);
    if (local.compressedSize() > MAX_32 || size > MAX_32 || offset > MAX_32) {
      if (size >= MAX_32) {
        zip64.putLong(size);
      }
      if (local.compressedSize() >= MAX_32) {
        zip64.putLong(local.compressedSize());
      }
      if (offset >= MAX_32) {
        zip64.putLong(offset);
      }
    }
    int zip64Length = zip64.position();
    int extraLength = TIMESTAMP_SIZE + (zip64Length > 0 ? 4 + zip64Length : 0);
    ByteBuffer central = buffer(46);
    central.putInt(0x02014b50).putShort((short) versionMadeBy).putShort((short) local.versionNeeded());
    central.putShort((short) flags).putShort((short) local.method()).putShort((short) dosTime);
    central.putShort((short) dosDate).putInt((int) local.crc()).putInt(clamp32(local.compressedSize()));
    central.putInt(clamp32(size)).putShort((short) name.length).putShort((short) extraLength).putShort((short) 0);
    central.putShort((short) 0).putShort((short) internalAttributes).putInt((int) externalAttributes);
    central.putInt(clamp32(offset));
    centralDirectory.writeBytes(central.array());
    centralDirectory.writeBytes(name);
    centralDirectory.writeBytes(extendedTimestamp());
    if (zip64Length > 0) {
      centralDirectory.writeBytes(buffer(4).putShort((short) 1).putShort((short) zip64Length).array());
      centralDirectory.write(zip64.array(), 0, zip64Length);
    }
    entries++;
  }

  @Override
  public void finish() throws IOException {
    long centralDirectoryOffset = written;
    byte[] directory = centralDirectory.toByteArray();
    emit(directory);
    if (entries > MAX_16 || centralDirectoryOffset > MAX_32) {
      ByteBuffer zip64End = buffer(56);
      zip64End.putInt(0x06064b50).putLong(44).putShort((short) maxVersionMadeBy);
      zip64End.putShort((short) ZIP64_VERSION_NEEDED).putInt(0).putInt(0).putLong(entries).putLong(entries);
      zip64End.putLong(directory.length).putLong(centralDirectoryOffset);
      ByteBuffer locator = buffer(20);
      locator.putInt(0x07064b50).putInt(0).putLong(centralDirectoryOffset + directory.length).putInt(1);
      emit(zip64End.array());
      emit(locator.array());
    }
    byte[] comment = commit == null ? new byte[0] : commit.toString().getBytes(StandardCharsets.US_ASCII);
    short entryCount = (short) Math.min(entries, MAX_16);
    ByteBuffer end = buffer(22);
    end.putInt(0x06054b50).putShort((short) 0).putShort((short) 0).putShort(entryCount).putShort(entryCount);
    end.putInt(directory.length).putInt(clamp32(centralDirectoryOffset)).putShort((short) comment.length);
    emit(end.array());
    emit(comment);
    out.flush();
  }

  private LocalHeader writeBuffered(byte[] name, int flags, MemorySegment content, boolean regular) throws IOException {
    long size = content.byteSize();
    long crc = crc(content);
    ByteArrayOutputStream deflated = new ByteArrayOutputStream();
    if (regular && size > 0) {
      deflate(content, (chunk, length) -> deflated.write(chunk, 0, length));
    }
    boolean deflate = deflated.size() > 0 && deflated.size() < size;
    long compressedSize = deflate ? deflated.size() : size;
    boolean zip64 = size > MAX_32 || compressedSize > MAX_32;
    writeLocalHeader(name, flags, deflate ? DEFLATED : STORED, zip64, crc, compressedSize, size);
    if (deflate) {
      emit(deflated.toByteArray());
    } else {
      Archiver.forEachChunk(content, this::emit);
    }
    int versionNeeded = zip64 ? ZIP64_VERSION_NEEDED : VERSION_NEEDED;
    return new LocalHeader(deflate ? DEFLATED : STORED, crc, compressedSize, versionNeeded);
  }

  private LocalHeader writeStreamed(byte[] name, int flags, MemorySegment content, boolean regular) throws IOException {
    long size = content.byteSize();
    int method = regular && size > 0 ? DEFLATED : STORED;
    boolean zip64 = size > Integer.MAX_VALUE;
    writeLocalHeader(name, flags, method, zip64, 0, method == STORED ? size : 0, size);
    long compressedSize = size;
    if (method == DEFLATED) {
      compressedSize = deflate(content, this::emit);
    } else {
      Archiver.forEachChunk(content, this::emit);
    }
    long crc = crc(content);
    if (size >= MAX_32 || compressedSize >= MAX_32) {
      emit(buffer(24).putInt(0x08074b50).putInt((int) crc).putLong(compressedSize).putLong(size).array());
    } else {
      emit(buffer(16).putInt(0x08074b50).putInt((int) crc).putInt((int) compressedSize).putInt((int) size).array());
    }
    return new LocalHeader(method, crc, compressedSize, zip64 ? ZIP64_VERSION_NEEDED : VERSION_NEEDED);
  }

  private void writeLocalHeader(
      byte[] name, int flags, int method, boolean zip64, long crc, long compressedSize, long size)
      throws IOException {
    ByteBuffer local = buffer(30);
    local.putInt(0x04034b50).putShort((short) (zip64 ? ZIP64_VERSION_NEEDED : VERSION_NEEDED));
    local.putShort((short) flags).putShort((short) method).putShort((short) dosTime).putShort((short) dosDate);
    local.putInt((int) crc).putInt((int) (zip64 ? MAX_32 : compressedSize)).putInt((int) (zip64 ? MAX_32 : size));
    local.putShort((short) name.length).putShort((short) (TIMESTAMP_SIZE + (zip64 ? ZIP64_EXTRA_SIZE : 0)));
    emit(local.array());
    emit(name);
    emit(extendedTimestamp());
    if (zip64) {
      ByteBuffer extra = buffer(ZIP64_EXTRA_SIZE).putShort((short) 1).putShort((short) 16);
      emit(extra.putLong(size).putLong(compressedSize).array());
    }
  }

  private byte[] extendedTimestamp() {
    return buffer(TIMESTAMP_SIZE).putShort((short) 0x5455).putShort((short) 5).put((byte) 1).putInt(unixTime).array();
  }

  private static long crc(MemorySegment content) throws IOException {
    CRC32 crc = new CRC32();
    Archiver.forEachChunk(content, (chunk, length) -> crc.update(chunk, 0, length));
    return crc.getValue();
  }

  private static long deflate(MemorySegment content, ChunkConsumer sink) throws IOException {
    Deflater deflater = new Deflater(Deflater.DEFAULT_COMPRESSION, true);
    try {
      byte[] deflated = new byte[8192];
      Archiver.forEachChunk(
          content,
          (chunk, length) -> {
            deflater.setInput(chunk, 0, length);
            while (!deflater.needsInput()) {
              sink.accept(deflated, deflater.deflate(deflated));
            }
          });
      deflater.finish();
      while (!deflater.finished()) {
        sink.accept(deflated, deflater.deflate(deflated));
      }
      return deflater.getBytesWritten();
    } finally {
      deflater.end();
    }
  }

  private static boolean isBinary(MemorySegment content) {
    for (long i = 0; i < Math.min(content.byteSize(), BINARY_CHECK_LENGTH); i++) {
      if (content.get(ValueLayout.JAVA_BYTE, i) == 0) {
        return true;
      }
    }
    return false;
  }

  private static int clamp32(long value) {
    return (int) Math.min(value, MAX_32);
  }

  private static ByteBuffer buffer(int size) {
    return ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN);
  }

  private void emit(byte[] bytes) throws IOException {
    emit(bytes, bytes.length);
  }

  private void emit(byte[] bytes, int length) throws IOException {
    out.write(bytes, 0, length);
    written += length;
  }
}
