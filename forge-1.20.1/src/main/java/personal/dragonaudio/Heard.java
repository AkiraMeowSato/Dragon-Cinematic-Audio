package personal.dragonaudio;

import java.util.*;

/** The last sounds dragons and this mod made, so a player can find one and change it. */
final class Heard {
    static final int KEPT = 40;
    static final class Entry {
        final String name, origin, event;
        final Library.Clip clip;
        Profiles.Species species;
        String key;
        long at;
        int count = 1;
        Entry(Library.Clip clip, String event) {
            this.clip = clip;
            this.event = event;
            name = clip != null ? clip.title() : Swaps.eventName(event);
            origin = clip != null ? "your file" : origin(event);
        }
        private String folder() { return species == null ? "" : species.folder(); }
        boolean same(Entry other) {
            return name.equals(other.name) && origin.equals(other.origin) && folder().equals(other.folder()) && Objects.equals(key, other.key);
        }
    }
    private final Deque<Entry> entries = new ArrayDeque<>();
    private Entry latest;

    static String origin(String event) {
        String mod = event.contains(":") ? event.substring(0, event.indexOf(':')) : "minecraft";
        return switch (mod) {
            case "bookofdragons" -> "Book of Dragons";
            case "dragon_cinematic_audio" -> "this mod";
            case "minecraft" -> "Minecraft";
            default -> mod;
        };
    }
    /** Where a sound that is not in the Dragons tab can be changed, as "section|setting". */
    static String setting(String event) {
        String path = event == null ? "" : event.substring(event.indexOf(':') + 1);
        if (event == null || !event.startsWith("dragon_cinematic_audio:")) return null;
        if (path.startsWith("ambience/")) return "Ambience";
        if (path.startsWith("plasma_")) return "Combat";
        if (path.startsWith("baby/") || path.matches(".*_(friendly|warning|sleepy)|rest_breath")) return "Voices";
        return path.matches(".*(water_wake|tip_spray)") ? "Ambience" : path.matches(".*cloak") ? "Combat" : "Flight";
    }
    void note(Profiles.Species species, String key, Library.Clip clip, String event) {
        if (clip == null && event == null) return;
        var entry = new Entry(clip, event);
        entry.species = species;
        entry.key = key;
        entry.at = System.currentTimeMillis();
        entries.addFirst(latest = entry);
        while (entries.size() > KEPT * 2) entries.removeLast();
    }
    /** Says which dragon and which of its sounds the last entry was. */
    void tag(Profiles.Species species, String key) {
        if (latest == null) return;
        latest.species = species;
        if (key != null) latest.key = key;
    }
    /** Newest first, with repeats folded together. */
    List<Entry> recent() {
        var shown = new ArrayList<Entry>();
        for (var entry : entries) {
            var known = shown.stream().filter(entry::same).findFirst().orElse(null);
            if (known != null) known.count++;
            else if (shown.size() < KEPT) { entry.count = 1; shown.add(entry); }
        }
        return shown;
    }
    void clear() { entries.clear(); latest = null; }
}
