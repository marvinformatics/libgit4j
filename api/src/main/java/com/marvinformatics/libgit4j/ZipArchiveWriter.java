package com.marvinformatics.libgit4j;

import com.marvinformatics.libgit4j.Archiver.Entry;
import com.marvinformatics.libgit4j.Archiver.Kind;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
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
 * as the archive comment.
 */
final class ZipArchiveWriter implements Archiver.ArchiveWriter {

  private static final int VERSION_NEEDED = 10;
  private static final int UNIX_VERSION_MADE_BY = 0x0317;
  private static final int UTF8_NAMES = 1 << 11;
  private static final int STORED = 0;
  private static final int DEFLATED = 8;
  private static final int BINARY_CHECK_LENGTH = 8000;

  private final OutputStream out;
  private final int unixTime;
  private final int dosTime;
  private final int dosDate;
  private final Oid commit;
  private final ByteArrayOutputStream centralDirectory = new ByteArrayOutputStream();
  private int entries;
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
  public void write(Entry entry) throws IOException {
    byte[] name = entry.path().getBytes(StandardCharsets.UTF_8);
    byte[] content = entry.kind() == Kind.DIRECTORY ? new byte[0] : entry.content();
    CRC32 crc = new CRC32();
    crc.update(content);
    byte[] data = content;
    int method = STORED;
    if (entry.kind() == Kind.FILE || entry.kind() == Kind.EXECUTABLE) {
      byte[] deflated = deflate(content);
      if (deflated.length < content.length) {
        data = deflated;
        method = DEFLATED;
      }
    }
    int flags = name.length == entry.path().length() ? 0 : UTF8_NAMES;
    int unixMode =
        switch (entry.kind()) {
          case EXECUTABLE -> 0100755;
          case SYMLINK -> 0120777;
          default -> 0;
        };
    int versionMadeBy = unixMode == 0 ? 0 : UNIX_VERSION_MADE_BY;
    long externalAttributes = unixMode != 0 ? (long) unixMode << 16 : entry.kind() == Kind.DIRECTORY ? 0x10 : 0;
    int internalAttributes = entry.kind() == Kind.DIRECTORY || isBinary(content) ? 0 : 1;
    byte[] extra = extendedTimestamp();
    long offset = written;

    ByteBuffer local = buffer(30);
    local.putInt(0x04034b50).putShort((short) VERSION_NEEDED).putShort((short) flags).putShort((short) method);
    local.putShort((short) dosTime).putShort((short) dosDate).putInt((int) crc.getValue());
    local.putInt(data.length).putInt(content.length).putShort((short) name.length).putShort((short) extra.length);
    emit(local.array());
    emit(name);
    emit(extra);
    emit(data);

    ByteBuffer central = buffer(46);
    central.putInt(0x02014b50).putShort((short) versionMadeBy).putShort((short) VERSION_NEEDED);
    central.putShort((short) flags).putShort((short) method).putShort((short) dosTime).putShort((short) dosDate);
    central.putInt((int) crc.getValue()).putInt(data.length).putInt(content.length);
    central.putShort((short) name.length).putShort((short) extra.length).putShort((short) 0).putShort((short) 0);
    central.putShort((short) internalAttributes).putInt((int) externalAttributes).putInt(requireZip32(offset));
    centralDirectory.writeBytes(central.array());
    centralDirectory.writeBytes(name);
    centralDirectory.writeBytes(extra);
    entries++;
  }

  @Override
  public void finish() throws IOException {
    if (entries > 0xffff) {
      throw tooLarge();
    }
    long centralDirectoryOffset = written;
    emit(centralDirectory.toByteArray());
    byte[] comment = commit == null ? new byte[0] : commit.toString().getBytes(StandardCharsets.US_ASCII);
    ByteBuffer end = buffer(22);
    end.putInt(0x06054b50).putShort((short) 0).putShort((short) 0).putShort((short) entries).putShort((short) entries);
    end.putInt(centralDirectory.size()).putInt(requireZip32(centralDirectoryOffset)).putShort((short) comment.length);
    emit(end.array());
    emit(comment);
    out.flush();
  }

  private byte[] extendedTimestamp() {
    return buffer(9).putShort((short) 0x5455).putShort((short) 5).put((byte) 1).putInt(unixTime).array();
  }

  private static byte[] deflate(byte[] content) {
    Deflater deflater = new Deflater(Deflater.DEFAULT_COMPRESSION, true);
    try {
      deflater.setInput(content);
      deflater.finish();
      ByteArrayOutputStream deflated = new ByteArrayOutputStream();
      byte[] chunk = new byte[8192];
      while (!deflater.finished()) {
        deflated.write(chunk, 0, deflater.deflate(chunk));
      }
      return deflated.toByteArray();
    } finally {
      deflater.end();
    }
  }

  private static boolean isBinary(byte[] content) {
    for (int i = 0; i < Math.min(content.length, BINARY_CHECK_LENGTH); i++) {
      if (content[i] == 0) {
        return true;
      }
    }
    return false;
  }

  private static int requireZip32(long value) {
    if (value > 0xffffffffL) {
      throw tooLarge();
    }
    return (int) value;
  }

  private static GitException tooLarge() {
    return new GitException(
        ErrorCode.NOT_SUPPORTED,
        ErrorClass.INVALID,
        "the archive needs ZIP64, past 65535 entries or 4 GiB, which libgit4j does not write",
        false);
  }

  private static ByteBuffer buffer(int size) {
    return ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN);
  }

  private void emit(byte[] bytes) throws IOException {
    out.write(bytes);
    written += bytes.length;
  }
}
