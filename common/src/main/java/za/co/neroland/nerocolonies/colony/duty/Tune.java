package za.co.neroland.nerocolonies.colony.duty;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

import com.mojang.serialization.Dynamic;

/**
 * Notes ready to play (since 1.15.0). Pure, and a stranger's disk may be read into it, so every size and number is
 * bounded here.
 *
 * @param notes in the order they sound
 */
record Tune(List<Note> notes, int length) {

    /** One note: when it sounds in game ticks, its voice, its key (60 is middle C) and how loud. */
    record Note(int at, String voice, int key, float volume) {
    }

    /** How long a colony plays at most, in ticks. */
    static final int LONGEST = 1_200;
    private static final int MOST_NOTES = 1_500;
    private static final int MOST_LAYERS = 16;

    /** The lowest and highest key of each voice. */
    private static final Map<String, int[]> RANGES = Map.of("void_bass", new int[] {24, 48},
            "grav_pad", new int[] {36, 72}, "reactor_drone", new int[] {24, 60}, "pulse_lead", new int[] {60, 96},
            "crystal_pluck", new int[] {66, 102}, "plasma_kick", new int[] {24, 60},
            "nebula_texture", new int[] {48, 90});

    Tune {
        notes = List.copyOf(notes);
    }

    /** A short song for a band without a disk. */
    static final Tune OWN = own();

    private static Tune own() {
        int[] lead = {72, 76, 79, 76, 74, 77, 81, 77, 76, 79, 83, 79, 77, 74, 72, -1};
        int[] bass = {36, 41, 43, 36};
        List<Note> notes = new ArrayList<>();
        for (int round = 0; round < 4; round++) {
            for (int i = 0; i < 16; i++) {
                int at = (round * 16 + i) * 6;
                if (lead[i] > 0 && (round != 2 || i % 2 == 0)) {
                    notes.add(new Note(at, "crystal_pluck", lead[i], 0.8F));
                }
                if (i % 4 == 0) {
                    notes.add(new Note(at, "void_bass", bass[i / 4], 0.9F));
                }
            }
        }
        return sorted(notes);
    }

    /** Reads a disk's score, or null when there is nothing to play. Never looks at a title or a composer. */
    static Tune read(Dynamic<?> score) {
        int tempo = Math.max(20, Math.min(960, score.get("tempo").asInt(120)));
        int perBeat = Math.max(1, Math.min(192, score.get("tpb").asInt(4)));
        double step = 1_200.0D / ((double) tempo * perBeat);
        List<Note> notes = new ArrayList<>();
        List<? extends Dynamic<?>> layers = score.get("layers").asList(layer -> layer);
        for (Dynamic<?> layer : layers.subList(0, Math.min(MOST_LAYERS, layers.size()))) {
            String voice = layer.get("voice").asString("");
            voice = voice.substring(voice.indexOf(':') + 1);
            int[] parts = layer.get("notes").asIntStream().limit(4L * MOST_NOTES).toArray();
            for (int i = 0; i + 3 < parts.length && notes.size() < MOST_NOTES; i += 4) {
                double at = parts[i] * step;
                if (parts[i] >= 0 && at < LONGEST) {
                    notes.add(new Note((int) Math.round(at), voice, Math.max(0, Math.min(127, parts[i + 1])),
                            Math.max(0.1F, Math.min(1.0F, parts[i + 2] / 127.0F))));
                }
            }
        }
        return notes.isEmpty() ? null : sorted(notes);
    }

    private static Tune sorted(List<Note> notes) {
        notes.sort(Comparator.comparingInt(Note::at));
        return new Tune(notes, notes.get(notes.size() - 1).at() + 20);
    }

    /** The pitch of a key on a voice's own sound, which lies in the middle of its range. */
    static float pitch(String voice, int key) {
        int[] range = RANGES.getOrDefault(voice, new int[] {48, 72});
        int clamped = Math.max(range[0], Math.min(range[1], key));
        return bounded(clamped - (range[0] + range[1]) / 2.0D);
    }

    /** The pitch of a key on a note block, moved by octaves into what a note block can play. */
    static float blockPitch(int key) {
        int off = key - 66;
        while (off > 12) {
            off -= 12;
        }
        while (off < -12) {
            off += 12;
        }
        return bounded(off);
    }

    private static float bounded(double semitones) {
        return (float) Math.max(0.5D, Math.min(2.0D, Math.pow(2.0D, semitones / 12.0D)));
    }
}
