package personal.dragonaudio;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

final class Score {
    final DragonClient app;
    Library.Clip track; Mixer.Voice voice, outgoing;
    final Deque<Library.Clip> history=new ArrayDeque<>();
    String context="exploration",candidate="exploration";
    int stable,elapsed,gap=120,duck,notice,selection;
    private float sceneGain = .78f;
    long reunionAfter; boolean paused,manual,firstPlayed,pending;
    Score(DragonClient app){this.app=app;}
    private static Library.Clip theme(String id, String title, String context, double seconds) {
        return new Library.Clip("dragon_cinematic_audio:" + id, "music." + context, title,
                "Dragon Cinematic Audio", null, 1, Math.round(seconds * 44100), 1);
    }
    static final List<Library.Clip> THEMES = List.of(
            theme("music/fjord_morning", "Fjord Morning", "exploration", 92.8),
            theme("music/moss_and_stone", "Moss and Stone", "exploration", 88.6),
            theme("music/the_long_shore", "The Long Shore", "exploration", 106.6),
            theme("music/first_leap", "First Leap", "first_flight", 91.9),
            theme("music/above_the_isles", "Above the Isles", "flight", 71.8),
            theme("music/windward", "Windward", "flight", 91.2),
            theme("music/tailwind", "Tailwind", "fast_flight", 82.2),
            theme("music/roof_of_the_sky", "Roof of the Sky", "high_altitude", 81.9),
            theme("music/open_hand", "Open Hand", "bonding", 70.1),
            theme("music/hollow_of_wings", "Hollow of Wings", "sanctuary", 117.5),
            theme("music/low_embers", "Low Embers", "relaxing", 79.6),
            theme("music/small_talk", "Small Talk", "conversation", 80.0),
            theme("music/iron_tide", "Iron Tide", "combat", 74.6),
            theme("music/shield_wall", "Shield Wall", "combat", 89.9),
            theme("music/cracked_shield", "Cracked Shield", "danger", 83.8),
            theme("music/northern_lights", "Northern Lights", "night", 86.8),
            theme("music/deep_stone", "Deep Stone", "underground", 95.5),
            theme("quiet_cove", "Quiet Cove", "exploration", 16), theme("open_sky", "Open Sky", "flight", 16),
            theme("storm_front", "Storm Front", "combat", 16));
    /** Where to look when nothing fits a moment exactly. */
    static final Map<String,String> BROADER = Map.of("first_flight","flight","high_altitude","flight","fast_flight","flight",
            "night","exploration","underground","exploration");
    private Library.Clip lastPicked;
    static List<Library.Clip> builtIn(String ctx) {
        for (String c = ctx; c != null; c = BROADER.get(c)) {
            String cue = "music." + c;
            var found = THEMES.stream().filter(t -> t.cue().equals(cue)).toList();
            if (!found.isEmpty()) return found;
        }
        return ctx.equals("exploration") ? List.of() : builtIn("exploration");
    }
    /** Songs that fit a moment. An empty list asks for the player's general songs instead. */
    static List<Library.Clip> candidates(Map<String,List<Library.Clip>> cues, String ctx, boolean mix) {
        var pool = new ArrayList<Library.Clip>();
        for (String c = ctx; c != null && pool.isEmpty(); c = BROADER.get(c))
            pool.addAll(cues.getOrDefault("music." + c, List.of()));
        pool.addAll(cues.getOrDefault("music.any", List.of()));
        if (pool.isEmpty() && !mix && cues.containsKey("music.exploration")) return pool;
        if (pool.isEmpty() || mix) pool.addAll(builtIn(ctx));
        return pool;
    }
    List<Library.Clip> playlist(){
        var local=app.index.clips().stream().filter(Library.Clip::music).toList();
        if(local.isEmpty())return THEMES;
        if(!app.cfg.on("built_in_songs"))return local;
        var both=new ArrayList<>(local);both.addAll(THEMES);return both;
    }
    void message(String s){if(Minecraft.getInstance().player!=null)Minecraft.getInstance().player.displayClientMessage(Component.literal(s),true);}
    boolean choose(String ctx){
        var pool=new ArrayList<>(candidates(app.index.cues(),ctx,app.cfg.on("built_in_songs")));
        if(pool.isEmpty())return false;
        boolean shuffle=app.cfg.on("shuffle");
        if(shuffle&&pool.size()>1)pool.remove(lastPicked);
        lastPicked=pool.get(shuffle?Mixer.RNG.nextInt(pool.size()):Math.floorMod(selection++,pool.size()));
        play(lastPicked,false,0);if(ctx.equals("first_flight"))firstPlayed=true;return true;
    }
    int landingTicks;
    boolean justLanded;
    void afterLanding(){
        landingTicks=80;
        justLanded=true;
        if(voice==null && app.cfg.on("music") && app.cfg.on("autoplay"))
            Minecraft.getInstance().getMusicManager().stopPlaying();
    }
    void duckFor(int ticks){duck=Math.max(duck,ticks);}
    void tickMenu(){
        if(!app.cfg.on("music")){if(track!=null)stop();return;}
        if(pending)startSelected();
        else if(voice!=null&&!paused)advanceVoice(true);
    }
    boolean advanceVoice(boolean allowRepeat){
        elapsed++;
        voice.target=(float)(app.cfg.get("music_volume")*app.cfg.get("master")*sceneGain);
        if(elapsed<=6||app.mixer.voices.contains(voice))return true;
        var old=track;track=null;voice=null;
        if(allowRepeat&&app.cfg.on("repeat"))play(old,manual,0);
        else gap=(int)(20*app.cfg.get("music_gap_seconds"));
        return false;
    }
    void tick(String observed, boolean nearSleeper){
        justLanded=false;
        boolean settling=landingTicks>0;
        if(settling)landingTicks--;
        if(!app.cfg.on("music")){if(track!=null)stop();return;}
        if(!observed.equals(candidate)){candidate=observed;stable=0;}else stable++;
        if(stable>=(observed.equals("combat")||observed.equals("danger")?12:100))context=candidate;
        duck=Math.max(0,duck-1);notice=Math.max(0,notice-1);
        float target=settling?.035f:nearSleeper?.12f:duck>0?.27f:.78f;
        sceneGain+=(target-sceneGain)*(sceneGain>target?.34f:.09f);
        if(paused)return;
        if(pending){startSelected();return;}
        if(voice!=null){
            if(advanceVoice(manual||(!settling&&!nearSleeper))&&!settling&&!nearSleeper&&!manual&&elapsed>600&&context.equals("combat")&&!track.cue().equals("music.combat")&&app.cfg.on("autoplay")&&app.cfg.on("contextual"))choose("combat");
            return;
        }
        if(gap>0){gap--;return;}
        if(settling||nearSleeper||!app.cfg.on("autoplay")||app.mixer.clock%40!=0||Mixer.RNG.nextDouble()>=app.cfg.get("music_frequency"))return;
        String ctx=app.cfg.on("contextual")?context:"exploration";
        if(ctx.equals("sanctuary")&&stable>1200&&app.mixer.clock>=reunionAfter&&Mixer.RNG.nextDouble()<.065&&reunion(false))return;
        if(!choose(ctx))choose("exploration");
    }
    boolean reunion(boolean manual){
        if(!app.cfg.on("reunion"))return false;
        String title=Library.norm(app.cfg.reunionTitle);
        for(var c:app.index.cues().getOrDefault("music.emotional_reunion",List.of()))if(Library.norm(c.title()).contains(title)||Library.norm(c.source()).contains(title)){
            play(c,manual,0);reunionAfter=app.mixer.clock+(long)(1200*app.cfg.get("reunion_cooldown_minutes"));return true;
        }
        if(manual)message("Import "+app.cfg.reunionTitle+" into music/emotional_reunion");return false;
    }
    void play(Library.Clip clip,boolean chosen,int fromTick){
        play(clip,chosen,fromTick,true);
    }
    private void play(Library.Clip clip,boolean chosen,int fromTick,boolean remember){
        if(clip==null||!app.cfg.on("enabled")||!app.cfg.on("music"))return;
        if(remember&&track!=null&&!track.equals(clip)){history.addLast(track);if(history.size()>32)history.removeFirst();}
        track=clip;elapsed=clip.pcm()==null?0:fromTick;paused=false;notice=110;manual=chosen;pending=true;
    }
    private void startSelected(){
        pending=false;
        int fade=(int)(20*app.cfg.get("crossfade_seconds"));
        if(outgoing!=null){app.mixer.cut(outgoing);outgoing=null;}
        if(voice!=null&&app.mixer.voices.contains(voice)){
            if(fade>0){outgoing=voice;outgoing.fade(fade);}
            else app.mixer.cut(voice);
        }
        Minecraft.getInstance().getMusicManager().stopPlaying();
        boolean builtIn=track.pcm()==null;
        voice=app.mixer.start(builtIn?null:track,builtIn?track.source():null,SoundSource.MUSIC,null,Vec3.ZERO,true,false,100,.7f,1,elapsed*2205L);
        if(voice==null)track=null;
        else voice.step=.78f/Math.max(1,fade);
    }
    void pause(){
        if(paused&&track!=null)play(track,true,elapsed);
        else if(track!=null){clearVoices();pending=false;paused=true;}else next(false);
    }
    void next(boolean prev){
        if(!app.cfg.on("enabled")||!app.cfg.on("music"))return;
        if(prev&&!history.isEmpty()){play(history.removeLast(),true,0,false);return;}
        var all=playlist();if(all.isEmpty()){message("No soundtrack files imported");return;}
        int at=track==null?-1:all.indexOf(track);
        if(at<0){play(all.get(prev?all.size()-1:0),true,0);return;}
        int jump=prev?-1:1;
        if(!prev&&at>=0&&app.cfg.on("shuffle")&&all.size()>1)jump+=Mixer.RNG.nextInt(all.size()-1);
        play(all.get(Math.floorMod(at+jump,all.size())),true,0,!prev);
    }
    private void clearVoices(){
        if(voice!=null)app.mixer.cut(voice);
        if(outgoing!=null)app.mixer.cut(outgoing);
        voice=outgoing=null;
    }
    void stop(){clearVoices();track=null;pending=paused=false;elapsed=0;gap=120;}
    void reset(){stop();history.clear();stable=0;context=candidate="exploration";firstPlayed=false;reunionAfter=0;duck=landingTicks=0;justLanded=false;sceneGain=.78f;}
}
