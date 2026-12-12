package net.pistonmaster.stackanvil.replay;

import java.io.*;
import java.nio.file.*;
import java.util.*;

/** Decrypted packet payloads. Authentication packets never enter this journal. */
public final class PacketJournal implements AutoCloseable {
    public static final int MAGIC = 0x53425231;
    public static final int MAX_PACKET_BYTES = 32 * 1024 * 1024;
    public static final long MAX_JOURNAL_BYTES = 512L * 1024 * 1024;
    private static final int MAX_JOURNAL_ENTRIES = 3_000_000;
    private final DataOutputStream output;
    private final long start = System.nanoTime();
    private final int maxEntries;
    private long written = 8;
    private int entries;

    public record Entry(boolean clientbound, long nanos, byte[] payload) {
        public int id() { return packetId(payload); }
    }

    /** The {@link System#nanoTime()} origin of entry times. */
    public long startNanos() { return start; }

    public PacketJournal(Path file, int protocol) throws IOException {
        this(file, protocol, MAX_JOURNAL_ENTRIES);
    }

    PacketJournal(Path file, int protocol, int maxEntries) throws IOException {
        if (maxEntries < 0) throw new IllegalArgumentException("Journal entry ceiling must not be negative");
        this.maxEntries = maxEntries;
        output = new DataOutputStream(new BufferedOutputStream(PrivateFiles.newOutputStream(file)));
        output.writeInt(MAGIC);
        output.writeInt(protocol);
        output.flush();
    }

    public static boolean recordable(boolean clientbound, int id) {
        return clientbound ? id != 3 && id != 143 : id != 1 && id != 4 && id != 193 && id != 94;
    }

    public synchronized void append(boolean clientbound, byte[] payload) throws IOException {
        if (!recordable(clientbound, packetId(payload))) return;
        if (entries >= maxEntries) throw new IOException("Packet recording exceeded its entry limit");
        if (payload.length > MAX_PACKET_BYTES || written + 13L + payload.length > MAX_JOURNAL_BYTES) {
            throw new IOException("Packet recording exceeded its size limit");
        }
        output.writeBoolean(clientbound);
        output.writeLong(System.nanoTime() - start);
        output.writeInt(payload.length);
        output.write(payload);
        output.flush();
        written += 13L + payload.length;
        entries++;
    }

    public static List<Entry> read(Path file, int protocol) throws IOException {
        if (Files.size(file) > MAX_JOURNAL_BYTES) throw new IOException("Packet journal exceeded its size limit");
        try (var input = new DataInputStream(new BufferedInputStream(Files.newInputStream(file)))) {
            if (input.readInt() != MAGIC || input.readInt() != protocol) throw new IOException("Incompatible packet journal");
            List<Entry> entries = new ArrayList<>();
            long previous = -1;
            for (;;) {
                int direction = input.read();
                if (direction == -1) return entries;
                long nanos = input.readLong();
                int length = input.readInt();
                if (direction > 1 || nanos < previous || length < 1 || length > MAX_PACKET_BYTES || entries.size() >= MAX_JOURNAL_ENTRIES) {
                    throw new IOException("Invalid packet journal entry");
                }
                byte[] payload = input.readNBytes(length);
                if (payload.length != length) throw new EOFException("Truncated packet journal");
                int id = packetId(payload);
                if (!recordable(direction == 1, id)) throw new IOException("Authentication packet in journal");
                entries.add(new Entry(direction == 1, nanos, payload));
                previous = nanos;
            }
        }
    }

    public static int packetId(byte[] payload) {
        long header = 0;
        for (int i = 0; i < Math.min(5, payload.length); i++) {
            int part = Byte.toUnsignedInt(payload[i]);
            header |= (long) (part & 127) << (i * 7);
            if ((part & 128) == 0) {
                // The next four bits identify sender and recipient subclients.
                if (header <= 0x3FFF) return (int) header & 0x3FF;
                break;
            }
        }
        throw new IllegalArgumentException("Invalid Bedrock packet ID");
    }

    @Override public synchronized void close() throws IOException { output.close(); }
}
