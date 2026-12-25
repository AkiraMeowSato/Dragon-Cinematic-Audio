package personal.dragonaudio;

import com.google.gson.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

final class Profiles {
    record Species(String folder, String attack, Map<String,String> sounds) {}
    static final Map<String,Species> BY_ID = load();
    private static Map<String,Species> load() {
        try (var in = Profiles.class.getResourceAsStream("/profiles.json");
             var reader = new InputStreamReader(Objects.requireNonNull(in), StandardCharsets.UTF_8)) {
            var result = new LinkedHashMap<String,Species>();
            JsonParser.parseReader(reader).getAsJsonObject().asMap().forEach((id, value) -> {
                var s = value.getAsJsonObject();
                var sounds = new LinkedHashMap<String,String>();
                s.getAsJsonObject("sounds").asMap().forEach((k,v) -> sounds.put(k,v.getAsString()));
                result.put(id,new Species(s.get("folder").getAsString(),s.get("attack").getAsString(),Collections.unmodifiableMap(sounds)));
            });
            return Collections.unmodifiableMap(result);
        } catch(IOException e) { throw new ExceptionInInitializerError(e); }
    }
}