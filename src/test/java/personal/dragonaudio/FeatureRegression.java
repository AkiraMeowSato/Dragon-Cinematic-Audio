package personal.dragonaudio;

import java.nio.*;
import java.nio.file.*;
import java.nio.file.attribute.FileTime;
import java.util.*;

public class FeatureRegression {
    static void check(boolean result, String description) { Regression.check(result, description); }

    public static void main(String[] args) throws Exception {
        voices();
        assets();
        Path root = Files.createTempDirectory("dca-features-");
        try { imports(root); } finally {
            try (var files = Files.walk(root)) { for (Path p : files.sorted(Comparator.reverseOrder()).toList()) Files.delete(p); }
        }
    }

    static void voices() {
        var random = new Random(4);
        var heard = new HashSet<String>();
        boolean steady = true, bounded = true, neutral = true;
        for (int i = 0; i < 2000; i++) {
            var id = new UUID(random.nextLong(), random.nextLong());
            heard.add(DragonVoice.of(id).name());
            float pitch = DragonVoice.pitch(id, 1);
            steady &= pitch == DragonVoice.pitch(UUID.fromString(id.toString()), 1);
            bounded &= pitch > .86 && pitch < 1.13;
            neutral &= DragonVoice.pitch(id, 0) == 1 && DragonVoice.tone(id, 0) == DragonVoice.Tone.PLAIN;
        }
        check(heard.size() == DragonVoice.ALL.size(), "every voice type occurs");
        check(steady && bounded && neutral, "a dragon keeps its voice, stays in range, and zero variety is neutral");
        check(ratio(DragonVoice.Tone.DARK) < .75 && ratio(DragonVoice.Tone.BRIGHT) > 1.3, "tones shift the balance of high and low sound");
        var loud = ByteBuffer.allocate(8000).order(ByteOrder.LITTLE_ENDIAN);
        for (int i = 0; i < 4000; i++) loud.putShort((short)(i / 40 % 2 == 0 ? 32767 : -32768));
        loud.flip();
        new DragonVoice.Filter(DragonVoice.Tone.BRIGHT, 1, 44100).apply(loud);
        check(loud.getShort(40) > 20000 && loud.getShort(40 + 80) < -20000, "loud sounds limit without wrapping");
    }

    /** High-band gain relative to low-band gain. */
    static double ratio(DragonVoice.Tone tone) { return gain(tone, 6000) / gain(tone, 150); }
    static double gain(DragonVoice.Tone tone, double hz) {
        var pcm = ByteBuffer.allocate(44100 * 2).order(ByteOrder.LITTLE_ENDIAN);
        double before = 0, after = 0;
        for (int i = 0; i < 44100; i++) { double v = .3 * Math.sin(2 * Math.PI * hz * i / 44100); before += v * v; pcm.putShort((short)(v * 32767)); }
        pcm.flip();
        new DragonVoice.Filter(tone, 1, 44100).apply(pcm);
        while (pcm.hasRemaining()) { double v = pcm.getShort() / 32767.0; after += v * v; }
        return Math.sqrt(after / before);
    }

    static void assets() throws Exception {
        int count = 0;
        try (var in = new java.io.InputStreamReader(FeatureRegression.class.getResourceAsStream("/assets/dragon_cinematic_audio/sounds.json"))) {
            for (var event : com.google.gson.JsonParser.parseReader(in).getAsJsonObject().asMap().entrySet())
                for (var sound : event.getValue().getAsJsonObject().getAsJsonArray("sounds")) {
                    String name = sound.isJsonObject() ? sound.getAsJsonObject().get("name").getAsString() : sound.getAsString();
                    if (!name.startsWith("dragon_cinematic_audio:")) continue;
                    count++;
                    if (FeatureRegression.class.getResource("/assets/dragon_cinematic_audio/sounds/" + name.substring(23) + ".ogg") == null)
                        throw new AssertionError("Missing " + name);
                }
        }
        check(count > 80, "all " + count + " registered recordings are packaged");
        check(Swaps.BORROWED.contains("minecraft:entity.polar_bear.ambient"), "vanilla sounds used by dragons can be replaced");
        for (var p : Profiles.BY_ID.values()) for (var slot : Swaps.slots(p))
            if (slot.key().startsWith("dive_") || slot.key().matches("(breath|ability)_(start|end)")) throw new AssertionError("Held layer offered: " + slot);
        var hob = Profiles.BY_ID.get("hobgobbler");
        check(Swaps.slot(hob, hob.sounds().get("pet")).key().equals("idle_settled"), "shared sounds form one stable slot");
        var cfg = new Settings();
        var skrill = Profiles.BY_ID.get("skrill");
        cfg.swaps.put("skrill.*", "night_fury");
        cfg.swaps.put("skrill.roar", "silent");
        check(Swaps.stored(cfg, skrill, Swaps.slot(skrill, skrill.sounds().get("idle"))).equals("event:bookofdragons:nightfury_idle")
                && Swaps.stored(cfg, skrill, Swaps.slot(skrill, skrill.sounds().get("roar"))).equals("silent")
                && Swaps.stored(cfg, skrill, Swaps.slot(skrill, skrill.sounds().get("flap"))) == null,
                "a borrowed voice fills in around single choices and leaves effects alone");
        var saved = Settings.JSON.fromJson(Settings.JSON.toJson(cfg), Settings.class).repair();
        check(saved.swaps.equals(cfg.swaps) && Settings.JSON.fromJson("{\"values\":{}}", Settings.class).repair().swaps.isEmpty(),
                "choices persist and older settings files still load");
        breath();
        mixes(Swaps.slot(skrill, skrill.sounds().get("hurt")));
        nature();
        songs();
        check(Ambience.exposure(0, 70, 63) == 0 && Ambience.exposure(0, 200, 63) == 1 && Ambience.exposure(1, 64, 63) == 1, "height and biome drive mountain ambience");
    }

    static void breath() {
        for (var p : Profiles.BY_ID.values()) {
            var keys = Swaps.slots(p).stream().map(Swaps.Slot::key).toList();
            boolean own = p.sounds().containsKey("breath_loop");
            if (own != keys.contains("breath_loop") || own && keys.contains("shoot")) throw new AssertionError(p.folder() + " breath: " + keys);
        }
        check(true, "every breath sound is offered exactly once");
        var light = Profiles.BY_ID.get("lightfury");
        check(Dragon.plasma(light.attack()) && light.sounds().get("roar").equals("bookofdragons:lightfury_roar"), "the Light Fury is supported");
        check(Profiles.BY_ID.get("skrill").sounds().values().stream().noneMatch(s -> s.contains("polar_bear")), "the Skrill uses its own voice");
        check(Swaps.only("bookofdragons:skrill_roar").folder().equals("skrill") && Swaps.only("bookofdragons:medium_flap") == null
                && Swaps.only("minecraft:entity.polar_bear.warning") == null, "only sounds of a single species count as its own");
        var old = Settings.JSON.fromJson("{\"swaps\":{\"skrill.shoot\":\"clip:a.ogg\",\"night_fury.shoot\":\"clip:b.ogg\"}}", Settings.class).repair();
        check(old.swaps.equals(Map.of("skrill.breath_loop", "clip:a.ogg", "night_fury.shoot", "clip:b.ogg")), "an older Skrill shot sound becomes its breath sound");
    }
    static void mixes(Swaps.Slot slot) {
        String one = Swaps.toggle(null, "clip:a.ogg", slot), two = Swaps.toggle(one, "clip:b, c.ogg", slot), all = Swaps.with(two, List.of("clip:d.ogg", "clip:a.ogg"), slot);
        check(one.equals("clip:a.ogg") && Swaps.pool(all).equals(List.of("clip:a.ogg", "clip:b, c.ogg", "clip:d.ogg")), "sounds can be added to a mix without doubling up");
        check(Swaps.toggle(two, "clip:b, c.ogg", slot).equals(one) && Swaps.toggle(one, "clip:a.ogg", slot) == null
                && Swaps.toggle(null, Swaps.original(slot), slot) == null && Swaps.toggle("silent", "clip:a.ogg", slot).equals(one),
                "taking the last sound out brings back the original");
        var sounds = Swaps.pool(all);
        var seen = new HashMap<String, Integer>();
        var random = new Random(4);
        String last = null;
        for (int i = 0; i < 3000; i++) {
            String now = Swaps.next(sounds, last, random);
            if (now.equals(last)) throw new AssertionError("The same sound played twice in a row");
            seen.merge(last = now, 1, Integer::sum);
        }
        check(seen.size() == 3 && Collections.min(seen.values()) > 900, "a mix plays every sound about equally and never repeats one");
        check(Swaps.next(List.of("x"), "x", random).equals("x") && Swaps.next(List.of(), null, random) == null, "short mixes still work");
        var cfg = new Settings();
        cfg.swaps.put("skrill.hurt", all);
        check(Settings.JSON.fromJson(Settings.JSON.toJson(cfg), Settings.class).repair().swaps.get("skrill.hurt").equals(all), "a mix survives saving");
    }
    static Nature.Scape at(Nature.Land land, boolean cold, double height, double alpine, long time, boolean rain) {
        return Nature.outdoors(new Nature.Place(land, cold, height, height + 2, alpine, 1, time, rain));
    }
    static void nature() {
        var tags = Map.of("frozen_ocean", "minecraft:is_ocean", "sparse_jungle", "minecraft:is_jungle", "old_growth_birch_forest", "minecraft:is_forest",
                "snowy_taiga", "minecraft:is_taiga", "cherry_grove", "minecraft:is_mountain", "meadow", "minecraft:is_mountain",
                "jagged_peaks", "minecraft:is_mountain", "ashen_vale", "c:is_desert");
        String expected = "frozen_ocean OCEAN,sparse_jungle JUNGLE,old_growth_birch_forest FOREST,snowy_taiga TAIGA,cherry_grove FOREST,meadow PLAINS,"
                + "jagged_peaks ALPINE,ashen_vale DESERT,mangrove_swamp SWAMP,stony_shore COAST,wooded_badlands BADLANDS,windswept_savanna SAVANNA,"
                + "ice_spikes SNOW,sunflower_plains PLAINS,mushroom_fields NONE,frozen_river RIVER,the_void NONE";
        for (String pair : expected.split(",")) {
            String name = pair.split(" ")[0];
            var land = Nature.land(tag -> tag.equals(tags.get(name)), name);
            if (land != Nature.Land.valueOf(pair.split(" ")[1])) throw new AssertionError(name + " became " + land);
        }
        check(true, "vanilla and modded biomes resolve to the right habitat");

        var registered = new HashSet<String>();
        try (var in = FeatureRegression.class.getResourceAsStream("/assets/dragon_cinematic_audio/sounds.json"); var r = new java.io.InputStreamReader(in)) {
            registered.addAll(com.google.gson.JsonParser.parseReader(r).getAsJsonObject().keySet());
        } catch (java.io.IOException e) { throw new AssertionError(e); }
        int places = 0;
        for (var land : Nature.Land.values()) for (boolean cold : new boolean[]{false, true}) for (boolean rain : new boolean[]{false, true})
            for (double height : new double[]{0, 30, 90, 250}) for (double alpine : new double[]{0, .5, 1}) for (long time : new long[]{0, 6000, 12500, 18000}) {
                var scape = at(land, cold, height, alpine, time, rain);
                scape.beds().forEach((k, v) -> { if (!Nature.BEDS.containsKey(k) || !registered.contains("ambience/" + k) || !(v > 0 && v <= 1.0001)) throw new AssertionError(land + " bed " + k + " " + v); });
                scape.callers().forEach((k, v) -> { if (!Nature.CALLERS.containsKey(k) || !registered.contains("ambience/" + k) || !(v > 0)) throw new AssertionError(land + " " + k + " " + v); });
                places++;
            }
        check(true, "every habitat uses registered sounds at sane levels (" + places + " places)");
        for (var land : Nature.Land.values()) if (land != Nature.Land.NONE && land != Nature.Land.ALPINE)
            for (long time : new long[]{6000, 18000}) if (at(land, false, 0, 0, time, false).activity() <= 0) throw new AssertionError(land + " is silent at " + time);
        check(true, "every habitat has day and night animals");
        var ground = at(Nature.Land.FOREST, false, 0, 0, 6000, false);
        var above = at(Nature.Land.FOREST, false, 90, 0, 6000, false);
        check(ground.callers().containsKey("songbird") && ground.beds().containsKey("leaves") && !ground.beds().containsKey("high_wind")
                && !above.callers().containsKey("songbird") && !above.beds().containsKey("leaves") && above.beds().get("high_wind") > .5
                && at(Nature.Land.FOREST, false, 250, 0, 6000, false).callers().isEmpty(), "songbirds stay below while thin air takes over with height");
        var night = at(Nature.Land.FOREST, false, 0, 0, 18000, false);
        check(night.callers().containsKey("owl") && !night.callers().containsKey("songbird") && night.beds().containsKey("crickets")
                && !ground.beds().containsKey("crickets"), "owls and crickets replace the birds at night");
        check(!at(Nature.Land.PLAINS, true, 0, 0, 18000, false).beds().containsKey("crickets")
                && at(Nature.Land.SWAMP, true, 0, 0, 18000, false).callers().getOrDefault("frog", 0.0) == 0, "insects and frogs avoid the snow");
        var valley = at(Nature.Land.TAIGA, true, 0, 0, 6000, false); var peak = at(Nature.Land.TAIGA, true, 0, 1, 6000, false);
        check(peak.callers().get("raven") > valley.callers().get("raven") && peak.callers().get("songbird") < valley.callers().get("songbird")
                && peak.callers().containsKey("ice_crack") && peak.beds().containsKey("mountain_wind"), "ravens and wind take over up a mountain");
        check(at(Nature.Land.SWAMP, false, 0, 0, 6000, true).callers().get("frog") > at(Nature.Land.SWAMP, false, 0, 0, 6000, false).callers().get("frog")
                && at(Nature.Land.FOREST, false, 0, 0, 6000, true).activity() < ground.activity() / 4, "rain hushes birds and wakes frogs");
        check(Nature.cave("dripstone_caves", 0).callers().get("cave_drip") > Nature.cave("plains", 0).callers().get("cave_drip")
                && Nature.cave("plains", 1).callers().get("cave_rumble") > Nature.cave("plains", 0).callers().get("cave_rumble")
                && !Nature.cave("deep_dark", 1).callers().containsKey("bats") && Nature.cave("lush_caves", 0).callers().containsKey("frog"), "caves change with depth and biome");
    }
    static void songs() {
        for (String ctx : Library.CONTEXTS) if (!ctx.equals("any") && !ctx.equals("emotional_reunion") && Score.THEMES.stream().noneMatch(t -> t.cue().equals("music." + ctx)))
            throw new AssertionError("No built-in song for " + ctx);
        check(Score.THEMES.stream().map(Library.Clip::source).distinct().count() == Score.THEMES.size(), Score.THEMES.size() + " built-in songs cover every moment");
        var mine = new Library.Clip("mine.mp3", "music.exploration", "Mine", "", null, 2, 44100 * 60, 1);
        var any = new Library.Clip("any.mp3", "music.any", "Any", "", null, 2, 44100 * 60, 1);
        check(Score.candidates(Map.of(), "night", false).stream().allMatch(c -> c.cue().equals("music.night"))
                && Score.candidates(Map.of("music.exploration", List.of(mine)), "night", false).equals(List.of(mine))
                && Score.candidates(Map.of("music.exploration", List.of(mine)), "combat", false).isEmpty()
                && Score.candidates(Map.of("music.any", List.of(any)), "combat", false).equals(List.of(any)), "imported songs still come before built-in ones");
        check(Score.candidates(Map.of("music.any", List.of(any)), "combat", true).size() == 1 + Score.builtIn("combat").size(), "built-in songs can be mixed in");
    }

    static void imports(Path root) throws Exception {
        Path music = Files.createDirectories(root.resolve("My music/Album"));
        for (String name : List.of("tone48.mp3", "tone22.ogg", "tone96.wav"))
            try (var in = FeatureRegression.class.getResourceAsStream("/import/" + name)) { Files.copy(in, music.resolve(name)); }
        for (String name : List.of("tone48.mp3", "tone22.ogg", "tone96.wav")) for (int channels = 1; channels <= 2; channels++) {
            Path out = root.resolve("out.pcm");
            Decode.convert(music.resolve(name), out, channels);
            var pcm = ByteBuffer.wrap(Files.readAllBytes(out)).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer();
            int frames = pcm.limit() / channels, rises = 0;
            // Skip encoder padding and measure one second from the middle.
            for (int i = 11025; i < 11025 + 44100; i++) if (pcm.get(i * channels) < 0 && pcm.get((i + 1) * channels) >= 0) rises++;
            if (Math.abs(frames / 44100.0 - 1.5) > .08 || Math.abs(rises - 440) > 2)
                throw new AssertionError(name + " x" + channels + ": " + frames + " frames, " + rises + " Hz");
        }
        check(true, "MP3, OGG and 24-bit WAV decode to the right pitch and length without FFmpeg");
        check(Arrays.equals(Decode.id3(music.resolve("tone48.mp3")), new String[]{"Battle Hymn", "Tests"})
                && Decode.vorbisTags(music.resolve("tone22.ogg"))[0].equals("Quiet Tone"), "titles are read from MP3 and OGG tags");

        var lib = new Library(root.resolve("library"));
        lib.layout();
        var issues = new ArrayList<String>();
        lib.importFiles(List.of(root.resolve("My music")), issues);
        var index = lib.scan(issues);
        check(index.clips().size() == 3 && index.issues().isEmpty(), "dropping a folder imports everything inside it");
        check(index.clips().stream().allMatch(c -> c.cue().equals("unassigned")), "short recordings are not mistaken for songs");
        check(Library.mood("Battle Hymn").equals("music.combat") && Library.mood("Soaring Home").equals("music.flight")
                && Library.mood("Track 07").equals("music.any"), "song titles choose a mood, and unknown songs play any time");

        byte[] minute = new byte[44100 * 2 * 40];
        new Random(1).nextBytes(minute);
        Path song = root.resolve("Untitled.wav");
        var format = new javax.sound.sampled.AudioFormat(44100, 16, 1, true, false);
        try (var audio = new javax.sound.sampled.AudioInputStream(new java.io.ByteArrayInputStream(minute), format, minute.length / 2)) {
            javax.sound.sampled.AudioSystem.write(audio, javax.sound.sampled.AudioFileFormat.Type.WAVE, song.toFile());
        }
        String kept = lib.importFile(song);
        check(lib.scan().cues().containsKey("music.any"), "a dropped song is playable with no further steps");
        check(lib.importFile(song).equals(kept) && lib.importFile(lib.assets.resolve(kept)).equals(kept), "importing twice reuses the first copy");

        // Same size and time means the remembered hash is used. A new time means the file is read again.
        Path copy = lib.assets.resolve(kept);
        var time = Files.getLastModifiedTime(copy);
        minute[5000] ^= 1;
        byte[] bytes = Files.readAllBytes(copy);
        bytes[9000] ^= 1;
        Files.write(copy, bytes);
        Files.setLastModifiedTime(copy, time);
        Path first = new Library(lib.root).scan().source(kept).pcm();
        Files.setLastModifiedTime(copy, FileTime.fromMillis(time.toMillis() + 5000));
        Path second = new Library(lib.root).scan().source(kept).pcm();
        check(!first.equals(second), "unchanged files are not hashed again, changed files are");
        check(Files.exists(first), "recent converted audio is kept");
        Files.setLastModifiedTime(first, FileTime.fromMillis(System.currentTimeMillis() - 30L * 24 * 3600_000));
        Files.setLastModifiedTime(second, FileTime.fromMillis(System.currentTimeMillis() - 30L * 24 * 3600_000));
        Path other = Files.writeString(lib.cache.resolve("my notes.pcm"), "x");
        Files.setLastModifiedTime(other, FileTime.fromMillis(0));
        lib.scan();
        check(!Files.exists(first) && Files.exists(second) && Files.exists(other), "only old, unused converted copies are removed");
    }
}
