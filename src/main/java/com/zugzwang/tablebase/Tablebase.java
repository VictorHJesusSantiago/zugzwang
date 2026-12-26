package com.zugzwang.tablebase;

import com.zugzwang.core.Game;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * A solved endgame: the exact result of every position in a domain, and how long it takes.
 *
 * <p>Values are relative to the side to move, like everything else in this engine. Distance
 * is distance to mate in plies -- not to the capture, not to the conversion, to the end -- so
 * a position marked {@code WIN} at distance 31 is won and cannot be won any faster, whatever
 * a search thinks.
 */
public final class Tablebase {

    public static final byte UNKNOWN = 0;
    public static final byte WIN = 1;
    public static final byte LOSS = 2;
    public static final byte DRAW = 3;
    public static final byte INVALID = 4;

    private static final int MAGIC = 0x5A5A_7442;
    private static final int FORMAT_VERSION = 1;
    private static final int MAX_ENTRIES = 10_000_000;
    private static final long MAX_FILE_BYTES = 64L * 1024 * 1024;

    private final String domainName;
    private final byte[] values;
    private final short[] distances;

    Tablebase(String domainName, byte[] values, short[] distances) {
        this.domainName = domainName;
        this.values = values;
        this.distances = distances;
    }

    public String domainName() {
        return domainName;
    }

    public int size() {
        return values.length;
    }

    public byte valueAt(int index) {
        return values[index];
    }

    public int distanceAt(int index) {
        return distances[index];
    }

    /**
     * Looks a position up.
     *
     * @return the entry, or {@code null} if the position is not in this table's domain
     */
    public <M> Entry probe(TablebaseDomain<M> domain, Game<M> game) {
        int index = domain.index(game);
        if (index < 0 || index >= values.length) {
            return null;
        }
        byte value = values[index];
        if (value == UNKNOWN || value == INVALID) {
            return null;
        }
        return new Entry(value, distances[index]);
    }

    /** How many indices hold each kind of result, for a summary line. */
    public int[] census() {
        int[] counts = new int[5];
        for (byte value : values) {
            counts[value]++;
        }
        return counts;
    }

    public String summary() {
        int[] counts = census();
        int decided = counts[WIN] + counts[LOSS] + counts[DRAW];
        return String.format(
                "%s: %,d legal positions -- %,d won, %,d lost, %,d drawn (longest win %d plies)",
                domainName, decided, counts[WIN], counts[LOSS], counts[DRAW], longestWin());
    }

    /** The greatest distance to mate anywhere in the table. */
    public int longestWin() {
        int longest = 0;
        for (int index = 0; index < values.length; index++) {
            if (values[index] == WIN) {
                longest = Math.max(longest, distances[index]);
            }
        }
        return longest;
    }

    /** The index of a longest win, so it can be shown. */
    public int hardestWin() {
        int longest = -1;
        int best = -1;
        for (int index = 0; index < values.length; index++) {
            if (values[index] == WIN && distances[index] > longest) {
                longest = distances[index];
                best = index;
            }
        }
        return best;
    }

    // ------------------------------------------------------------------ persistence

    /**
     * Writes the table, compressed.
     *
     * <p>The Zobrist seed is not in the file and does not need to be: the table is indexed by
     * the domain's own encoding, not by hash. That is deliberate. A hash-keyed table would be
     * smaller and would silently become garbage the day the keys changed.
     */
    public void save(Path path) throws IOException {
        try (OutputStream raw = Files.newOutputStream(path);
             DataOutputStream out = new DataOutputStream(new GZIPOutputStream(raw))) {

            out.writeInt(MAGIC);
            out.writeInt(FORMAT_VERSION);
            out.writeUTF(domainName);
            out.writeInt(values.length);

            for (int index = 0; index < values.length; index++) {
                out.writeByte(values[index]);
                out.writeShort(distances[index]);
            }
        }
    }

    public static Tablebase load(Path path) throws IOException {
        if (Files.size(path) > MAX_FILE_BYTES) {
            throw new IOException(path + " exceeds the 64 MiB tablebase-file limit");
        }
        try (InputStream raw = Files.newInputStream(path);
             DataInputStream in = new DataInputStream(new GZIPInputStream(raw))) {

            if (in.readInt() != MAGIC) {
                throw new IOException(path + " is not a tablebase file");
            }
            int version = in.readInt();
            if (version != FORMAT_VERSION) {
                throw new IOException("tablebase format version " + version + ", expected "
                        + FORMAT_VERSION);
            }

            String name = in.readUTF();
            if (name.isBlank() || name.length() > 128) {
                throw new IOException(path + " has an invalid tablebase name");
            }
            int size = in.readInt();
            if (size < 0 || size > MAX_ENTRIES) {
                throw new IOException(path + " has an unsupported tablebase entry count: " + size);
            }

            byte[] values = new byte[size];
            short[] distances = new short[size];
            for (int index = 0; index < size; index++) {
                byte value = in.readByte();
                short distance = in.readShort();
                if (value < UNKNOWN || value > INVALID || distance < 0) {
                    throw new IOException(path + " has an invalid entry at index " + index);
                }
                values[index] = value;
                distances[index] = distance;
            }
            if (in.read() != -1) {
                throw new IOException(path + " contains trailing tablebase data");
            }
            return new Tablebase(name, values, distances);
        }
    }

    /** One looked-up position: the result, and the plies to the end. */
    public record Entry(byte value, int distance) {

        public boolean isWin() {
            return value == WIN;
        }

        public boolean isLoss() {
            return value == LOSS;
        }

        public boolean isDraw() {
            return value == DRAW;
        }

        @Override
        public String toString() {
            return switch (value) {
                case WIN -> "win in " + distance;
                case LOSS -> "loss in " + distance;
                case DRAW -> "draw";
                default -> "unknown";
            };
        }
    }
}
