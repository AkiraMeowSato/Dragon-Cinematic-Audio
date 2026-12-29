package personal.dragonaudio;
import java.nio.file.*;
import java.util.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.sounds.SoundManager;
import org.lwjgl.util.tinyfd.TinyFileDialogs;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

final class Console extends Screen {
    final DragonClient app;final Screen parent;
    int tab,page,section,selection=-1,species;String self;int x,w,rows;String feedback="";
    final String[] sections={"General","Flight","Voices","Ambience","Combat","Music","Species"};
    static final String[] groups={
        "enabled master intensity performance debug attack_charge_bar",
        "dive_whistle whistle_volume wind fast_wind dive whistle wingbeats maneuvers",
        "voices voice_variety voice_frequency emotions player_voices conversations social_frequency max_conversations social_intensity",
        "ambience wildlife insects cave_sounds distant_dragons environment environmental_wind",
        "plasma fire electrical abilities impact explosion keep_plasma_layer natural_variation match_loudness",
        "music music_volume built_in_songs autoplay contextual reunion music_frequency shuffle repeat crossfade_seconds music_gap_seconds reunion_cooldown_minutes now_playing"};
    static final Set<String> switches=Set.of("enabled","performance","debug","attack_charge_bar","environmental_wind","emotions","player_voices","conversations","plasma","fire","electrical","abilities","music","autoplay","contextual","reunion","shuffle","repeat","now_playing","built_in_songs","dive_whistle","keep_plasma_layer","match_loudness");
    static final List<String> presets=List.of("Cinematic HTTYD","Movie Authentic","Peaceful Sanctuary","Epic Flying","Performance");
    EditBox map;
    Library.Index displayedIndex;
    boolean displayedBusy;
    Console(DragonClient app,Screen parent){super(Component.literal("Dragon Cinematic Audio"));this.app=app;this.parent=parent;}
    private static final Map<String,String> NAMES=Map.of("built_in_songs","Mix built-in songs with mine","dive_whistle","Fury dive whistle","whistle_volume","Whistle volume",
        "whistle","Dive rush","dive","Dive intensity","keep_plasma_layer","Plasma under my sounds","natural_variation","Pitch variation on my sounds","match_loudness","Match my files' loudness");
    static Component t(String s){return Component.literal(s);}
    static String label(String k){String named=NAMES.get(k);if(named!=null)return named;String s=k.replace('_',' ').replace('.',' ');return Character.toUpperCase(s.charAt(0))+s.substring(1);}
    void button(int left,int y,int width,String name,Runnable action){addRenderableWidget(Button.builder(t(name),b->action.run()).bounds(left,y,width,19).build());}
    void refresh(){rebuildWidgets();}
    protected void init(){
        displayedIndex=app.index;displayedBusy=app.busy;
        w=Math.min(490,width-24);x=(width-w)/2;
        String[] tabs={"Soundtrack","Library","Dragons","Settings","HUD"};for(int i=0;i<tabs.length;i++){int n=i;button(x+i*w/tabs.length,29,w/tabs.length-2,(i==tab?"• ":"")+tabs[i],()->{tab=n;selection=-1;page=0;refresh();});}
        if(tab==0)player();else if(tab==1)library();else if(tab==2)dragons();else if(tab==3)settings();else hud();
        button(x+w-58,height-23,58,"Done",this::onClose);
    }
    @Override public void tick(){
        if(displayedIndex!=app.index||displayedBusy!=app.busy){
            if(displayedIndex!=app.index){selection=-1;if(!feedback.contains(" now picks from ")&&!feedback.startsWith("Pack"))feedback=summary(displayedIndex,app.index);}
            refresh();
        }
    }
    void player(){
        int y=86,unit=w/4;String[] controls={"Previous",app.score.paused?"Resume":"Play / pause","Next","Reunion"};
        Runnable[] actions={()->app.score.next(true),app.score::pause,()->app.score.next(false),()->app.score.reunion(true)};
        for(int i=0;i<4;i++){int n=i;button(x+i*unit,y,unit-2,controls[i],()->{actions[n].run();refresh();});}
        button(x,y+22,w/2-2,app.cfg.reunionTitle,()->{app.cfg.reunionTitle=app.cfg.reunionTitle.startsWith("For ")?"Stoick Finds Beauty":"For the Dancing and the Dreaming";app.save();refresh();});
        button(x+w/2,y+22,w/2-2,"Automatic music · "+(app.cfg.on("autoplay")?"On":"Off"),()->{app.cfg.toggle("autoplay");app.save();refresh();});
        slider("music_volume",x,y+44,w-2);
        button(x,y+67,w/2-2,"+ Add songs…",this::browse);
        button(x+w/2,y+67,w/2-2,"Choose a song…",this::chooseSong);
        list(app.score.playlist(),y+89,false);
    }
    void chooseSong(){
        var options=new ArrayList<Picker.Option>();
        for(var c:app.score.playlist())options.add(new Picker.Option(c.title()+"  ·  "+MOODS.getOrDefault(c.cue().substring(6),label(c.cue().substring(6))),()->app.score.play(c,true,0),null));
        minecraft.setScreen(new Picker(this,"Songs","Search by title or moment",options,null));
    }
    void library(){
        button(x,54,w/5-2,"+ Add files…",this::browse);
        button(x+w/5,54,w/5-2,"Sound packs…",this::packs);
        button(x+w*2/5,54,w/5-2,app.busy?"Reading…":"Rescan",()->app.scan(null,false));
        button(x+w*3/5,54,w/5-2,"Open folder",()->app.io.execute(()->net.minecraft.Util.getPlatform().openFile(app.library.assets.toFile())));
        button(x+w*4/5,54,w/5-2,"Report ("+app.index.issues().size()+")",()->app.io.execute(()->net.minecraft.Util.getPlatform().openFile(app.library.config.resolve("library-report.json").toFile())));
        list(app.index.clips(),94,true);
        if(selection>=0&&selection<app.index.clips().size()){
            var clip=app.index.clips().get(selection);int y=height-69;
            button(x,y,w/4-2,"Use as song…",()->chooseMood(clip));
            button(x+w/4,y,w/4-2,"Use for dragon…",()->chooseDragon(clip));
            map=addRenderableWidget(new EditBox(font,x+w/2,y,w/2-58,19,t("Event or music context")));map.setMaxLength(160);map.setValue(clip.cue());
            button(x+w-56,y,54,"Assign",()->{
                String cue=map.getValue().strip().toLowerCase(Locale.ROOT);
                if(cue.equals("dive_loop")||cue.equals("dive_end")){
                    feedback="Include the dragon, e.g. night_fury.flight."+cue;return;
                }
                if(!cue.matches("[a-z0-9_]+(\\.[a-z0-9_]+)*")){feedback="Use an event name such as music.flight";return;}
                if(app.busy)return;
                assign(clip,cue);
            });
        }
    }
    void assign(Library.Clip clip,String cue){
        app.scan(issues->{var e=app.library.edits().get(clip.source());
            if(e==null)e=new Library.Edit();e.cue=cue;app.library.edit(clip.source(),e);},false);
    }
    static final Map<String,String> MOODS=new LinkedHashMap<>();
    static{
        String[] names={"any","Any time","exploration","Exploring","flight","Flying","first_flight","Taking off","fast_flight","Flying fast","high_altitude","Flying high",
            "combat","Battle","danger","Low health","bonding","Bonding with a dragon","sanctuary","Several dragons resting","relaxing","A dragon resting nearby",
            "conversation","Dragons talking","night","Night","underground","Caves","emotional_reunion","Reunion"};
        for(int i=0;i<names.length;i+=2)MOODS.put(names[i],names[i+1]);
    }
    /** Turns an event name into words a player would use. */
    static String use(String cue){
        if(cue.equals("unassigned"))return "not used yet";
        if(cue.startsWith("music."))return "song: "+MOODS.getOrDefault(cue.substring(6),label(cue.substring(6)));
        return label(cue.replaceFirst("^custom\\.","").replace(".vocalizations.","."));
    }
    static String summary(Library.Index before,Library.Index after){
        var known=new HashSet<String>();for(var c:before.clips())known.add(c.source());
        var added=after.clips().stream().filter(c->!known.contains(c.source())).toList();
        if(known.isEmpty()||added.isEmpty())return "";
        return added.size()==1?"Added "+added.getFirst().title()+" · "+use(added.getFirst().cue()):"Added "+added.size()+" recordings. Click one to change when it plays.";
    }
    void chooseMood(Library.Clip clip){
        if(app.busy)return;
        var options=new ArrayList<Picker.Option>();
        MOODS.forEach((id,name)->options.add(new Picker.Option(name,()->assign(clip,"music."+id),null)));
        options.add(new Picker.Option("Don't play this",()->assign(clip,"unassigned"),null));
        minecraft.setScreen(new Picker(this,clip.title(),"When should this song play?",options,null));
    }
    void chooseDragon(Library.Clip clip){
        var options=new ArrayList<Picker.Option>();
        for(var p:Profiles.BY_ID.values())for(var slot:Swaps.slots(p))
            options.add(new Picker.Option(label(p.folder())+" · "+slot.label(),()->swap(p,slot.key(),"clip:"+clip.source()),null,
                ()->mixed(p,slot,"clip:"+clip.source()),()->mix(p,slot,"clip:"+clip.source())));
        minecraft.setScreen(new Picker(this,clip.title(),"Click the dragon sound to replace, or + to mix this in with others",options,null));
    }
    void swap(Profiles.Species p,String key,String value){
        if(value==null)app.cfg.swaps.remove(p.owner()+"."+key);else app.cfg.swaps.put(p.owner()+"."+key,value);
        remember(p);app.save();
    }
    /** The mix a player built for one call. Borrowed voices do not count. */
    private String own(Profiles.Species p,Swaps.Slot slot){return app.cfg.swaps.get(p.owner()+"."+slot.key());}
    /** Keeps a single dragon in the list while it has sounds of its own, so it can be found when it is far away. */
    private void remember(Profiles.Species p){
        if(p.self()==null)return;
        boolean used=java.util.stream.Stream.concat(app.cfg.swaps.keySet().stream(),app.cfg.levels.keySet().stream()).anyMatch(k->k.startsWith(p.self()+"."));
        if(!used)app.cfg.dragons.remove(p.self());
        else app.cfg.dragons.put(p.self(),p.folder()+"\n"+name(p));
    }
    /** Dragons nearby that are the player's or have a name, and those that already have their own sounds. */
    private Map<String,String> single(){
        var found=new LinkedHashMap<String,String>();
        for(var a:app.scene.actors.values())if(a.d==app.scene.mount||a.d.hasCustomName()||a.d.isTame()&&a.d.isOwnedBy(minecraft.player))
            found.put(a.p.self(),a.p.folder()+"\n"+(a.d.hasCustomName()?a.d.getCustomName().getString():"Your "+label(a.p.folder())));
        app.cfg.dragons.forEach(found::putIfAbsent);
        return found;
    }
    private String name(Profiles.Species p){
        String known=p.self()==null?null:single().get(p.self());
        return known==null?label(p.folder()):known.substring(known.indexOf('\n')+1);
    }
    /** The species on screen, or the single dragon picked from it. */
    private Profiles.Species shown(){
        var p=List.copyOf(Profiles.BY_ID.values()).get(species);
        return self==null?p:p.only(self);
    }
    /** For one dragon, and next to a borrowed voice, the original has to be asked for by name. */
    private String original(Profiles.Species p,Swaps.Slot slot){
        boolean inherits=p.self()!=null||app.cfg.swaps.containsKey(p.folder()+".*")||slot.key().matches("(breath|ability)_(start|end)");
        return inherits?Swaps.original(slot):null;
    }
    private boolean mixed(Profiles.Species p,Swaps.Slot slot,String sound){return Swaps.pool(own(p,slot)).contains(sound);}
    private void mix(Profiles.Species p,Swaps.Slot slot,String sound){swap(p,slot.key(),mixture(p,slot,sound));}
    private String mixture(Profiles.Species p,Swaps.Slot slot,String sound){
        String now=own(p,slot),next=Swaps.toggle(now,sound,slot);
        boolean left=next==null&&!(Swaps.pool(now).size()==1&&Swaps.pool(now).contains(sound));
        return left?original(p,slot):next;
    }
    private Picker.Option sound(Profiles.Species p,Swaps.Slot slot,String name,String value,Library.Clip clip,String event){
        return new Picker.Option(name,()->swap(p,slot.key(),value.equals(Swaps.original(slot))?original(p,slot):value),()->preview(clip,event),()->mixed(p,slot,value),()->mix(p,slot,value));
    }
    void dragons(){
        var all=List.copyOf(Profiles.BY_ID.values());var p=shown();
        button(x,54,22,"‹",()->{self=null;species=Math.floorMod(species-1,all.size());page=0;refresh();});
        button(x+24,54,w/2-50,font.plainSubstrByWidth(p.self()==null?label(p.folder())+"  ▾":"Only "+name(p)+"  ▾",w/2-58),()->{
            var options=new ArrayList<Picker.Option>();
            single().forEach((id,about)->{
                String folder=about.substring(0,about.indexOf('\n'));int n=folders().indexOf(folder);
                if(n>=0)options.add(new Picker.Option("Only "+about.substring(about.indexOf('\n')+1)+"  ("+label(folder)+")",()->{species=n;self=id;page=0;},null));
            });
            for(int i=0;i<all.size();i++){int n=i;options.add(new Picker.Option("Every "+label(all.get(i).folder()),()->{species=n;self=null;page=0;},null));}
            minecraft.setScreen(new Picker(this,"Dragons","Choose a species, or one of your own dragons nearby",options,null));
        });
        button(x+w/2-24,54,22,"›",()->{self=null;species=(species+1)%all.size();page=0;refresh();});
        String donor=app.cfg.swaps.get(p.owner()+".*");
        button(x+w/2,54,w/2-2,"Whole voice: "+(donor==null?p.self()==null?"own":"like the others":donor.equals(Swaps.BABY)?"baby dragon":label(donor)),()->{
            var options=new ArrayList<Picker.Option>();
            options.add(new Picker.Option(p.self()==null?"Its own voice":"Same as every "+label(p.folder()),()->swap(p,"*",null),null));
            options.add(new Picker.Option("Baby "+label(p.folder()),()->swap(p,"*",Swaps.BABY),()->preview(null,Swaps.hatchling(p.folder(),"idle").substring(6))));
            for(var other:all)if(!other.folder().equals(p.folder()))options.add(new Picker.Option(label(other.folder()),()->swap(p,"*",other.folder()),()->preview(null,other.sounds().get("idle"))));
            minecraft.setScreen(new Picker(this,name(p)+" voice","Make it a baby, or borrow every call from another dragon",options,null));
        });
        var slots=List.copyOf(Swaps.slots(p));int per=Math.max(1,(height-94-30)/21),pages=(slots.size()+per-1)/per;page=Math.clamp(page,0,pages-1);
        for(int i=page*per;i<Math.min(slots.size(),(page+1)*per);i++){
            var slot=slots.get(i);int y=94+i%per*21;String value=Swaps.stored(app.cfg,p,slot);
            boolean own=app.cfg.swaps.containsKey(p.owner()+"."+slot.key())||app.cfg.levels.containsKey(p.owner()+"."+slot.key());
            boolean dropped=Swaps.raw(app.cfg,p,slot)==null&&slot.key().matches("(breath|ability)_(start|end)")&&Swaps.replaced(app,p,slot.key().replaceAll("_.*","_loop"));
            String shown=dropped?"none, your sound covers it":value==null?Swaps.eventName(slot.sound()):Swaps.describe(app,value);
            button(x,y,w-174,font.plainSubstrByWidth((value==null?"":"• ")+slot.label()+": "+shown,w-186),()->chooseSound(p,slot));
            level(p,slot,x+w-172,y,74);
            button(x+w-96,y,44,"Play",()->{
                var choice=Swaps.pick(app,p,slot,value);
                float loud=Swaps.level(app.cfg,p,slot.key());
                if(choice==null)preview(null,slot.sound(),loud);else if(!choice.silent())preview(choice.clip(),choice.event(),loud);
            });
            var reset=Button.builder(t("Reset"),b->{app.cfg.levels.remove(p.owner()+"."+slot.key());swap(p,slot.key(),null);refresh();}).bounds(x+w-50,y,48,19).build();
            reset.active=own;addRenderableWidget(reset);
        }
        if(pages>1)navigation(pages);
        button(x+112,height-23,Math.min(150,w-174),"What did I just hear?",this::recent);
    }
    private static List<String> folders(){return Profiles.BY_ID.values().stream().map(Profiles.Species::folder).toList();}
    /** Volume of one dragon sound, from silent to twice as loud. */
    private void level(Profiles.Species p,Swaps.Slot slot,int left,int y,int width){
        addRenderableWidget(new AbstractSliderButton(left,y,width,19,t(""),Swaps.level(app.cfg,p,slot.key())/2){
            {updateMessage();}
            private int percent(){int v=(int)Math.round(value*40)*5;return v;}
            protected void updateMessage(){setMessage(t(percent()+"%"));}
            protected void applyValue(){
                if(percent()==100&&p.self()==null)app.cfg.levels.remove(p.owner()+"."+slot.key());
                else app.cfg.levels.put(p.owner()+"."+slot.key(),percent()/100.0);
            }
            public void onRelease(double a,double b){super.onRelease(a,b);remember(p);app.save();refresh();}
        });
    }
    /** The last sounds and where they came from. Clicking one opens the place to change it. */
    void recent(){
        var options=new ArrayList<Picker.Option>();long now=System.currentTimeMillis();
        for(var entry:app.heard.recent()){
            var p=entry.species;var slot=p==null||entry.key==null||!p.sounds().containsKey(entry.key)?null:Swaps.slot(p,p.sounds().get(entry.key));
            String setting=Heard.setting(entry.event);
            // An untouched sound is named after its place already.
            boolean plain=slot!=null&&slot.sound().equals(entry.event);
            String who=p==null?"":label(p.folder())+(slot==null?"":" · "+slot.label())+(plain?"":": ");
            long ago=(now-entry.at)/1000;
            options.add(new Picker.Option(who+(plain?"":entry.name)+"  ("+entry.origin+")"+(entry.count>1?" ×"+entry.count:"")+"  "+(ago<60?ago+" s":ago/60+" min"),()->{
                if(slot!=null){
                    // Keep one dragon's own sounds apart from its species.
                    var target=p.self()!=null&&app.cfg.dragons.containsKey(p.self())?p:Profiles.BY_ID.values().stream().filter(o->o.folder().equals(p.folder())).findFirst().orElseThrow();
                    species=folders().indexOf(p.folder());self=target.self();page=0;chooseSound(target,slot);
                }else if(setting!=null){tab=3;page=0;section=Arrays.asList(sections).indexOf(setting);}
                else feedback=entry.name+" comes from "+entry.origin+", not from a dragon this mod changes.";
            },()->preview(entry.clip,entry.event)));
        }
        String hint=options.isEmpty()?"Nothing yet. Close this, wait for the sound, then come back.":"Newest first. Click a sound to change it.";
        minecraft.setScreen(new Picker(this,"What did I just hear?",hint,options,null));
    }
    void packs(){
        if(app.busy){feedback="Still reading files. Try again in a moment.";return;}
        var options=new ArrayList<Picker.Option>();
        options.add(new Picker.Option("Save my dragon sounds as a pack",()->export(false),null));
        options.add(new Picker.Option("Save everything, songs too",()->export(true),null));
        options.add(new Picker.Option("Use a pack…",this::browse,null));
        if(Files.exists(app.library.config.resolve("before-pack.json")))options.add(new Picker.Option("Undo the last pack",app::undoPack,null));
        options.add(new Picker.Option("Open the packs folder",()->app.io.execute(()->net.minecraft.Util.getPlatform().openFile(app.library.packs().toFile())),null));
        minecraft.setScreen(new Picker(this,"Sound packs","One file with your dragon sounds. Send it to a friend, or drop theirs here.",options,this::onFilesDrop));
    }
    private void export(boolean songs){
        feedback="Saving the pack…";
        app.export(songs,result->{feedback=result;if(minecraft.screen==this)refresh();});
    }
    void chooseSound(Profiles.Species p,Swaps.Slot slot){
        var options=new ArrayList<Picker.Option>();
        options.add(sound(p,slot,"Original: "+Swaps.eventName(slot.sound()),Swaps.original(slot),null,slot.sound()));
        options.add(new Picker.Option("Silent",()->swap(p,slot.key(),"silent"),null));
        // What is already in the mix comes first, so it is easy to take out again.
        for(String value:Swaps.pool(own(p,slot))){
            var choice=Swaps.read(app,value);
            if(!value.equals("silent")&&!value.equals(Swaps.original(slot)))
                options.add(sound(p,slot,"In use: "+Swaps.describe(app,value),value,choice==null?null:choice.clip(),choice==null?slot.sound():choice.event()));
        }
        for(var clip:app.index.clips())options.add(sound(p,slot,"Your file: "+clip.title(),"clip:"+clip.source(),clip,null));
        // Dragon sounds first, then animals and monsters, then everything else that is installed.
        minecraft.getSoundManager().getAvailableSounds().stream()
            .filter(id->!id.getPath().equals("stream")&&!id.getPath().startsWith("music")&&!id.equals(SoundManager.INTENTIONALLY_EMPTY_SOUND_LOCATION))
            .sorted(Comparator.<net.minecraft.resources.ResourceLocation>comparingInt(id->id.getNamespace().equals("bookofdragons")?0
                :id.getNamespace().equals("dragon_cinematic_audio")?1:id.getPath().startsWith("entity.")?2:3).thenComparing(id->id.toString()))
            .forEach(id->options.add(sound(p,slot,Swaps.eventName(id.toString())+"  ("+id.getNamespace()+")","event:"+id,null,id.toString())));
        minecraft.setScreen(new Picker(this,name(p)+" · "+slot.label(),"Click a sound to use it, or + to mix several. You can drop files here too.",options,files->useFiles(p,slot,files)));
    }
    /** Imports files and adds them all to a dragon sound in a single step. */
    void useFiles(Profiles.Species p,Swaps.Slot slot,List<Path> files){
        if(app.busy){feedback="Still reading files. Try again in a moment.";return;}
        feedback="";
        app.scan(issues->{
            var added=new ArrayList<String>();
            for(var file:Library.expand(files))try{
                String source=app.library.importFile(file);
                if(!app.library.edits().containsKey(source)){
                    var e=new Library.Edit();e.cue="custom."+p.folder()+"."+slot.key();app.library.edit(source,e);
                }
                added.add("clip:"+source);
            }catch(Exception ex){issues.add(file.getFileName()+": "+ex.getMessage());}
            if(!added.isEmpty())net.minecraft.client.Minecraft.getInstance().execute(()->{
                swap(p,slot.key(),Swaps.with(own(p,slot),added,slot));
                int count=Swaps.pool(own(p,slot)).size();
                feedback=count>1?label(slot.key())+" now picks from "+count+" sounds":"";
                if(minecraft!=null&&minecraft.screen==this)refresh();
            });
        },false);
    }
    void preview(Library.Clip clip,String event){preview(clip,event,1);}
    void preview(Library.Clip clip,String event,float loud){
        stopPreview();
        preview=app.mixer.start(clip,event,SoundSource.NEUTRAL,null,Vec3.ZERO,true,false,Mixer.PREVIEW,.7f,1,0,DragonVoice.Tone.PLAIN,1,false,loud);
    }
    void stopPreview(){if(preview!=null)app.mixer.cut(preview);preview=null;}
    /** The system file window blocks, so it runs beside the game. macOS only allows it on the main thread. */
    void browse(){
        if(browsing)return;browsing=true;
        Runnable ask=()->{
            String picked=null;
            try{picked=TinyFileDialogs.tinyfd_openFileDialog("Add songs or sounds","",null,null,true);}
            catch(Throwable unavailable){minecraft.execute(()->feedback="Could not open a file window. Drop files onto this screen instead.");}
            String result=picked;
            minecraft.execute(()->{browsing=false;if(result!=null&&!result.isEmpty())onFilesDrop(Arrays.stream(result.split("\\|")).map(Path::of).toList());});
        };
        if(net.minecraft.Util.getPlatform()==net.minecraft.Util.OS.OSX)ask.run();
        else{var thread=new Thread(ask,"Dragon audio file window");thread.setDaemon(true);thread.start();}
    }
    boolean browsing;
    void list(List<Library.Clip> items,int y,boolean edit){
        rows=Math.max(1,(height-y-(edit?76:46))/21);int pages=Math.max(1,(items.size()+rows-1)/rows);
        page=Math.clamp(page,0,pages-1);
        for(int i=page*rows;i<Math.min(items.size(),(page+1)*rows);i++){
            var c=items.get(i);int n=i;
            String text=edit?(i==selection?"› ":"")+c.title()+"  ·  "+use(c.cue()):c.title()+"  ·  "+MOODS.getOrDefault(c.cue().substring(6),label(c.cue().substring(6)));
            button(x,y+(i%rows)*21,w-2,font.plainSubstrByWidth(text,w-12),()->{
                selection=n;if(!edit||c.music())app.score.play(c,true,0);
                else preview(c,null);
                if(edit)refresh();
            });
        }
        if(pages>1)navigation(pages);
    }
    Mixer.Voice preview;
    void navigation(int pages){
        button(x,height-23,42,"‹",()->{page=Math.floorMod(page-1,pages);refresh();});
        button(x+44,height-23,64,(page+1)+"/"+pages+"  ›",()->{page=(page+1)%pages;refresh();});
    }
    void hud(){
        String[] keys={"attack_charge_bar","ability_cooldown_timer","now_playing","debug"};
        String[] titles={"Attack charge bar","Ability cooldown timer","Now playing","Debug overlay"};
        for(int i=0;i<keys.length;i++){
            String key=keys[i];
            button(x,55+i*22,w,titles[i]+" · "+(app.cfg.on(key)?"On":"Off"),()->{
                app.cfg.toggle(key);app.save();refresh();
            });
        }
    }
    void settings(){
        button(x,55,w/2-2,sections[section]+"  ›",()->{section=(section+1)%sections.length;page=0;refresh();});
        button(x+w/2,55,w/2-2,app.cfg.preset+"  ›",()->{app.cfg.preset(presets.get((presets.indexOf(app.cfg.preset)+1)%presets.size()));app.save();refresh();});
        var keys=new ArrayList<String>();if(section<groups.length)keys.addAll(List.of(groups[section].split(" ")));
        else for(var p:Profiles.BY_ID.values()){keys.add(p.folder()+".volume");keys.add(p.folder()+".frequency");}
        int per=Math.max(1,(height-111)/23)*2,pages=(keys.size()+per-1)/per;page=Math.clamp(page,0,pages-1);
        for(int i=page*per;i<Math.min(keys.size(),(page+1)*per);i++){
            String k=keys.get(i);int j=i%per,left=x+j%2*w/2,y=81+(j/2)*23;
            if(switches.contains(k))button(left,y,w/2-3,label(k)+" · "+(app.cfg.on(k)?"On":"Off"),()->{app.cfg.toggle(k);app.save();refresh();});
            else slider(k,left,y,w/2-3);
        }
        if(pages>1)navigation(pages);
    }
    void slider(String k,int left,int y,int width){
        int max=Settings.limit(k);
        addRenderableWidget(new AbstractSliderButton(left,y,width,19,t(""),app.cfg.get(k)/max){
            {updateMessage();}
            protected void updateMessage(){setMessage(t(label(k)+"  "+(max==1?Math.round(value*100)+"%":String.valueOf(Math.round(value*max)))));}
            protected void applyValue(){app.cfg.values.put(k,max==1?value:(double)Math.round(value*max));}
            public void onRelease(double a,double b){super.onRelease(a,b);app.save();}
        });
    }
    public void onFilesDrop(List<Path> files){
        feedback="";tab=1;page=0;selection=-1;
        var packs=files.stream().filter(Packs::isPack).toList();var rest=files.stream().filter(f->!Packs.isPack(f)).toList();
        if(!packs.isEmpty()&&app.busy)feedback="Still reading files. Drop the pack again in a moment.";
        else if(!packs.isEmpty())app.use(packs.get(packs.size()-1),result->{feedback=result;if(minecraft!=null&&minecraft.screen==this)refresh();});
        if(!rest.isEmpty())app.add(rest);
        if(minecraft.screen==this)refresh();
    }
    @Override public void renderBackground(GuiGraphics graphics,int mouseX,int mouseY,float partialTick){
        graphics.fill(0,0,width,height,0xe51b2025);
    }
    public void render(GuiGraphics g,int mx,int my,float dt){
        super.render(g,mx,my,dt);
        g.drawString(font,"Dragon Cinematic Audio",x,9,0xffecdaba);g.drawString(font,"",x,20,0);
        if(tab==0){
            var score=app.score;String title=score.track==null?"Soundtrack idle":score.track.title();
            g.drawString(font,font.plainSubstrByWidth(title,w),x,54,0xfff3ecd8);
            String line=label(score.context)+(score.track==null?"":"    "+time(score.elapsed/20)+" / "+time((int)score.track.seconds())+"    "+score.track.album());
            g.drawString(font,font.plainSubstrByWidth(line,w),x,66,0xffa3ccc4);g.fill(x,79,x+w,81,0xff375355);
            if(score.track!=null)g.fill(x,79,x+(int)(w*Math.clamp(score.elapsed/(20*score.track.seconds()),0,1)),81,0xffecd6a4);
        }else if(tab==1||tab==2){
            String line=app.busy?app.library.progress:!feedback.isEmpty()?feedback:tab==2?self!=null?"These sounds are only for this one dragon.":"Click a sound to replace it. Click the dragon's name to pick just one of yours.":"Drop songs, folders or sound packs here · "+app.status;
            g.drawString(font,font.plainSubstrByWidth(line,w),x,78,0xffb2cec6);
        }
    }
    static String time(int seconds){return String.format(Locale.ROOT,"%d:%02d",seconds/60,seconds%60);}
    public boolean isPauseScreen(){return false;}
    public void onClose(){
        stopPreview();
        if(minecraft.level==null){app.score.reset();app.mixer.clear();}
        app.save();minecraft.setScreen(parent);
    }
}
