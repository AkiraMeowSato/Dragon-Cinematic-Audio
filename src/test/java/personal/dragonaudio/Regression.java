package personal.dragonaudio;

import java.nio.file.*;
import java.util.*;

public class Regression {
    static void check(boolean result,String description){
        if(!result)throw new AssertionError(description);
        System.out.println("PASS "+description);
    }
    public static void main(String[] args)throws Exception {
        CooldownRegression.main(args);
        FeatureRegression.main(args);
        check(!AudioEffects.lightningStarted(-1, 5930) && !AudioEffects.lightningStarted(120, 110),
                "no activation cue for newly tracked or ticking cooldowns");
        check(AudioEffects.lightningStarted(0, 5981) && !AudioEffects.lightningStarted(5981, 5981),
                "replicated lightning cooldown triggers once even if the first sample skips ticks");
        double skim = AudioEffects.skimIntensity(1.2, .4);
        check(skim > AudioEffects.skimIntensity(.7, .4) && skim > AudioEffects.skimIntensity(1.2, 1.4),
                "water skim responds to horizontal speed and surface clearance");
        check(AudioEffects.skimIntensity(.1, .3) == 0 && AudioEffects.skimIntensity(2, -1) == 0
                && AudioEffects.skimIntensity(2, 8) == 0 && AudioEffects.skimIntensity(5, 0) == 1,
                "water skim excludes slow, submerged and high flight and caps gain");
        double closePass=AudioEffects.passGain(1.2,4);
        check(closePass>AudioEffects.passGain(1.2,11) && closePass>AudioEffects.passGain(.8,4)
                && AudioEffects.passGain(.5,0)==0 && AudioEffects.passGain(2,28)==0, "flyby builds with speed and peaks at closest approach");
        check(AudioEffects.impactClarity(0)==1 && AudioEffects.impactClarity(20)>AudioEffects.impactClarity(45)
                && AudioEffects.impactClarity(80)==.12, "impact crack softens with distance");
        check(AudioEffects.impactDelayTicks(12)==0 && AudioEffects.impactDelayTicks(20)==2
                && AudioEffects.impactDelayTicks(48)==9 && AudioEffects.impactDelayTicks(72)==15,"near and distant plasma arrival times");
        check(AudioEffects.sprayStrength(1,.1)>AudioEffects.sprayStrength(1,1.4)
                && AudioEffects.sprayStrength(1,2)==0 && AudioEffects.sprayStrength(.1,.2)==0,"tip spray follows surface clearance and speed");
        Motion m=new Motion();
        for(int i=0;i<80;i++)m.sample(true,false,false,false,45,1,0,0);
        check(!m.diving,"level flight");
        for(int i=0;i<45;i++)m.sample(true,false,false,false,36,.35,-Math.min(2,i*.12),0);
        check(m.diving&&m.intensity>.8,"accelerating dive");
        for(int i=0;i<24;i++)m.sample(true,false,false,true,-18,1,.5,0);
        check(!m.diving && m.intensity>0 && m.intensity<.65,"pullout leaves a decaying audio tail");
        m.reset();
        for(int i=0;i<30;i++)m.sample(true,true,false,false,4,.8,-.24,0);
        check(!m.diving,"shallow glide");
        for(int i=0;i<16;i++)m.sample(true,false,false,false,0,.5,-.9,0);
        check(!m.diving && m.intensity==0,"no dive sound at 0.8 seconds");
        for(int i=0;i<8;i++)m.sample(true,false,false,false,0,.5,-.9,0);
        check(m.diving,"steep observed descent despite stale pitch");
        m.reset();
        for(int i=0;i<18;i++)m.sample(true,false,false,false,65,0,0,0);
        check(!m.diving,"pitch without movement cannot trigger");
        check(m.sample(false,false,false,false,0,0,0,0).land(),"landing");
        m.sample(true,false,false,false,45,0,-100,0);
        check(!m.ready,"teleport rejection");
        check(Library.suggest("inbox/music.mp3","For the Dancing and the Dreaming").equals("music.emotional_reunion"),"reunion metadata");
        check(Library.suggest("inbox/music.mp3","Stoick Finds Beauty").equals("music.emotional_reunion"),"second reunion track");
        check(Profiles.BY_ID.size()==11,"eleven installed species");
        var diveEvents=new HashSet<String>();
        for(var profile:Profiles.BY_ID.values()){
            for(String phase:List.of("dive_loop","dive_end")){
                String event=profile.sounds().get(phase);
                if(event==null||!diveEvents.add(event))throw new AssertionError("Missing or repeated "+phase+" for "+profile.folder());
                if(event.startsWith("dragon_cinematic_audio:")){
                    // The files behind each registered event are checked in FeatureRegression.
                    try(var in=new java.io.InputStreamReader(Regression.class.getResourceAsStream("/assets/dragon_cinematic_audio/sounds.json"))){
                        if(!com.google.gson.JsonParser.parseReader(in).getAsJsonObject().has(event.substring(event.indexOf(':')+1)))throw new AssertionError("Unregistered "+event);
                    }
                }
            }
        }
        check(diveEvents.size()==2*Profiles.BY_ID.size(),"distinct dive and pullout events for every species profile");
        recovery();
        String noDecoder=System.getenv("DCA_TEST_NO_DECODER");
        if(noDecoder!=null){
            var index=new Library(Path.of(noDecoder)).scan();
            check(index.clips().size()==1 && index.clips().get(0).source().endsWith(".wav"),"PCM WAV imports without FFmpeg");
            check(index.issues().size()==1 && index.issues().get(0).contains("Affected recordings (19)"),
                    "19 recordings needing FFmpeg share one actionable issue");
        }
        String root=System.getenv("DCA_TEST_LIBRARY");
        if(root!=null){
            var lib=new Library(Path.of(root));var index=lib.scan();
            check(index.issues().isEmpty(),index.issues().toString());
            check(index.clips().size()==3,"three local formats");
            for(var c:index.clips())check(c.seconds()>.1&&c.seconds()<3,"decoded "+c.source());
            var first=index.clips().getFirst();var edit=new Library.Edit();
            edit.start=.1;edit.end=.4;edit.normalize=true;edit.fadeIn=.02;edit.fadeOut=.03;edit.loopBlend=.02;edit.cue="effects.test";
            lib.edit(first.source(),edit);
            check(lib.scan().cues().get("effects.test").getFirst().seconds()<.31,"persistent segment processing");
            Files.delete(lib.assets.resolve(first.source()));
            check(!lib.scan().issues().isEmpty(),"missing mapping reported");
        }
    }

    static void recovery() throws Exception {
        Path root=Files.createTempDirectory("dca-recovery-");
        try {
            var lib=new Library(root.resolve("library"));lib.layout();
            Path source=root.resolve("Flight Preview.wav");
            byte[] samples=new byte[8820];
            var format=new javax.sound.sampled.AudioFormat(44100,16,1,true,false);
            try(var audio=new javax.sound.sampled.AudioInputStream(new java.io.ByteArrayInputStream(samples),format,samples.length/2)){
                javax.sound.sampled.AudioSystem.write(audio,javax.sound.sampled.AudioFileFormat.Type.WAVE,source.toFile());
            }
            var issues=new ArrayList<String>();
            Path invalid=root.resolve("notes.txt");Files.writeString(invalid,"notes");
            lib.importFiles(List.of(invalid,source,source),issues);
            var first=lib.scan(issues);
            check(first.clips().size()==1&&first.issues().size()==1&&first.issues().get(0).contains("notes.txt"),
                    "mixed drag-and-drop continues after rejection and deduplicates copies");
            var clip=first.clips().get(0);
            check(Library.suggest("dragons/night_fury/flight/dive_loop.mp3","Test Drive").equals("night_fury.flight.whistle"),
                    "a dragon folder selects the dive effect even for a known song title");
            check(Library.suggest("dragons/night_fury/attacks/fury_bolt/release.mp3","release").equals("night_fury.attacks.fury_bolt.release"),
                    "loose plasma files retain their attack stage");
            check(Library.suggest("dragons/night_fury/attacks/fury_bolt/release/My Blast.mp3","My Blast").equals("night_fury.attacks.fury_bolt.release"),
                    "existing stage folders allow arbitrary filenames");
            var assigned=new Library.Edit();assigned.cue="night_fury.flight.dive_loop";lib.edit(clip.source(),assigned);
            var restarted=new Library(lib.root).scan();
            var dive=restarted.pick("night_fury.flight.whistle",new Random(0));
            check(dive!=null&&dive.channels()==1&&lib.edits().get(clip.source()).cue.equals(assigned.cue),
                    "existing saved dive assignments resolve on restart without rewriting the mapping");
            Files.delete(dive.pcm());
            check(restarted.pick("night_fury.flight.whistle",new Random(0))==null,
                    "missing converted audio leaves the gameplay fallback available");
            Path mappings=lib.config.resolve("mappings.json");
            Files.writeString(mappings,"{");
            var recovered=lib.scan();
            check(recovered.clips().size()==1&&recovered.issues().get(0).contains("mappings.json")
                    &&Files.readString(mappings).equals("{"),"malformed mappings preserve the source file and leave catalogue usable");
            Files.delete(mappings);
            var invalidEdit=new Library.Edit();invalidEdit.start=5;invalidEdit.end=1;
            lib.edit(clip.source()+"#01-invalid",invalidEdit);
            var validEdit=new Library.Edit();validEdit.cue="music.flight";validEdit.title=null;validEdit.album=null;
            lib.edit(clip.source()+"#02-healthy",validEdit);
            var variants=lib.scan();
            check(variants.clips().size()==2&&variants.issues().size()==1&&variants.cues().containsKey("music.flight"),
                    "bad segment is isolated from healthy variants and null labels fall back");
            Path tags=clip.pcm().resolveSibling(clip.pcm().getFileName().toString().replace(".pcm",".json"));
            Files.writeString(tags,"[null]");
            check(lib.scan().clips().size()==2,"broken cache metadata leaves recordings playable");
            Files.write(clip.pcm(),new byte[]{1});
            check(lib.scan().clips().size()==2&&Files.size(clip.pcm())>1,"misaligned PCM cache is rebuilt");
            Path settings=lib.config.resolve("settings.json");Files.writeString(settings,"{");
            issues.clear();
            var defaults=Settings.load(settings,issues);
            try(var entries=Files.list(lib.config)){
                Path backup=entries.filter(file->file.getFileName().toString().startsWith("settings-invalid-")).findFirst().orElseThrow();
                check(defaults.on("enabled")&&issues.size()==1&&Files.readString(backup).equals("{"),
                        "malformed settings recover to defaults and preserve the original");
            }
        } finally {
            try(var files=Files.walk(root)){
                for(Path file:files.sorted(Comparator.reverseOrder()).toList())Files.delete(file);
            }
        }
    }
}


