package personal.dragonaudio;

import java.util.*;
import java.util.function.Predicate;

/** Decides which beds and animals belong to a place. Holds no game state, so every biome and height can be tested. */
final class Nature {
    enum Land { PLAINS, FOREST, TAIGA, JUNGLE, SWAMP, DESERT, SAVANNA, BADLANDS, SNOW, ALPINE, COAST, OCEAN, RIVER, NONE }
    enum Where { GROUND, TREE, SKY, WATER, CAVE }

    /** Heights are in blocks. alpine and open run from 0 to 1. */
    record Place(Land land, boolean cold, double overGround, double overSea, double alpine, double open, long time, boolean rain) {}
    /** Looping beds by loudness, and animals by how often they call. */
    record Scape(Map<String, Double> beds, Map<String, Double> callers) {
        Scape() { this(new TreeMap<>(), new TreeMap<>()); }
        void bed(String name, double level) { if (level > .001) beds.merge(name, level, Double::sum); }
        void caller(String name, double weight) { if (weight > .001) callers.merge(name, weight, Double::sum); }
        void add(Scape other, double share) {
            other.beds.forEach((k, v) -> bed(k, v * share));
            other.callers.forEach((k, v) -> caller(k, v * share));
        }
        double activity() { return callers.values().stream().mapToDouble(v -> v).sum(); }
    }
    record Caller(Where where, double distance, double level) {}
    static final Map<String, Caller> CALLERS = new TreeMap<>();
    static final Map<String, Double> BEDS = new TreeMap<>();
    static final Set<String> INSECTS = Set.of("crickets", "jungle_insects", "cicada");
    static final Set<String> CAVE = Set.of("cave_air", "cave_drip", "cave_rumble", "bats");
    static {
        for (String s : ("songbird TREE 12 .55,blackbird TREE 13 .5,cuckoo TREE 24 .5,woodpecker TREE 20 .5,dove TREE 13 .45,tropical_bird TREE 16 .5,"
                + "owl TREE 20 .55,cicada TREE 10 .28,lark SKY 14 .4,hawk SKY 22 .6,eagle SKY 20 .75,raven SKY 18 .7,gull SKY 18 .75,"
                + "puffin GROUND 13 .5,wolf_howl GROUND 38 .6,frog GROUND 10 .5,loon WATER 24 .55,whale WATER 30 .6,ice_crack GROUND 20 .5,"
                + "cave_drip CAVE 9 .5,cave_rumble CAVE 22 .55,bats CAVE 10 .4").split(",")) {
            String[] p = s.split(" ");
            CALLERS.put(p[0], new Caller(Where.valueOf(p[1]), Double.parseDouble(p[2]), Double.parseDouble(p[3])));
        }
        for (String s : ("mountain_wind .34,sea_breeze .3,leaves .24,crickets .17,jungle_insects .2,marsh_night .22,river_water .3,"
                + "desert_wind .28,cold_wind .3,high_wind .34,cave_air .26").split(","))
            BEDS.put(s.split(" ")[0], Double.parseDouble(s.split(" ")[1]));
    }

    /** Tags come first so modded biomes work. The name fills in where a mod left tags out. */
    static Land land(Predicate<String> tagged, String path) {
        var words = Set.of(new LinkedHashSet<>(List.of(path.split("[^a-z]+"))).toArray(String[]::new));
        Predicate<String> named = list -> Arrays.stream(list.split(" ")).anyMatch(words::contains);
        if (named.test("void mushroom")) return Land.NONE;
        if (tagged.test("minecraft:is_ocean") || named.test("ocean sea")) return Land.OCEAN;
        if (tagged.test("minecraft:is_beach") || named.test("beach shore coast")) return Land.COAST;
        if (tagged.test("minecraft:is_river") || named.test("river lake")) return Land.RIVER;
        if (tagged.test("minecraft:is_jungle") || named.test("jungle rainforest tropics")) return Land.JUNGLE;
        if (tagged.test("c:is_swamp") || tagged.test("forge:is_swamp") || named.test("swamp marsh bog bayou mangrove wetland wetlands fen")) return Land.SWAMP;
        if (tagged.test("minecraft:is_badlands") || named.test("badlands mesa canyon")) return Land.BADLANDS;
        if (tagged.test("c:is_desert") || tagged.test("forge:is_desert") || named.test("desert dunes oasis")) return Land.DESERT;
        if (tagged.test("minecraft:is_savanna") || named.test("savanna shrubland")) return Land.SAVANNA;
        if (tagged.test("minecraft:is_taiga") || named.test("taiga boreal pine spruce redwood")) return Land.TAIGA;
        if (named.test("meadow")) return Land.PLAINS;
        if (tagged.test("minecraft:is_forest") || named.test("forest woods woodland grove")) return Land.FOREST;
        if (tagged.test("minecraft:is_mountain") || named.test("peak peaks mountain mountains slopes hills cliffs crag crags")) return Land.ALPINE;
        if (named.test("snowy ice frozen tundra glacier")) return Land.SNOW;
        return Land.PLAINS;
    }

    static double ramp(double value, double from, double to) { return Clamp.value((value - from) / (to - from), 0, 1); }
    static boolean night(long time) { return time >= 13000 && time < 23000; }
    /** Birds are busiest at dawn. */
    static double pace(long time) {
        return time >= 23000 || time < 1500 ? 1.7 : time >= 11500 && time < 13500 ? 1.2 : night(time) ? .6 : 1;
    }

    static Scape outdoors(Place p) {
        var out = new Scape();
        if (p.open <= 0) return out;
        boolean night = night(p.time), dusk = p.time >= 12000 && p.time < 13000;
        // What lives on the ground fades as you climb away from it, then the thin air takes over.
        double low = 1 - ramp(p.overGround, 12, 60), sky = 1 - ramp(p.overGround, 60, 130);
        double high = Math.max(ramp(p.overGround, 35, 110), ramp(p.overSea, 150, 220) * .7);
        double valley = 1 - p.alpine * .8;

        out.bed("mountain_wind", p.alpine * (p.cold ? .6 : 1) * (1 - high * .7));
        out.bed("high_wind", high);
        if (p.cold) out.bed("cold_wind", Math.max(p.alpine * .7, p.land == Land.SNOW ? .8 : .35) * (1 - high * .7));
        double shore = 1 - ramp(p.overSea, 20, 80);
        switch (p.land) {
            case COAST -> out.bed("sea_breeze", shore);
            case OCEAN -> out.bed("sea_breeze", shore * .85);
            case RIVER -> { if (!p.cold) out.bed("river_water", 1 - ramp(p.overGround, 3, 24)); }
            case DESERT -> out.bed("desert_wind", 1 - high);
            case BADLANDS -> out.bed("desert_wind", .8 * (1 - high));
            case JUNGLE -> { out.bed("jungle_insects", low * (p.rain ? .4 : 1)); out.bed("leaves", low * .5); }
            case SWAMP -> { if (!p.cold) out.bed("marsh_night", low * (night || dusk ? 1 : .25)); out.bed("leaves", low * .2); }
            case FOREST -> out.bed("leaves", low * .8 * valley);
            case TAIGA -> out.bed("leaves", low * .9 * valley);
            case SAVANNA -> out.bed("leaves", low * .25);
            default -> {}
        }
        if ((night || dusk) && !p.cold && !p.rain) out.bed("crickets", low * valley * switch (p.land) {
            case PLAINS, SAVANNA -> 1; case FOREST -> .7; case RIVER -> .6; case BADLANDS -> .5;
            case SWAMP, DESERT -> .4; case COAST -> .2; default -> 0; });

        String cast = switch (p.land) {
            case PLAINS -> night ? "owl 1,frog .3,wolf_howl .3" : "lark 3,blackbird 2,songbird 2,dove 1,hawk .7";
            case FOREST -> night ? "owl 3,wolf_howl 1" : "blackbird 3,songbird 3,woodpecker 2,cuckoo 2,dove 1,raven .5";
            case TAIGA -> night ? "owl 2,wolf_howl 2" : "raven 2,woodpecker 2,songbird 1.5,hawk .7";
            case JUNGLE -> night ? "frog 3,cicada 1,tropical_bird .3" : "tropical_bird 5,cicada 1";
            case SWAMP -> night ? "frog 4,owl 1,loon 1" : "frog 2,loon .8,raven .7,cicada .7";
            case DESERT -> night ? "wolf_howl .6,owl .4" : "hawk 1.2,cicada .5";
            case SAVANNA -> night ? "owl 1,wolf_howl .4" : "dove 2,cicada 1.5,hawk 1,lark 1";
            case BADLANDS -> night ? "wolf_howl 1,owl .6" : "hawk 1.5,raven 1";
            case SNOW -> night ? "wolf_howl 2,ice_crack 1" : "raven 1,ice_crack 1,hawk .4";
            case COAST -> night ? "gull .4" : "gull 4,puffin 1.5";
            case OCEAN -> night ? "whale 1" : "gull 2,whale .4";
            case RIVER -> night ? "frog 3,loon 2,owl 1" : "songbird 2,loon 1,dove 1,frog .6";
            default -> "";
        };
        if (!cast.isEmpty()) for (String entry : cast.split(",")) call(out, p, entry, valley, low, sky);
        if (p.alpine >= .25) for (String entry : (night ? "wolf_howl .8,owl .3" : p.cold ? "raven 3,eagle 1,ice_crack 1" : "eagle 2.5,raven 1.5").split(","))
            call(out, p, entry, p.alpine, low, sky);
        if (p.cold && p.land == Land.OCEAN) call(out, p, "ice_crack 1", 1, low, sky);
        out.beds.replaceAll((k, v) -> v * p.open);
        out.callers.replaceAll((k, v) -> v * p.open);
        return out;
    }

    private static void call(Scape out, Place p, String entry, double share, double low, double sky) {
        String name = entry.split(" ")[0];
        double weight = Double.parseDouble(entry.split(" ")[1]) * share * (CALLERS.get(name).where == Where.SKY ? sky : low);
        // Rain hushes birds and insects and wakes the frogs. Warm-weather animals avoid the snow.
        if (name.equals("frog")) weight *= p.cold ? 0 : p.rain ? 2 : 1;
        else if (p.cold && Set.of("cicada", "cuckoo", "lark", "dove", "tropical_bird").contains(name)) weight = 0;
        else if (p.rain && !Set.of("whale", "ice_crack", "wolf_howl").contains(name)) weight *= .15;
        out.caller(name, weight);
    }

    /** depth is 0 near the surface and 1 at the bottom of the world. */
    static Scape cave(String biome, double depth) {
        var out = new Scape();
        boolean dark = biome.contains("deep_dark"), lush = biome.contains("lush");
        out.bed("cave_air", dark ? .6 : .7 + .3 * depth);
        if (!dark) {
            out.caller("cave_drip", biome.contains("dripstone") ? 6 : lush ? 4 : 2.5);
            out.caller("bats", lush ? .3 : 1.2 * (1 - depth * .7));
            if (lush) out.caller("frog", 1.5);
        }
        out.caller("cave_rumble", dark ? 1.5 : .3 + 1.5 * depth);
        return out;
    }

    static Scape underwater(Land land) {
        var out = new Scape();
        if (land == Land.OCEAN) out.caller("whale", 1.5);
        return out;
    }
}
