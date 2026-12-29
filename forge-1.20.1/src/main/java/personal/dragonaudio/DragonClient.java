package personal.dragonaudio;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import com.mojang.logging.LogUtils;
import org.lwjgl.glfw.GLFW;
import net.minecraft.client.*;
import net.minecraft.client.resources.sounds.TickableSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModContainer;
import net.minecraftforge.fml.loading.FMLPaths;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.client.event.*;
import net.minecraftforge.client.event.sound.PlaySoundEvent;
import net.minecraftforge.client.ConfigScreenHandler;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.magister.liberanimalium.attack.entity.AttackProjectileEntity;
import net.magister.liberanimalium.attack.client.particle.AttackParticleOptions;
import net.magister.liberanimalium.attack.AttackManager;
import net.magister.liberanimalium.attack.data.VisualEmitter;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;

public final class DragonClient {
    static DragonClient instance;
    final Library library=new Library(FMLPaths.CONFIGDIR.get().resolve("dragon_cinematic_audio"));
    final ExecutorService io=Executors.newSingleThreadExecutor(r->{Thread t=new Thread(r,"Dragon audio library");t.setDaemon(true);return t;});
    private final ChargeHud chargeHud=new ChargeHud();
    Settings cfg=new Settings();Library.Index index=Library.Index.empty();
    final Mixer mixer=new Mixer();final Scene scene=new Scene(this);final Score score=new Score(this);final Ambience ambience=new Ambience(this);final Heard heard=new Heard();
    private final List<Path> queued=new ArrayList<>();
    Object level;boolean initialized,busy;String status="Opening library";
    final String[] names={"player","reunion","pause","next","previous","debug"};
    final KeyMapping[] keys=new KeyMapping[names.length];
    public DragonClient(IEventBus mod,ModContainer container){
        instance=this;mod.addListener(this::keys);
        container.registerExtensionPoint(ConfigScreenHandler.ConfigScreenFactory.class,()->new ConfigScreenHandler.ConfigScreenFactory((client,parent)->new Console(this,parent)));
        var events=MinecraftForge.EVENT_BUS;events.addListener(this::tick);events.addListener(this::sound);events.addListener(this::overlay);events.addListener(this::join);
        events.addListener((ClientPlayerNetworkEvent.LoggingOut e)->reset());
    }
    void keys(RegisterKeyMappingsEvent e){
        int[] defaults={GLFW.GLFW_KEY_F8,GLFW.GLFW_KEY_F9,GLFW.GLFW_KEY_UNKNOWN,GLFW.GLFW_KEY_UNKNOWN,GLFW.GLFW_KEY_UNKNOWN,GLFW.GLFW_KEY_UNKNOWN};
        for(int i=0;i<keys.length;i++){keys[i]=new KeyMapping("key.dca."+names[i],defaults[i],"key.categories.dragon_cinematic_audio");e.register(keys[i]);}
    }
    interface Job{void run(List<String> issues)throws Exception;}
    void scan(Job job,boolean initial){
        if(busy)return;busy=true;library.progress="Reading recordings";
        io.execute(()->{
            try{
                library.layout();Settings settings=null;
                Path path=library.config.resolve("settings.json");
                var issues=new ArrayList<String>();
                if(initial&&Files.exists(path))settings=Settings.load(path,issues);
                if(job!=null)try{job.run(issues);}
                catch(Exception ex){issues.add("Import or mapping failed: "+ex.getMessage());}
                var fresh=library.scan(issues);Settings loaded=settings;
                Settings.atomic(library.config.resolve("library-report.json"),Settings.JSON.toJson(fresh.issues()));
                Minecraft.getInstance().execute(()->{if(loaded!=null)cfg=loaded.repair();index=fresh;busy=false;status=fresh.clips().size()+(fresh.clips().size()==1?" recording":" recordings")+(fresh.issues().isEmpty()?"":" · "+fresh.issues().get(0));});
            }catch(Exception ex){LogUtils.getLogger().warn("Dragon audio library",ex);Minecraft.getInstance().execute(()->{busy=false;status="Library: "+ex.getMessage();});}
        });
    }
    /** Imports now, or right after the scan that is already running. */
    void add(List<Path> files){
        if(busy)queued.addAll(files);
        else scan(issues->library.importFiles(files,issues),false);
    }
    void export(boolean songs,java.util.function.Consumer<String> done){
        var snapshot=Settings.JSON.fromJson(Settings.JSON.toJson(cfg),Settings.class).repair();var clips=index;
        io.execute(()->{
            String result;
            try{
                String name=(songs?"dragon sounds and songs ":"dragon sounds ")+java.time.LocalDateTime.now().format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH-mm"))+".zip";
                Packs.write(library.packs().resolve(name),library,clips,snapshot,songs);
                net.minecraft.Util.getPlatform().openFile(library.packs().toFile());
                result="Pack saved: "+name;
            }catch(Exception ex){result="Pack not saved. "+ex.getMessage();}
            String shown=result;Minecraft.getInstance().execute(()->done.accept(shown));
        });
    }
    private record Undo(Map<String,String> swaps,Map<String,Double> levels){}
    /** Adds a pack's sounds. Dragon sounds the pack does not mention stay as they are. */
    void use(Path pack,java.util.function.Consumer<String> done){
        String before=Settings.JSON.toJson(new Undo(cfg.swaps,cfg.levels));
        scan(issues->{
            try{
                var result=Packs.read(pack,library,issues);
                Settings.atomic(library.config.resolve("before-pack.json"),before);
                Minecraft.getInstance().execute(()->{
                    cfg.swaps.putAll(result.swaps());cfg.levels.putAll(result.levels());save();
                    done.accept("Pack added: "+result.swaps().size()+" dragon sound"+(result.swaps().size()==1?"":"s")+", "+result.files()+" file"+(result.files()==1?"":"s")+". You can undo it under Sound packs.");
                });
            }catch(Exception ex){
                issues.add(pack.getFileName()+": "+ex.getMessage());
                Minecraft.getInstance().execute(()->done.accept("Pack not used. "+ex.getMessage()));
            }
        },false);
    }
    void undoPack(){
        Path file=library.config.resolve("before-pack.json");
        try{
            var old=Settings.JSON.fromJson(Files.readString(file),Undo.class);
            if(old==null||old.swaps()==null||old.levels()==null)return;
            cfg.swaps=new TreeMap<>(old.swaps());cfg.levels=new TreeMap<>(old.levels());save();Files.deleteIfExists(file);
        }catch(Exception ex){LogUtils.getLogger().warn("Undoing a sound pack",ex);}
    }
    void save(){
        String data=Settings.JSON.toJson(cfg);io.execute(()->{try{Settings.atomic(library.config.resolve("settings.json"),data);}catch(Exception e){LogUtils.getLogger().warn("Saving dragon audio settings",e);}});
    }
    private record IncomingImpact(int due,Profiles.Species species,String attack,Vec3 position,double distance,String surface) {}
    private final List<IncomingImpact> incoming=new ArrayList<>();
    void reset(){incoming.clear();heard.clear();ambience.clear();CooldownHud.clear();chargeHud.clear();score.reset();mixer.clear();scene.clear();level=null;}
    void tick(TickEvent.ClientTickEvent ev){
        if(ev.phase!=TickEvent.Phase.END)return;
        var mc=Minecraft.getInstance();
        if(!initialized){initialized=true;scan(null,true);}
        if(!busy&&!queued.isEmpty()){var files=List.copyOf(queued);queued.clear();add(files);}
        if(level!=mc.level){reset();level=mc.level;}
        if(mc.player==null||mc.level==null){
            if(!cfg.on("enabled")){if(!mixer.voices.isEmpty()||score.track!=null)reset();return;}
            mixer.limit=cfg.on("performance")?10:22;
            if(!mixer.voices.isEmpty()||score.track!=null){mixer.tick();score.tickMenu();}
            return;
        }
        if(mc.screen==null&&keys[0]!=null){
            if(keys[0].consumeClick())mc.setScreen(new Console(this,null));
            if(keys[1].consumeClick())score.reunion(true);
            if(keys[2].consumeClick())score.pause();if(keys[3].consumeClick())score.next(false);if(keys[4].consumeClick())score.next(true);
            if(keys[5].consumeClick()){cfg.toggle("debug");save();}
        }
        if(mc.isPaused())return;
        if(cfg.on("enabled"))CooldownHud.tick(mc);else CooldownHud.clear();
        if(cfg.on("enabled")&&cfg.on("attack_charge_bar"))chargeHud.tick(mc);else chargeHud.clear();
        if(!cfg.on("enabled")){if(!mixer.voices.isEmpty()||score.track!=null||!scene.actors.isEmpty()||!incoming.isEmpty())reset();return;}
        mixer.limit=cfg.on("performance")?10:22;mixer.tick();scene.tick();ambience.tick(scene.motion);
        incoming.removeIf(hit->{if(hit.due>mixer.clock)return false;if(cfg.on("plasma"))playImpact(hit);return true;});
    }
    void join(EntityJoinLevelEvent event){
        if(!event.getLevel().isClientSide()||event.getLevel()!=Minecraft.getInstance().level||!cfg.on("enabled"))return;
        if(event.getEntity() instanceof AttackProjectileEntity p&&scene.missiles.size()<40&&!scene.missiles.contains(p))scene.missiles.add(p);
    }
    /** Whether FAUNA should play this held sound itself. */
    public static boolean keepsChannel(net.minecraft.world.entity.LivingEntity entity,String key,boolean on){
        var app=instance;var dragon=app==null||!entity.level().isClientSide()?null:Dragon.of(entity);
        if(dragon==null)return on;
        return !app.scene.channel(dragon,key,on&&app.cfg.on("enabled"))&&on;
    }
    public static boolean managesDive(net.minecraft.world.entity.Entity dragon){
        var player=Minecraft.getInstance().player;
        return instance!=null && instance.cfg.on("enabled") && player!=null && (!instance.cfg.on("dive_whistle") || player.getVehicle()==dragon ||
                (instance.scene.actors.containsKey(dragon.getId())&&player.distanceToSqr(dragon)<=32*32));
    }
    void sound(PlaySoundEvent ev){
        var s=ev.getSound();if(s==null||s instanceof Mixer.Voice||!cfg.on("enabled"))return;
        replace(ev,s);
        if(ev.getSound()==s)original(s);
    }
    /** Notes a sound this mod left alone, so the player can see where it came from. */
    private void original(net.minecraft.client.resources.sounds.SoundInstance s){
        if(Minecraft.getInstance().level==null)return;
        String id=s.getLocation().toString();boolean dragons=s.getLocation().getNamespace().equals("bookofdragons");
        if(!dragons&&(!s.getLocation().getPath().startsWith("entity.")||s.getLocation().getPath().matches("entity\\.player\\..*|.*\\.step")))return;
        var body=s instanceof personal.dragonaudio.mixin.FollowingVoiceAccess voice?Dragon.of(voice.dca$body()):null;
        Profiles.Species species=body!=null?Dragon.self(body):null;
        if(species==null&&(dragons||Swaps.BORROWED.contains(id))){
            var pos=new Vec3(s.getX(),s.getY(),s.getZ());
            var near=scene.speaker(id,pos,!dragons,s.getSource());
            if(near!=null&&(dragons||!scene.rival(s.getLocation(),pos,near.d.distanceToSqr(pos))))species=near.p;
            else if(dragons)species=Swaps.only(id);
        }
        var slot=species==null?null:Swaps.slot(species,id);
        heard.note(species,slot==null?null:slot.key(),null,id);
    }
    private void replace(PlaySoundEvent ev,net.minecraft.client.resources.sounds.SoundInstance s){
        if(s.getSource()==SoundSource.MUSIC&&(score.voice!=null||score.landingTicks>0&&cfg.on("music")&&cfg.on("autoplay"))&&s.getLocation().getNamespace().equals("minecraft")){ev.setSound(null);return;}
        String id=s.getLocation().toString();
        if(id.equals("minecraft:entity.generic.explode")){
            var at=new Vec3(s.getX(),s.getY(),s.getZ());var shooter=scene.shooter(at);
            if(shooter==null)return;
            if(scene.blast(shooter,at)){ev.setSound(null);return;}
            float slot=Swaps.level(cfg,shooter,"blast");
            if(slot!=1){
                ev.setSound(null);s.resolve(Minecraft.getInstance().getSoundManager());
                mixer.start(null,id,s.getSource(),null,at,false,false,60,Math.min(1,s.getVolume()),s.getPitch(),0,DragonVoice.Tone.PLAIN,Math.max(1,s.getVolume()),true,slot);
                heard.tag(shooter,"blast");
            }
            return;
        }
        // Some dragons speak with vanilla sounds. Those are claimed only when a dragon made them.
        boolean borrowed=!s.getLocation().getNamespace().equals("bookofdragons");
        if(borrowed&&!Swaps.BORROWED.contains(id))return;
        if(!borrowed&&Swaps.edge(this,id)){ev.setSound(null);return;}
        var body=s instanceof personal.dragonaudio.mixin.FollowingVoiceAccess voice?Dragon.of(voice.dca$body()):null;
        var pos=new Vec3(s.getX(),s.getY(),s.getZ());String event=s.getLocation().getPath();
        boolean flap=event.equals("small_flap")||event.equals("medium_flap")||event.equals("large_flap");
        if(!flap&&body==null&&(s instanceof TickableSoundInstance||s.isLooping()||borrowed&&s.isRelative()))return;
        var c=borrowed?null:index.pick("native."+event,Mixer.RNG);
        Scene.Actor nearest;
        if(body!=null&&!flap){scene.track(body);nearest=scene.actors.get(body.getId());}
        else nearest=scene.speaker(id,pos,borrowed,s.getSource());
        if(borrowed&&(nearest==null||body==null&&scene.rival(s.getLocation(),pos,nearest.d.distanceToSqr(pos))))return;
        if(flap && body!=null){
            var dragon=body;
            if(Dragon.flying(dragon)&&!Scene.poweredWings(dragon,scene.actors.get(dragon.getId()))){ev.setSound(null);return;}
            if(Minecraft.getInstance().player!=null&&dragon.distanceToSqr(Minecraft.getInstance().player)<=52*52){
                scene.track(dragon);nearest=scene.actors.get(dragon.getId());
            }else nearest=null;
        }
        if(flap && nearest!=null){
            if((Dragon.flying(nearest.d)&&!Scene.poweredWings(nearest.d,nearest))||scene.gain(nearest,"wingbeats",1)==0){ev.setSound(null);return;}
            if(Minecraft.getInstance().player!=null)scene.wingbeat(nearest,mixer.clock);
        }
        if(nearest!=null&&scene.managesSleep(nearest,id)){ev.setSound(null);return;}
        // A call only one species makes is replaced even when the dragon itself is out of sight.
        var species=nearest!=null?nearest.p:Swaps.only(id);
        var slot=species==null?null:Swaps.slot(species,id);
        boolean charging=nearest!=null&&uses(slot,"charge");
        // Charging sounds repeat every second. A chosen one plays through instead.
        if(charging&&nearest.chargeVoice!=null&&mixer.voices.contains(nearest.chargeVoice)&&Swaps.replaced(this,species,"charge")){ev.setSound(null);return;}
        var swap=species==null?null:Swaps.find(this,species,slot);
        if(swap!=null){
            // From here on the original stays quiet, whatever happens to its replacement.
            ev.setSound(null);
            if(swap.silent())return;
            c=swap.clip();
        }
        float own=slot==null?1:Swaps.level(cfg,species,slot.key());
        if(own<=0){ev.setSound(null);return;}
        String channel=flap?"wingbeats":"voices";
        if(nearest!=null&&c==null&&swap==null){
            if(flap)c=scene.asset(nearest,"flight.wingbeat");
            else for(var entry:nearest.p.sounds().entrySet())if(entry.getValue().equals(id)){
                c=scene.asset(nearest,"vocalizations."+entry.getKey());if(c!=null)break;
            }
        }
        boolean roar=event.endsWith("_roar")||slot!=null&&slot.key().equals("roar");
        boolean vocal=slot!=null&&Swaps.vocal(slot.key());
        float tint=vocal&&nearest!=null?scene.tint(nearest):1;
        var tone=vocal&&nearest!=null?scene.tone(nearest):DragonVoice.Tone.PLAIN;
        if(c==null&&swap==null&&nearest!=null&&(event.equals("nightfury_fire")||event.equals("lightfury_fire"))&&scene.customNativeLaunch(nearest)){
            ev.setSound(null);return;
        }
        var client=Minecraft.getInstance();
        boolean blocked=(nearest!=null||roar) && !flap && !s.isRelative() && cfg.on("environmental_wind")
                && client.player!=null && client.player.distanceToSqr(pos)<=30*30 && SpatialAudio.blocked(client.player,pos);
        if(flap&&nearest!=null&&c==null&&swap==null&&own==1){scene.rememberFlap(nearest,s);return;}
        boolean changed=c!=null||swap!=null||own!=1||blocked||tint!=1||tone!=DragonVoice.Tone.PLAIN;
        if(!changed && !roar)return;
        s.resolve(client.getSoundManager());
        if(c==null && s.getSound()==net.minecraft.client.sounds.SoundManager.EMPTY_SOUND)return;
        if(roar && client.player!=null){
            float level=nearest==null?(float)(cfg.get("master")*cfg.get("voices")):scene.gain(nearest,"voices",1);
            scene.roarSpace(c,swap!=null?swap.event():id,pos,Math.min(1,s.getVolume()*level),s.getPitch()*tint);
        }
        if(!changed)return;
        float gain=nearest==null?(float)(cfg.get("master")*cfg.get(channel)):scene.gain(nearest,channel,1);
        // Loud calls carry further. Following calls stay on the dragon, except the last one, which outlives it.
        var follow=body!=null&&!flap&&!uses(slot,"death")?body:null;
        // A chosen sound plays as it was recorded. The original's own pitch and level only suit the original.
        float pitch=swap!=null?scene.vary():s.getPitch(),level=swap!=null?Math.max(.7f,Math.min(1,s.getVolume())):Math.min(1,s.getVolume());
        var voice=mixer.start(c,swap!=null?swap.event():id,s.getSource(),follow,pos,s.isRelative(),false,swap!=null?86:60,
                Clamp.value(level*gain*(blocked?.42f:1),0f,1f),pitch*tint*(blocked?.81f:1),0,
                tone,Math.max(1,s.getVolume()),swap==null&&c==null,own);
        if(voice!=null&&species!=null)heard.tag(species,slot==null?null:slot.key());
        if(charging&&swap!=null)nearest.chargeVoice=voice;
        if(voice!=null){if(flap&&nearest!=null)scene.rememberFlap(nearest,voice);ev.setSound(null);}
    }
    private static boolean uses(Swaps.Slot slot,String key){return slot!=null&&slot.key().equals(key);}
    public static void expression(int entity,String key){
        var app=instance;if(app==null||!app.cfg.on("enabled")||!app.cfg.on("emotions"))return;
        var a=app.scene.actors.get(entity);if(a==null||app.mixer.clock<a.nextCall)return;
        String cue="expression."+key.toLowerCase(Locale.ROOT).replace(':','.').replace('/','.');
        if(app.scene.say(a,cue,null,"voices",.65,55)!=null)a.nextCall=app.mixer.clock+24;
    }
    public static void impact(ClientboundLevelParticlesPacket packet){
        var app=instance;if(app==null||!app.cfg.on("enabled")||!(packet.getParticle() instanceof AttackParticleOptions opt))return;
        var id=opt.getAttackId();if(!id.getNamespace().equals("bookofdragons"))return;
        var def=AttackManager.getInstance().getAttack(id);int i=opt.getEmitterIndex();
        if(def==null||i<0||i>=def.emitters().size()||!(def.emitters().get(i) instanceof VisualEmitter v)||!v.isImpactAnchored())return;
        var pos=new Vec3(packet.getX(),packet.getY(),packet.getZ());var player=Minecraft.getInstance().player;
        if(player==null||player.distanceToSqr(pos)>72*72)return;
        double distance=Math.sqrt(player.distanceToSqr(pos));
        // One hit shows as several bursts, a little apart from each other.
        int now=app.mixer.clock,quiet=Dragon.plasma(id.getPath())?10:6;double spread=Dragon.plasma(id.getPath())?6:1;
        app.scene.impacts.removeIf(h->h.tick()<now-12);
        if(app.scene.impacts.stream().anyMatch(h->h.attack().equals(id)&&h.tick()>now-quiet&&h.at().distanceToSqr(pos)<spread*spread))return;
        app.scene.impacts.add(new Scene.Hit(id,pos,now));
        for(var p:Profiles.BY_ID.values())if(p.attack().equals(id.getPath())){
            if(!app.cfg.on(switch(id.getPath()){case "fury_bolt","light_fury_bolt"->"plasma";case "lightning_beam"->"electrical";default->"fire";}))return;
            boolean plasma=Dragon.plasma(id.getPath());
            String surface=plasma?SpatialAudio.impactSurface(player.level(),pos):"air";
            int delay=plasma?AudioEffects.impactDelayTicks(distance):0;
            var hit=new IncomingImpact(now+delay,p,id.getPath(),pos,distance,surface);
            if(delay==0)app.playImpact(hit);
            else if(app.incoming.size()<32)app.incoming.add(hit);
            break;
        }
    }
    private void playImpact(IncomingImpact hit){
        // The shot itself knows which dragon fired it, the impact only knows the species.
        var shooter=scene.shooter(hit.position);
        var p=shooter!=null&&shooter.folder().equals(hit.species.folder())?shooter:hit.species;
        if(scene.blast(p,hit.position)&&!(Dragon.plasma(hit.attack)&&cfg.on("keep_plasma_layer")))return;
        boolean plasma=Dragon.plasma(hit.attack);
        double clarity=plasma?AudioEffects.impactClarity(hit.distance):1;
        for(String stage:List.of("impact","dissipation")){
                var c=index.pick(p.folder()+".attacks."+hit.attack+"."+stage,Mixer.RNG);
                float volume=(float)(cfg.get("master")*cfg.get("impact")*cfg.get("explosion")*cfg.get(p.folder()+".volume")*(stage.equals("impact")?.78:.32));
                String fallback = null;
                float pitch = 1;
                if(plasma){
                    boolean crack=stage.equals("impact");
                    if(!crack){
                        var specific=index.pick(p.folder()+".attacks."+hit.attack+".dissipation."+hit.surface,Mixer.RNG);
                        if(specific!=null)c=specific;
                    }
                    fallback=crack?"dragon_cinematic_audio:plasma_crack":"dragon_cinematic_audio:plasma_"+hit.surface;
                    volume *= (float)(crack?clarity:.46+.54*clarity);
                    pitch=(float)(.80+.20*clarity);
                }
                mixer.start(c,fallback,SoundSource.NEUTRAL,null,hit.position,false,false,88,volume,pitch,0,DragonVoice.Tone.PLAIN,1,false,Swaps.level(cfg,p,"blast"));
                heard.tag(p,"blast");
        }
        if(hit.distance<=24)score.duckFor(26);
    }
    void overlay(RenderGuiEvent.Post e){
        var mc=Minecraft.getInstance();if(mc.player==null||mc.options.hideGui)return;
        var g=e.getGuiGraphics();int y=8;
        if(cfg.on("enabled")&&cfg.on("ability_cooldown_timer"))CooldownHud.render(mc,g);
        if(cfg.on("enabled")&&cfg.on("attack_charge_bar"))chargeHud.render(mc,g,e.getPartialTick());
        if(cfg.on("debug")){
            String[] lines={"Dragon Cinematic Audio",scene.species+" · "+scene.motion.state,
                String.format(Locale.ROOT,"%.1f blocks/s   Dive %.0f%%",scene.motion.speed*20,scene.motion.intensity*100),
                "Ability "+scene.ability+"   Music "+score.context,"Conversations "+scene.talks.size()+"   Voices "+mixer.voices.size()+"   Layers "+mixer.loops.size(),
                "Library "+index.clips().size()+"   Issues "+index.issues().size()};
            for(String line:lines){g.fill(5,y-1,12+mc.font.width(line),y+10,0xbe10232b);g.drawString(mc.font,line,9,y,0xffe8f1ea);y+=12;}
        }
        if(cfg.on("now_playing")&&score.notice>0&&score.track!=null)g.drawCenteredString(mc.font,"♪ "+score.track.title(),g.guiWidth()/2,g.guiHeight()-63,0xffe6dbc1);
    }
}
