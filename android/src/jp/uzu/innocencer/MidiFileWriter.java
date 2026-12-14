package jp.uzu.innocencer;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/** Minimal Standard MIDI File (format 0) writer. No Android dependencies. */
public final class MidiFileWriter {
    public static final int PPQ = 480;
    public static final int TEMPO_MICROS = 500000; // 120 BPM

    public static final class Event {
        public final long tick;
        public final byte[] data;
        public final int order;

        public Event(long tick, byte[] data, int order) {
            this.tick = Math.max(0, tick);
            this.data = data;
            this.order = order;
        }
    }

    private MidiFileWriter() {}

    public static byte[] build(List<Event> events) {
        List<Event> sorted = new ArrayList<>(events);
        Collections.sort(sorted, new Comparator<Event>() {
            @Override public int compare(Event a, Event b) {
                if (a.tick != b.tick) return a.tick < b.tick ? -1 : 1;
                return a.order - b.order;
            }
        });

        ByteArrayOutputStream track = new ByteArrayOutputStream();
        // Track name
        writeVlq(track, 0);
        byte[] name = ascii("Innocencer");
        track.write(0xFF); track.write(0x03);
        writeVlq(track, name.length);
        track.write(name, 0, name.length);
        // Tempo
        writeVlq(track, 0);
        track.write(0xFF); track.write(0x51); track.write(0x03);
        track.write((TEMPO_MICROS >> 16) & 0xFF);
        track.write((TEMPO_MICROS >> 8) & 0xFF);
        track.write(TEMPO_MICROS & 0xFF);
        // Time signature 4/4
        writeVlq(track, 0);
        track.write(0xFF); track.write(0x58); track.write(0x04);
        track.write(4); track.write(2); track.write(24); track.write(8);

        long lastTick = 0;
        for (Event e : sorted) {
            writeVlq(track, e.tick - lastTick);
            track.write(e.data, 0, e.data.length);
            lastTick = e.tick;
        }
        // End of track, a quarter note after the last event
        writeVlq(track, PPQ);
        track.write(0xFF); track.write(0x2F); track.write(0x00);

        byte[] trackBytes = track.toByteArray();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(ascii("MThd"), 0, 4);
        writeInt32(out, 6);
        writeInt16(out, 0);      // format 0
        writeInt16(out, 1);      // one track
        writeInt16(out, PPQ);
        out.write(ascii("MTrk"), 0, 4);
        writeInt32(out, trackBytes.length);
        out.write(trackBytes, 0, trackBytes.length);
        return out.toByteArray();
    }

    static void writeVlq(ByteArrayOutputStream out, long value) {
        long v = Math.max(0, value);
        int buffer = (int) (v & 0x7F);
        while ((v >>= 7) > 0) {
            buffer <<= 8;
            buffer |= 0x80;
            buffer += (int) (v & 0x7F);
        }
        while (true) {
            out.write(buffer & 0xFF);
            if ((buffer & 0x80) != 0) buffer >>= 8;
            else break;
        }
    }

    private static byte[] ascii(String s) {
        byte[] b = new byte[s.length()];
        for (int i = 0; i < s.length(); i++) b[i] = (byte) s.charAt(i);
        return b;
    }

    private static void writeInt32(ByteArrayOutputStream out, int v) {
        out.write((v >> 24) & 0xFF); out.write((v >> 16) & 0xFF);
        out.write((v >> 8) & 0xFF); out.write(v & 0xFF);
    }

    private static void writeInt16(ByteArrayOutputStream out, int v) {
        out.write((v >> 8) & 0xFF); out.write(v & 0xFF);
    }
}
