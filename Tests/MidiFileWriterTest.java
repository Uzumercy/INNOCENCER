import jp.uzu.innocencer.MidiFileWriter;

import java.util.ArrayList;
import java.util.List;

public class MidiFileWriterTest {
    public static void main(String[] args) {
        List<MidiFileWriter.Event> events = new ArrayList<>();
        events.add(new MidiFileWriter.Event(0,
                new byte[]{(byte) 0x90, 60, 100}, 0));          // note on C4
        events.add(new MidiFileWriter.Event(480,
                new byte[]{(byte) 0xE0, 0x00, 0x60}, 1));       // pitch bend
        events.add(new MidiFileWriter.Event(960,
                new byte[]{(byte) 0x80, 60, 0}, 2));            // note off
        byte[] mid = MidiFileWriter.build(events);

        assertTrue(mid.length > 14, "file too short");
        assertTrue(mid[0] == 'M' && mid[1] == 'T' && mid[2] == 'h' && mid[3] == 'd',
                "missing MThd header");
        // format 0, 1 track, PPQ 480
        assertTrue(mid[8] == 0 && mid[9] == 0, "format != 0");
        assertTrue(mid[10] == 0 && mid[11] == 1, "track count != 1");
        assertTrue(mid[12] == 0x01 && mid[13] == (byte) 0xE0, "PPQ != 480");
        assertTrue(contains(mid, new byte[]{(byte) 0x90, 60, 100}), "note on missing");
        assertTrue(contains(mid, new byte[]{(byte) 0x80, 60, 0}), "note off missing");
        assertTrue(contains(mid, new byte[]{(byte) 0xFF, 0x2F, 0x00}),
                "end of track missing");
        // empty performance still produces a valid file
        byte[] empty = MidiFileWriter.build(new ArrayList<MidiFileWriter.Event>());
        assertTrue(empty[0] == 'M' && empty.length > 14, "empty file invalid");
        System.out.println("MidiFileWriterTest: ALL PASS (" + mid.length + " bytes)");
    }

    private static boolean contains(byte[] haystack, byte[] needle) {
        outer:
        for (int i = 0; i + needle.length <= haystack.length; i++) {
            for (int j = 0; j < needle.length; j++) {
                if (haystack[i + j] != needle[j]) continue outer;
            }
            return true;
        }
        return false;
    }

    private static void assertTrue(boolean cond, String message) {
        if (!cond) throw new AssertionError(message);
    }
}
