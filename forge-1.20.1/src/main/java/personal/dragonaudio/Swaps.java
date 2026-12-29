package personal.dragonaudio;

import java.util.*;

/** Player-chosen replacements for one dragon species' sounds. */
final class Swaps {
    record Choice(Library.Clip clip, String event, boolean silent) {}
    record Slot(String key, String sound, List<String> uses) {
        String label() { return String.join(" / ", uses.stream().map(use -> Console.label(use.replace("_loop", ""))).toList()); }
    }
    // Parts of the signature dive that come and go with the whistle itself.
    private static final Set<String> HELD = Set.of("dive_start", "dive_whistle_end");
    private static final Set<String> EFFECTS = Set.of("flap", "bite", "charge", "shoot", "blast", "ignition", "sting", "breath_start", "breath_loop", "breath_end",
            "ability_start", "ability_loop", "ability_end", "dive_loop", "dive_end", "dive_whistle");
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
            // Calls come first on screen, then held attacks, then dives.
            var ordered = new LinkedHashMap<String, Slot>();
            bySound.values().stream().sorted(Comparator.comparingInt(slot -> slot.key().startsWith("dive_") ? 2 : slot.key().matches("(breath|ability)_.*") ? 1 : 0))
                    .forEach(slot -> ordered.put(slot.sound(), slot));
            SLOTS.put(species.folder(), ordered);
        }
    }
    /** What each call used last, so a mix does not repeat itself. */
    private static final Map<String, String> LAST = new HashMap<>();
    /** A borrowed voice that is not another species: the dragon's own calls, as a hatchling would make them. */
    static final String BABY = "baby";
    static String hatchling(String folder, String key) {
        return "event:dragon_cinematic_audio:baby/" + folder + "_" + switch (key) {
            case "hurt", "wary_flee", "death" -> "squeak";
            case "asleep", "rest" -> "coo";
            case "roar", "growl", "wary_fight", "buck" -> "growl";
            default -> "chirp";
        };
    }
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
        String value = raw(cfg, species, slot);
        return original(slot).equals(value) ? null : value;
    }
    /** Like stored, but tells "the original, on purpose" apart from no choice. One dragon comes before its species. */
    static String raw(Settings cfg, Profiles.Species species, Slot slot) {
        if (species.self() != null) {
            String value = raw(cfg, species.folder(), species.self(), slot);
            if (value != null) return value;
        }
        return raw(cfg, species.folder(), species.folder(), slot);
    }
    private static String raw(Settings cfg, String folder, String owner, Slot slot) {
        String own = cfg.swaps.get(owner + "." + slot.key());
        if (own != null) return own;
        String donor = cfg.swaps.get(owner + ".*");
        if (donor == null || !vocal(slot.key())) return null;
        if (donor.equals(BABY)) return hatchling(folder, slot.key());
        for (var other : Profiles.BY_ID.values()) if (other.folder().equals(donor)) {
            for (String use : slot.uses()) if (other.sounds().containsKey(use)) return "event:" + other.sounds().get(use);
            return "event:" + other.sounds().get("idle");
        }
        return null;
    }

    /** The volume chosen for one sound, by any of the names it is used under. */
    static float level(Settings cfg, Profiles.Species species, String key) {
        if (cfg.levels.isEmpty() || species == null || key == null) return 1;
        String sound = species.sounds().get(key);
        var slot = sound == null ? null : slot(species, sound);
        if (slot == null) return 1;
        Double value = species.self() == null ? null : cfg.levels.get(species.self() + "." + slot.key());
        if (value == null) value = cfg.levels.get(species.folder() + "." + slot.key());
        return value == null ? 1 : (float)Clamp.value(value, 0, 2);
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
        String call = species.owner() + "." + slot.key();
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
