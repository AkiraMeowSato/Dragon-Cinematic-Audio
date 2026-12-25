package personal.dragonaudio;

import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/** Plays the sounds of the surrounding land, its height and the time of day. */
final class Ambience {
    private static final String ID = "dragon_cinematic_audio:ambience/";
    private static final int[][] AROUND = {{0, 0}, {20, 0}, {-20, 0}, {0, 20}, {0, -20}};
    private static final Map<String, TagKey<Biome>> TAGS = new HashMap<>();
    private final DragonClient app;
    private final Map<String, Double> heard = new TreeMap<>();
    private Nature.Scape scape = new Nature.Scape();
    private double wild;
    private int nextAnimal, nextGust, nextDragon;
    boolean underground, nightOutside;

    Ambience(DragonClient app) { this.app = app; clear(); }

    void clear() {
        heard.clear(); scape = new Nature.Scape(); wild = 0; underground = nightOutside = false;
        nextAnimal = app.mixer.clock + 100; nextGust = nextAnimal; nextDragon = app.mixer.clock + 2400;
    }

    /** Height adds exposure even outside mountain biomes. */
    static double exposure(double tagged, double y, double seaLevel) {
        return Math.max(tagged, Clamp.value((y - seaLevel - 50) / 70, 0, 1));
    }

    void tick(Motion motion) {
        int now = app.mixer.clock;
        if (now % 20 == 0) survey();
        double volume = app.cfg.get("ambience") * app.cfg.get("master");
        if (volume <= 0) return;
        // Saddle wind takes over at speed.
        double calm = motion.airborne ? Clamp.value(1 - motion.speed * .75, .15, 1) : 1;
        for (String name : Nature.BEDS.keySet()) {
            double level = heard.getOrDefault(name, 0.0);
            level += (scape.beds().getOrDefault(name, 0.0) - level) * .025;
            if (level < .004) { heard.remove(name); continue; }
            heard.put(name, level);
            loop(name, volume * calm * share(name) * level * Nature.BEDS.get(name));
        }
        if (now >= nextGust) {
            nextGust = now + 260 + Mixer.RNG.nextInt(420);
            double wind = heard.getOrDefault("mountain_wind", 0.0) + heard.getOrDefault("cold_wind", 0.0) + heard.getOrDefault("high_wind", 0.0);
            if (wind > .3) play("gust", around(9, 3), volume * calm * Math.min(1, wind) * .42);
        }
        if (now >= nextAnimal) animal(now, volume * calm);
        if (now >= nextDragon) {
            nextDragon = now + 2800 + Mixer.RNG.nextInt(4200);
            play("distant_dragon", around(24, 8), volume * calm * wild * app.cfg.get("distant_dragons") * .6);
        }
    }

    /** Lets each kind of sound follow its own slider. */
    private double share(String name) {
        return name.equals("marsh_night") ? app.cfg.get("wildlife") : Nature.INSECTS.contains(name) ? app.cfg.get("insects") : Nature.CAVE.contains(name) ? app.cfg.get("cave_sounds") : 1;
    }

    private void animal(int now, double volume) {
        double activity = scape.activity(), wildlife = app.cfg.get("wildlife");
        var level = Minecraft.getInstance().level;
        double pace = underground ? 1 : Nature.pace(level.getDayTime() % 24000);
        // Animals go quiet around a fight.
        if (app.scene.combat > 0) { nextAnimal = now + 200; return; }
        if (activity <= 0) { nextAnimal = now + 60; return; }
        nextAnimal = now + (int)((110 + Mixer.RNG.nextInt(300)) / Math.max(.15, pace * Math.min(1.3, activity / 5 + .2)));
        double roll = Mixer.RNG.nextDouble() * activity;
        for (var entry : scape.callers().entrySet()) if ((roll -= entry.getValue()) <= 0) {
            var kind = Nature.CALLERS.get(entry.getKey());
            double own = Nature.CAVE.contains(entry.getKey()) ? share(entry.getKey()) : wildlife * share(entry.getKey());
            play(entry.getKey(), spot(kind), volume * own * kind.level());
            return;
        }
    }

    private void survey() {
        var player = Minecraft.getInstance().player;
        var level = player.level();
        var next = new Nature.Scape();
        underground = nightOutside = false;
        wild = 0;
        scape = next;
        if (!level.dimensionType().hasSkyLight()) return;
        BlockPos at = BlockPos.containing(player.getEyePosition());
        int sea = level.getSeaLevel();
        if (player.isUnderWater()) { next.add(Nature.underwater(land(at)), 1); return; }
        int surface = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at.getX(), at.getZ()), cover = surface - at.getY();
        if (cover > 10 && level.getBrightness(LightLayer.SKY, at) == 0) {
            underground = true;
            double depth = Nature.ramp(-at.getY(), -sea, -level.getMinBuildHeight() - 8);
            next.add(Nature.cave(name(at), depth), 1);
            return;
        }
        long time = level.getDayTime() % 24000;
        nightOutside = Nature.night(time);
        double open = cover <= 0 ? 1 : Clamp.value(.45 - cover / 24.0, 0, .45);
        // Nearby samples blend the edges between biomes.
        for (int i = 0; i < AROUND.length; i++) {
            BlockPos p = at.offset(AROUND[i][0], 0, AROUND[i][1]);
            if (i > 0 && !level.hasChunkAt(p)) continue;
            var biome = level.getBiome(p);
            double tagged = biome.is(BiomeTags.IS_MOUNTAIN) ? 1 : biome.is(BiomeTags.IS_HILL) ? .65 : 0;
            double alpine = exposure(tagged * (.35 + .65 * Nature.ramp(at.getY() - sea, 5, 45)), at.getY(), sea);
            var land = land(p);
            next.add(Nature.outdoors(new Nature.Place(land, biome.value().coldEnoughToSnow(p), Math.max(0, -cover), at.getY() - sea,
                    alpine, open, time, level.isRaining())), i == 0 ? .5 : .125);
            wild += open * Math.max(alpine, land == Nature.Land.COAST || land == Nature.Land.OCEAN ? .8 : .35) * (i == 0 ? .5 : .125);
        }
    }

    private static String name(BlockPos at) {
        return Minecraft.getInstance().level.getBiome(at).unwrapKey().map(key -> key.location().getPath()).orElse("");
    }
    private static Nature.Land land(BlockPos at) {
        var biome = Minecraft.getInstance().level.getBiome(at);
        return Nature.land(id -> biome.is(TAGS.computeIfAbsent(id, k -> TagKey.create(Registries.BIOME, new ResourceLocation(k)))), name(at));
    }

    private void loop(String name, double volume) {
        String key = "ambience/" + name;
        var playing = app.mixer.loops.get(key);
        var clip = playing != null && playing.selectedFrom == app.index ? playing.clip
                : app.index.pick("environments." + name, Mixer.RNG);
        var voice = app.mixer.loop(key, clip, ID + name, null, true, 30, (float)volume, 1);
        if (voice != null) { voice.selectedFrom = app.index; voice.releaseTicks = 50; voice.step = .012f; }
    }

    private static Vec3 around(double distance, double height) {
        double angle = Mixer.RNG.nextDouble() * Math.PI * 2;
        return Minecraft.getInstance().player.position().add(Math.cos(angle) * distance,
                height * (.6 + .8 * Mixer.RNG.nextDouble()), Math.sin(angle) * distance);
    }
    /** Birds sit in the treetops, frogs on the ground, and hawks circle above you. */
    private static Vec3 spot(Nature.Caller kind) {
        Vec3 at = around(kind.distance() * (.7 + .5 * Mixer.RNG.nextDouble()), kind.where() == Nature.Where.CAVE ? 2 : 10);
        if (kind.where() == Nature.Where.SKY || kind.where() == Nature.Where.CAVE) return at;
        var level = Minecraft.getInstance().level;
        BlockPos column = BlockPos.containing(at);
        if (!level.hasChunkAt(column)) return at;
        double y = kind.where() == Nature.Where.WATER ? level.getSeaLevel() - 1
                : level.getHeight(kind.where() == Nature.Where.TREE ? Heightmap.Types.MOTION_BLOCKING : Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column.getX(), column.getZ()) + .5;
        // Rivers and lakes above sea level keep their birds near the listener.
        if (kind.where() == Nature.Where.WATER && Math.abs(y - at.y) > 40) y = at.y - 10;
        return new Vec3(at.x, y, at.z);
    }
    private void play(String name, Vec3 at, double volume) {
        if (volume < .02) return;
        app.mixer.start(app.index.pick("environments." + name, Mixer.RNG), ID + name, SoundSource.AMBIENT, null, at,
                false, false, 22, (float)Math.min(1, volume), .94f + Mixer.RNG.nextFloat() * .12f, 0);
    }
}
