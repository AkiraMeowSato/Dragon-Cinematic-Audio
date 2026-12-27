package personal.dragonaudio;

import java.util.*;

/** Player-chosen replacements for one dragon species' sounds. */
final class Swaps {
    record Choice(Library.Clip clip, String event, boolean silent) {}
    record Slot(String key, String sound, List<String> uses) {
        String label() { return String.join(" / ", uses.stream().map(use -> Console.label(use.replace("_loop", ""))).toList()); }
    }
    // Parts of a longer sound. Breath and ability are replaced as a whole through their middle part.
    private static final Set<String> HELD = Set.of("dive_start", "dive_loop", "dive_end", "breath_start", "breath_end", "ability_start", "ability_end");
    private static final Set<String> EFFECTS = Set.of("flap", "bite", "charge", "shoot", "blast", "ignition", "sting", "breath_loop", "ability_loop");
    private static final Map<String, Map<String, Slot>> SLOTS = new HashMap<>();
    /** Sounds from outside Book of Dragons that some dragon uses, such as polar bear growls. */
    static final Set<String> BORROWED = new HashSet<>();
    static {
        for (var species : Profiles.BY_ID.values()) {
            var bySound = new LinkedHashMap<String, Slot>();
            species.sounds().forEach((key, sound) -> {
                // A dragon with its own breath sound never plays the plain shot.
                if (HELD.contains(key) || key.equals("shoot") && species.sounds().containsKey("breath_loop")) return;
                bySound.computeIfAbsent(sound, s -> new Slot(key, s, new ArrayList<>())).uses().add(key);
                if (!sound.startsWith("bookofdragons:")) BORROWED.add(sound);
            });
            SLOTS.put(species.folder(), bySound);
        }
    }
    /** What each call used last, so a mix does not repeat itself. */
    private static final Map<String, String> LAST = new HashMap<>();
    private Swaps() {}

    static Collection<Slot> slots(Profiles.Species species) { return SLOTS.get(species.folder()).values(); }
    static Slot slot(Profiles.Species species, String sound) { return SLOTS.get(species.folder()).get(sound); }
    /** The one species that uses a Book of Dragons sound, or null when several share it. */
    static Profiles.Species only(String sound) {
        if (!sound.startsWith("bookofdragons:")) return null;
        Profiles.Species found = null;
        for (var species : Profiles.BY_ID.values()) if (SLOTS.get(species.folder()).containsKey(sound)) {
            if (found != null) return null;
            found = species;
        }
        return found;
    }
    /** Whether a sound opens or closes a breath or ability sound that was replaced as a whole. */
    static boolean edge(DragonClient app, String sound) {
        for (var species : Profiles.BY_ID.values()) for (String part : List.of("breath", "ability"))
            if (sound.equals(species.sounds().get(part + "_start")) || sound.equals(species.sounds().get(part + "_end")))
                return replaced(app, species, part + "_loop");
        return false;
    }
    static boolean vocal(String key) { return !EFFECTS.contains(key); }

    /** The stored choice for a slot, falling back to a whole-voice choice. Null keeps the original. */
    static String stored(Settings cfg, Profiles.Species species, Slot slot) {
        String own = cfg.swaps.get(species.folder() + "." + slot.key());
        if (own != null) return own;
        String donor = cfg.swaps.get(species.folder() + ".*");
        if (donor == null || !vocal(slot.key())) return null;
        for (var other : Profiles.BY_ID.values()) if (other.folder().equals(donor)) {
            for (String use : slot.uses()) if (other.sounds().containsKey(use)) return "event:" + other.sounds().get(use);
            return "event:" + other.sounds().get("idle");
        }
        return null;
    }

    /** A stored choice is one sound, or several that take turns, one per line. */
    static List<String> pool(String value) { return value == null ? List.of() : List.of(value.split("\n")); }
    static String original(Slot slot) { return "event:" + slot.sound(); }
    /** Adds a sound to a mix, or takes it out again. Null means the original sound alone. */
    static String toggle(String value, String sound, Slot slot) {
        var sounds = new LinkedHashSet<>(pool(value));
        sounds.remove("silent");
        if (!sounds.remove(sound)) sounds.add(sound);
        return joined(sounds, slot);
    }
    /** Adds sounds to a mix. */
    static String with(String value, Collection<String> added, Slot slot) {
        var sounds = new LinkedHashSet<>(pool(value));
        sounds.remove("silent");
        sounds.addAll(added);
        return joined(sounds, slot);
    }
    private static String joined(Set<String> sounds, Slot slot) {
        return sounds.isEmpty() || sounds.equals(Set.of(original(slot))) ? null : String.join("\n", sounds);
    }
    /** Picks one sound at random, but never the previous one while there is another. */
    static String next(List<String> sounds, String previous, java.util.random.RandomGenerator random) {
        var rest = sounds.size() < 2 ? sounds : sounds.stream().filter(s -> !s.equals(previous)).toList();
        return rest.isEmpty() ? null : rest.get(random.nextInt(rest.size()));
    }
    static boolean replaced(DragonClient app, Profiles.Species species, String key) {
        String sound = species.sounds().get(key);
        return sound != null && slot(species, sound) != null && pool(stored(app.cfg, species, slot(species, sound))).stream().anyMatch(s -> read(app, s) != null);
    }
    static Choice find(DragonClient app, Profiles.Species species, Slot slot) {
        if (slot == null || app.cfg.swaps.isEmpty()) return null;
        return pick(app, species, slot, stored(app.cfg, species, slot));
    }
    static Choice pick(DragonClient app, Profiles.Species species, Slot slot, String value) {
        var sounds = pool(value);
        if (sounds.size() < 2) return read(app, value);
        String call = species.folder() + "." + slot.key();
        String sound = next(sounds.stream().filter(s -> read(app, s) != null).toList(), LAST.get(call), Mixer.RNG);
        if (sound != null) LAST.put(call, sound);
        return read(app, sound);
    }
    static Choice find(DragonClient app, Profiles.Species species, String key) {
        String sound = species.sounds().get(key);
        return sound == null ? null : find(app, species, slot(species, sound));
    }
    static Choice read(DragonClient app, String value) {
        if (value == null) return null;
        if (value.equals("silent")) return new Choice(null, null, true);
        if (value.startsWith("clip:")) {
            var clip = app.index.source(value.substring(5));
            return clip == null ? null : new Choice(clip, null, false);
        }
        String event = value.startsWith("event:") ? AudioEffects.available(value.substring(6)) : null;
        return event == null ? null : new Choice(null, event, false);
    }
    static String describe(DragonClient app, String value) {
        if (value == null) return "original";
        var sounds = pool(value);
        if (sounds.size() > 1) return sounds.size() + " sounds: " + String.join(", ", sounds.stream().map(s -> describe(app, s)).toList());
        if (value.equals("silent")) return "silent";
        if (value.startsWith("clip:")) {
            var clip = app.index.source(value.substring(5));
            return clip == null ? "file missing, using original" : clip.title();
        }
        return eventName(value.substring(value.indexOf(':') + 1));
    }
    static String eventName(String event) {
        String path = event.substring(event.indexOf(':') + 1).replace('/', ' ');
        return Console.label(path.startsWith("entity.") ? path.substring(7) : path);
    }
}
