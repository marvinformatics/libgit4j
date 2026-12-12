package com.marvinformatics.libgit4j.internal.ffi;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Set;
import java.util.TreeSet;

/** Reads the names a shared library exports from its ELF, Mach-O or PE export table. */
final class ExportedSymbols {

  private static final int ELF_MAGIC = 0x464c457f;
  private static final int MACH_O_64_MAGIC = 0xfeedfacf;
  private static final short PE_MAGIC = 0x5a4d;
  private static final int SHT_DYNSYM = 11;
  private static final int STB_GLOBAL = 1;
  private static final int STB_WEAK = 2;
  private static final int LC_SYMTAB = 0x2;
  private static final int N_STAB = 0xe0;
  private static final int N_PEXT = 0x10;
  private static final int N_TYPE = 0x0e;
  private static final int N_SECT = 0x0e;
  private static final int N_EXT = 0x01;

  private ExportedSymbols() {}

  static Set<String> of(Path library) {
    ByteBuffer file = map(library);
    if (file.getInt(0) == ELF_MAGIC) {
      return elf(file);
    }
    if (file.getInt(0) == MACH_O_64_MAGIC) {
      return machO(file);
    }
    if (file.getShort(0) == PE_MAGIC) {
      return pe(file);
    }
    throw new IllegalArgumentException(library + " is not a 64-bit ELF, Mach-O or PE library");
  }

  private static Set<String> elf(ByteBuffer file) {
    long sectionHeaders = file.getLong(0x28);
    int sectionHeaderSize = Short.toUnsignedInt(file.getShort(0x3a));
    int sections = Short.toUnsignedInt(file.getShort(0x3c));
    Set<String> names = new TreeSet<>();
    for (int i = 0; i < sections; i++) {
      int section = Math.toIntExact(sectionHeaders + (long) i * sectionHeaderSize);
      if (file.getInt(section + 4) != SHT_DYNSYM) {
        continue;
      }
      int symbols = Math.toIntExact(file.getLong(section + 0x18));
      long size = file.getLong(section + 0x20);
      int entrySize = Math.toIntExact(file.getLong(section + 0x38));
      int stringSection = Math.toIntExact(sectionHeaders + (long) file.getInt(section + 0x28) * sectionHeaderSize);
      int strings = Math.toIntExact(file.getLong(stringSection + 0x18));
      for (int symbol = symbols; symbol < symbols + size; symbol += entrySize) {
        int binding = Byte.toUnsignedInt(file.get(symbol + 4)) >> 4;
        boolean defined = file.getShort(symbol + 6) != 0;
        if (defined && (binding == STB_GLOBAL || binding == STB_WEAK)) {
          names.add(string(file, strings + file.getInt(symbol)));
        }
      }
    }
    return names;
  }

  private static Set<String> machO(ByteBuffer file) {
    int commands = file.getInt(16);
    int command = 32;
    Set<String> names = new TreeSet<>();
    for (int i = 0; i < commands; i++) {
      if (file.getInt(command) == LC_SYMTAB) {
        int symbols = file.getInt(command + 8);
        int count = file.getInt(command + 12);
        int strings = file.getInt(command + 16);
        for (int symbol = symbols; symbol < symbols + count * 16; symbol += 16) {
          int type = Byte.toUnsignedInt(file.get(symbol + 4));
          boolean exported = (type & N_STAB) == 0 && (type & N_PEXT) == 0 && (type & N_EXT) != 0;
          if (exported && (type & N_TYPE) == N_SECT) {
            String name = string(file, strings + file.getInt(symbol));
            names.add(name.startsWith("_") ? name.substring(1) : name);
          }
        }
      }
      command += file.getInt(command + 4);
    }
    return names;
  }

  private static Set<String> pe(ByteBuffer file) {
    int pe = file.getInt(0x3c);
    int sections = Short.toUnsignedInt(file.getShort(pe + 6));
    int optionalHeader = pe + 24;
    int sectionTable = optionalHeader + Short.toUnsignedInt(file.getShort(pe + 20));
    int exportDirectory = offset(file, sectionTable, sections, file.getInt(optionalHeader + 112));
    int count = file.getInt(exportDirectory + 24);
    int nameRvas = offset(file, sectionTable, sections, file.getInt(exportDirectory + 32));
    Set<String> names = new TreeSet<>();
    for (int i = 0; i < count; i++) {
      names.add(string(file, offset(file, sectionTable, sections, file.getInt(nameRvas + i * 4))));
    }
    return names;
  }

  private static int offset(ByteBuffer file, int sectionTable, int sections, int rva) {
    for (int i = 0; i < sections; i++) {
      int section = sectionTable + i * 40;
      int virtualAddress = file.getInt(section + 12);
      int size = Math.max(file.getInt(section + 8), file.getInt(section + 16));
      if (rva >= virtualAddress && rva < virtualAddress + size) {
        return rva - virtualAddress + file.getInt(section + 20);
      }
    }
    throw new IllegalArgumentException("RVA 0x" + Integer.toHexString(rva) + " is in no section");
  }

  private static String string(ByteBuffer file, int offset) {
    int end = offset;
    while (file.get(end) != 0) {
      end++;
    }
    byte[] bytes = new byte[end - offset];
    file.get(offset, bytes);
    return new String(bytes, StandardCharsets.US_ASCII);
  }

  private static ByteBuffer map(Path library) {
    try (FileChannel channel = FileChannel.open(library, StandardOpenOption.READ)) {
      return channel.map(FileChannel.MapMode.READ_ONLY, 0, channel.size()).order(ByteOrder.LITTLE_ENDIAN);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }
}
