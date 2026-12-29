package personal.dragonaudio;

import com.google.gson.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;

final class Settings {
    static final Gson JSON = new GsonBuilder().setPrettyPrinting().create();
    static final Map<String,Double> DEFAULTS = new LinkedHashMap<>();
    static {
        for (String key : ("master intensity wind fast_wind dive whistle wingbeats maneuvers environment voices voice_frequency social_frequency social_intensity impact explosion music_volume whistle_volume music_frequency voice_variety ambience wildlife insects cave_sounds distant_dragons").split(" ")) DEFAULTS.put(key, 1.0);
        DEFAULTS.put("max_conversations",2.0); DEFAULTS.put("crossfade_seconds",4.0);
        DEFAULTS.put("music_gap_seconds",80.0); DEFAULTS.put("reunion_cooldown_minutes",30.0);
        for (String key : ("enabled environmental_wind emotions player_voices conversations plasma fire electrical abilities music autoplay contextual reunion shuffle now_playing attack_charge_bar ability_cooldown_timer dive_whistle match_loudness").split(" ")) DEFAULTS.put(key,1.0);
        for (String key : List.of("repeat","performance","debug","built_in_songs","natural_variation","keep_plasma_layer")) DEFAULTS.put(key,0.0);
    }
    Map<String,Double> values = new HashMap<>();
    /** Species slot, e.g. skrill.roar or skrill.*, to a chosen replacement. */
    Map<String,String> swaps = new TreeMap<>();
    /** Volume of single dragon sounds, by the same keys. 1 is unchanged, 2 is twice as loud. */
    Map<String,Double> levels = new TreeMap<>();
    /** Dragons with sounds of their own: "@" and the dragon's id, to its species and name. */
    Map<String,String> dragons = new TreeMap<>();
    String preset = "Cinematic HTTYD", reunionTitle = "For the Dancing and the Dreaming";
    static Settings load(Path file,List<String> issues)throws IOException {
        try{
            Settings settings=JSON.fromJson(Files.readString(file),Settings.class);
            if(settings!=null)return settings.repair();
        }catch(com.google.gson.JsonParseException ignored){}
        Path backup=Files.createTempFile(file.getParent(),"settings-invalid-",".json");
        Files.copy(file,backup,StandardCopyOption.REPLACE_EXISTING);
        issues.add("Could not read settings.json. Using defaults. Original saved as "+backup.getFileName()+".");
        return new Settings();
    }
    Settings repair() {
        if (values==null) values=new HashMap<>();
        values.values().removeIf(Objects::isNull);
        if (swaps==null) swaps=new TreeMap<>();
        swaps.values().removeIf(Objects::isNull);
        if (levels==null) levels=new TreeMap<>();
        levels.values().removeIf(v->v==null||!Double.isFinite(v));
        if (dragons==null) dragons=new TreeMap<>();
        dragons.values().removeIf(Objects::isNull);
        // This slider once was the only dive sound control. Someone who turned it off wants no whistle.
        if(values.getOrDefault("whistle",1.0)<.05)values.putIfAbsent("dive_whistle",0.0);
        // Dragons that got their own breath sound keep what was chosen for the shot before.
        for(var species:Profiles.BY_ID.values())if(species.sounds().containsKey("breath_loop")){
            String shot=swaps.remove(species.folder()+".shoot");
            if(shot!=null)swaps.putIfAbsent(species.folder()+".breath_loop",shot);
        }
        if(preset==null || preset.isBlank()) preset="Cinematic HTTYD";
        if(reunionTitle==null || reunionTitle.isBlank()) reunionTitle="For the Dancing and the Dreaming";
        return this;
    }
    double get(String k) {
        double v=values.getOrDefault(k, DEFAULTS.getOrDefault(k,1.0));
        return Double.isFinite(v) ? Clamp.value(v,0,limit(k)) : DEFAULTS.getOrDefault(k,1.0);
    }
    static int limit(String k) { return switch(k) {
        case "max_conversations" -> 4; case "crossfade_seconds" -> 12; case "music_gap_seconds" -> 600;
        case "reunion_cooldown_minutes" -> 180; default -> 1;
    }; }
    boolean on(String k) {return get(k)>0.5;}
    void toggle(String k) {values.put(k,on(k)?0.0:1.0);}
    void preset(String name) {
        preset=name;
        for(String k:List.of("intensity","social_frequency","voices","wind","dive","whistle","music_frequency","performance","max_conversations")) values.remove(k);
        switch(name) {
            case "Movie Authentic" -> {values.put("intensity",0.75);values.put("social_frequency",0.35);}
            case "Peaceful Sanctuary" -> {values.put("wind",0.55);values.put("dive",0.55);values.put("music_frequency",0.65);}
            case "Epic Flying" -> {values.put("social_frequency",0.5);values.put("voices",0.72);}
            case "Performance" -> {values.put("performance",1.0);values.put("max_conversations",1.0);}
        }
    }
    static void atomic(Path file,String text) throws IOException {
        Files.createDirectories(file.getParent());
        Path tmp=Files.createTempFile(file.getParent(),"save-", ".tmp");
        try {
            Files.writeString(tmp,text);
            try { Files.move(tmp,file,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING); }
            catch(AtomicMoveNotSupportedException e) {Files.move(tmp,file,StandardCopyOption.REPLACE_EXISTING);}
        } finally {Files.deleteIfExists(tmp);}
    }
}
