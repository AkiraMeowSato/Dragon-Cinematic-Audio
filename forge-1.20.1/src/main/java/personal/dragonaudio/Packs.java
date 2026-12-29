package personal.dragonaudio;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;

/** Saves a player's dragon sounds as one file to share, and reads such files made by others. */
final class Packs {
    /** What pack.json holds. Files go from their name in the pack to how they are used. */
    static final class Manifest {
        int format = 1;
        Map<String,String> swaps = new TreeMap<>();
        Map<String,Double> levels = new TreeMap<>();
        Map<String,Library.Edit> files = new TreeMap<>();
    }
    record Result(Map<String,String> swaps, Map<String,Double> levels, int files) {}
    static final String LIST = "pack.json";
    private static final long FILE_LIMIT = 256L << 20, TOTAL_LIMIT = 2L << 30;
    private static final int COUNT_LIMIT = 2000;
    private Packs() {}

    static boolean isPack(Path file) { return file.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".zip") && Files.isRegularFile(file); }

    /** Sounds chosen for a single dragon stay out: that dragon only exists in its own world. */
    static void write(Path target, Library library, Library.Index index, Settings cfg, boolean songs) throws IOException {
        var list = new Manifest();
        cfg.swaps.forEach((key, value) -> { if (!key.startsWith("@")) list.swaps.put(key, value); });
        cfg.levels.forEach((key, value) -> { if (!key.startsWith("@")) list.levels.put(key, value); });
        var used = new HashSet<String>();
        for (var value : list.swaps.values()) for (var sound : Swaps.pool(value)) if (sound.startsWith("clip:")) used.add(sound.substring(5));
        var edits = library.edits();
        for (var clip : index.clips()) {
            boolean wanted = used.contains(clip.source()) || songs || !clip.music() && !clip.cue().equals("unassigned");
            if (!wanted) continue;
            var edit = edits.getOrDefault(clip.source(), new Library.Edit());
            // A file's folder can decide its use. The pack says it outright.
            if (edit.cue == null || edit.cue.isBlank()) edit.cue = clip.cue();
            list.files.put(clip.source(), edit);
        }
        if (list.swaps.isEmpty() && list.levels.isEmpty() && list.files.isEmpty()) throw new IOException("There are no sounds of yours to save yet");
        Files.createDirectories(target.getParent());
        var tmp = Files.createTempFile(target.getParent(), "pack-", ".tmp");
        try {
            try (var zip = new ZipOutputStream(new BufferedOutputStream(Files.newOutputStream(tmp)), StandardCharsets.UTF_8)) {
                zip.putNextEntry(new ZipEntry(LIST));
                zip.write(Settings.JSON.toJson(list).getBytes(StandardCharsets.UTF_8));
                // Recordings are compressed already.
                zip.setLevel(Deflater.BEST_SPEED);
                var added = new HashSet<String>();
                for (var source : list.files.keySet()) {
                    String file = source.split("#", 2)[0];
                    if (!added.add(file)) continue;
                    zip.putNextEntry(new ZipEntry("sounds/" + file));
                    Files.copy(library.assets.resolve(file), zip);
                }
            }
            Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
        } finally { Files.deleteIfExists(tmp); }
    }

    /** Copies a pack's recordings into the library. Packs come from strangers, so nothing in one is trusted. */
    static Result read(Path pack, Library library, List<String> issues) throws Exception {
        try (var zip = new ZipFile(pack.toFile(), StandardCharsets.UTF_8)) {
            var entry = zip.getEntry(LIST);
            if (entry == null) throw new IOException("This zip is not a sound pack");
            Manifest list;
            try (var in = zip.getInputStream(entry)) {
                byte[] text = in.readNBytes(4 << 20);
                list = Settings.JSON.fromJson(new String(text, StandardCharsets.UTF_8), Manifest.class);
            } catch (com.google.gson.JsonParseException broken) { throw new IOException("The pack's list of sounds is damaged"); }
            if (list == null || list.format != 1) throw new IOException("This pack needs a newer version of the mod");
            if (list.files == null) list.files = Map.of();
            if (list.swaps == null) list.swaps = Map.of();
            if (list.levels == null) list.levels = Map.of();
            if (list.files.size() > COUNT_LIMIT) throw new IOException("The pack has too many files");

            var sources = new HashMap<String,String>();
            var temporary = Files.createTempDirectory(library.cache, "pack-");
            long total = 0;
            try {
                var known = library.edits();
                for (var wanted : list.files.entrySet()) {
                    String[] name = wanted.getKey().split("#", 2);
                    String file = name[0].substring(name[0].lastIndexOf('/') + 1).replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "_");
                    if (!sources.containsKey(name[0])) {
                        var sound = zip.getEntry("sounds/" + name[0]);
                        if (sound == null || file.isBlank() || file.startsWith(".") || !Library.supported(Path.of(file))) { issues.add("The pack is missing " + file); continue; }
                        var copy = temporary.resolve(file);
                        long size;
                        try (var in = zip.getInputStream(sound); var out = Files.newOutputStream(copy)) { size = copy(in, out, Math.min(FILE_LIMIT, TOTAL_LIMIT - total)); }
                        if (size < 0) throw new IOException("The pack is too large");
                        total += size;
                        sources.put(name[0], library.importFile(copy));
                        Files.deleteIfExists(copy);
                    }
                    String source = sources.get(name[0]) + (name.length > 1 ? "#" + name[1] : "");
                    // A recording the player already set up keeps that setup.
                    var edit = wanted.getValue();
                    if (edit != null && !known.containsKey(source)) {
                        if (edit.cue == null || !edit.cue.matches("[a-z0-9_]+(\\.[a-z0-9_]+)*")) edit.cue = "";
                        library.edit(source, edit);
                    }
                }
            } finally {
                try (var left = Files.list(temporary)) { for (var file : left.toList()) Files.deleteIfExists(file); }
                Files.deleteIfExists(temporary);
            }
            var swaps = new TreeMap<String,String>();
            var levels = new TreeMap<String,Double>();
            var slots = new HashSet<String>();
            for (var p : Profiles.BY_ID.values()) for (var slot : Swaps.slots(p)) slots.add(p.folder() + "." + slot.key());
            var folders = Profiles.BY_ID.values().stream().map(Profiles.Species::folder).toList();
            list.swaps.forEach((key, value) -> {
                if (value == null) return;
                if (key.endsWith(".*") && folders.contains(key.substring(0, key.length() - 2)) && (folders.contains(value) || value.equals(Swaps.BABY))) { swaps.put(key, value); return; }
                if (!slots.contains(key)) return;
                var sounds = Swaps.pool(value).stream().map(sound -> {
                    if (sound.equals("silent") || sound.matches("event:[a-z0-9_.-]+:[a-z0-9_./-]+")) return sound;
                    if (!sound.startsWith("clip:")) return null;
                    String[] name = sound.substring(5).split("#", 2);
                    String source = sources.get(name[0]);
                    return source == null ? null : "clip:" + source + (name.length > 1 ? "#" + name[1] : "");
                }).filter(Objects::nonNull).toList();
                if (!sounds.isEmpty()) swaps.put(key, String.join("\n", sounds));
            });
            list.levels.forEach((key, value) -> { if (value != null && Double.isFinite(value) && slots.contains(key)) levels.put(key, Clamp.value(value, 0, 2)); });
            return new Result(swaps, levels, sources.size());
        } catch (ZipException broken) { throw new IOException("This zip file is damaged"); }
    }
    /** Returns the size, or -1 when there is more than allowed. The size a zip claims is not proof. */
    private static long copy(InputStream in, OutputStream out, long limit) throws IOException {
        byte[] block = new byte[1 << 16];
        long size = 0;
        for (int n; (n = in.read(block)) > 0; ) { if ((size += n) > limit) return -1; out.write(block, 0, n); }
        return size;
    }
}
