package personal.dragonaudio;

import java.util.*;

/** Player-chosen replacements for one dragon species' sounds. */
final class Swaps {
    record Choice(Library.Clip clip, String event, boolean silent) {}
    record Slot(String key, String sound, List<String> uses) {
        String label() { return String.join(" / ", uses.stream().map(Console::label).toList()); }
    }
    // The engine holds these as continuous layers, so there is no single sound to exchange.
    private static final Set<String> HELD = Set.of("dive_start", "dive_loop", "dive_end", "breath_start", "breath_loop",
            "breath_end", "ability_start", "ability_loop", "ability_end");
    private static final Set<String> EFFECTS = Set.of("flap", "bite", "charge", "shoot", "blast", "ignition", "sting");
    private static final Map<String, Map<String, Slot>> SLOTS = new HashMap<>();
    /** Sounds from outside Book of Dragons that some dragon uses, such as polar bear growls. */
    static final Set<String> BORROWED = new HashSet<>();
    static {
        for (var species : Profiles.BY_ID.values()) {
            var bySound = new LinkedHashMap<String, Slot>();
            species.sounds().forEach((key, sound) -> {
                if (HELD.contains(key)) return;
                bySound.computeIfAbsent(sound, s -> new Slot(key, s, new ArrayList<>())).uses().add(key);
                if (!sound.startsWith("bookofdragons:")) BORROWED.add(sound);
            });
            SLOTS.put(species.folder(), bySound);
        }
    }
    private Swaps() {}

    static Collection<Slot> slots(Profiles.Species species) { return SLOTS.get(species.folder()).values(); }
    static Slot slot(Profiles.Species species, String sound) { return SLOTS.get(species.folder()).get(sound); }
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

    static Choice find(DragonClient app, Profiles.Species species, Slot slot) {
        if (slot == null || app.cfg.swaps.isEmpty()) return null;
        return read(app, stored(app.cfg, species, slot));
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
