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
import net.magister.liberanimalium.network.FaunaExpressionEventMessage;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;

public final class DragonClient {
    static DragonClient instance;
    final Library library=new Library(FMLPaths.CONFIGDIR.get().resolve("dragon_cinematic_audio"));
    final ExecutorService io=Executors.newSingleThreadExecutor(r->{Thread t=new Thread(r,"Dragon audio library");t.setDaemon(true);return t;});
    private final ChargeHud chargeHud=new ChargeHud();
    Settings cfg=new Settings();Library.Index index=Library.Index.empty();
    final Mixer mixer=new Mixer();final Scene scene=new Scene(this);final Score score=new Score(this);final Ambience ambience=new Ambience(this);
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
    void save(){
        String data=Settings.JSON.toJson(cfg);io.execute(()->{try{Settings.atomic(library.config.resolve("settings.json"),data);}catch(Exception e){LogUtils.getLogger().warn("Saving dragon audio settings",e);}});
    }
    private record IncomingImpact(int due,Profiles.Species species,String attack,Vec3 position,double distance,String surface) {}
    private final List<IncomingImpact> incoming=new ArrayList<>();
    void reset(){incoming.clear();ambience.clear();CooldownHud.clear();chargeHud.clear();score.reset();mixer.clear();scene.clear();level=null;}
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
    public static boolean managesDive(net.minecraft.world.entity.Entity dragon){
        var player=Minecraft.getInstance().player;
        return instance!=null && instance.cfg.on("enabled") && player!=null && (player.getVehicle()==dragon ||
                (instance.scene.actors.containsKey(dragon.getId())&&player.distanceToSqr(dragon)<=32*32));
    }
    void sound(PlaySoundEvent ev){
        var s=ev.getSound();if(s==null||s instanceof Mixer.Voice||!cfg.on("enabled"))return;
        if(s.getSource()==SoundSource.MUSIC&&(score.voice!=null||score.landingTicks>0&&cfg.on("music")&&cfg.on("autoplay"))&&s.getLocation().getNamespace().equals("minecraft")){ev.setSound(null);return;}
        String id=s.getLocation().toString();
        // Some dragons speak with vanilla sounds. Those are claimed only when a dragon made them.
        boolean borrowed=!s.getLocation().getNamespace().equals("bookofdragons");
        if(borrowed&&!Swaps.BORROWED.contains(id))return;
        var body=s instanceof personal.dragonaudio.mixin.FollowingVoiceAccess voice
                && voice.dca$body() instanceof net.magister.bookofdragons.entity.base.dragon.DragonBase dragon?dragon:null;
        var pos=new Vec3(s.getX(),s.getY(),s.getZ());String event=s.getLocation().getPath();
        boolean flap=event.equals("small_flap")||event.equals("medium_flap")||event.equals("large_flap");
        if(!flap&&body==null&&(s instanceof TickableSoundInstance||s.isLooping()||borrowed&&s.isRelative()))return;
        var c=borrowed?null:index.pick("native."+event,Mixer.RNG);
        Scene.Actor nearest=null;double best=25;
        if(body!=null&&!flap){scene.track(body);nearest=scene.actors.get(body.getId());}
        else for(var a:scene.actors.values()){
            double dist=a.d.distanceToSqr(pos),limit=borrowed?2.2+3*a.travel.length():5;
            if(dist<best&&dist<limit*limit&&a.p.sounds().containsValue(id)&&(!borrowed||a.d.getSoundSource()==s.getSource())){nearest=a;best=dist;}
        }
        if(borrowed&&(nearest==null||body==null&&scene.rival(s.getLocation(),pos,best)))return;
        if(flap && body!=null){
            var dragon=body;
            if(dragon.isFlying()&&!Scene.poweredWings(dragon,scene.actors.get(dragon.getId()))){ev.setSound(null);return;}
            if(Minecraft.getInstance().player!=null&&dragon.distanceToSqr(Minecraft.getInstance().player)<=52*52){
                scene.track(dragon);nearest=scene.actors.get(dragon.getId());
            }else nearest=null;
        }
        if(flap && nearest!=null){
            if((nearest.d.isFlying()&&!Scene.poweredWings(nearest.d,nearest))||scene.gain(nearest,"wingbeats",1)==0){ev.setSound(null);return;}
            if(Minecraft.getInstance().player!=null)scene.wingbeat(nearest,mixer.clock);
        }
        if(nearest!=null&&scene.managesSleep(nearest,id)){ev.setSound(null);return;}
        var slot=nearest==null?null:Swaps.slot(nearest.p,id);
        var swap=nearest==null?null:Swaps.find(this,nearest.p,slot);
        if(swap!=null){
            if(swap.silent()){ev.setSound(null);return;}
            c=swap.clip();
        }
        String channel=flap?"wingbeats":"voices";
        if(nearest!=null&&c==null&&swap==null){
            if(flap)c=scene.asset(nearest,"flight.wingbeat");
            else for(var entry:nearest.p.sounds().entrySet())if(entry.getValue().equals(id)){
                c=scene.asset(nearest,"vocalizations."+entry.getKey());if(c!=null)break;
            }
        }
        boolean roar=event.endsWith("_roar")||slot!=null&&slot.key().equals("roar");
        boolean vocal=slot!=null&&Swaps.vocal(slot.key());
        float tint=vocal?scene.tint(nearest):1;
        var tone=vocal?scene.tone(nearest):DragonVoice.Tone.PLAIN;
        if(c==null&&swap==null&&nearest!=null&&event.equals("nightfury_fire")&&scene.customNativeLaunch(nearest)){
            ev.setSound(null);return;
        }
        var client=Minecraft.getInstance();
        boolean blocked=(nearest!=null||roar) && !flap && !s.isRelative() && cfg.on("environmental_wind")
                && client.player!=null && client.player.distanceToSqr(pos)<=30*30 && SpatialAudio.blocked(client.player,pos);
        if(flap&&nearest!=null&&c==null&&swap==null){scene.rememberFlap(nearest,s);return;}
        boolean changed=c!=null||swap!=null||blocked||tint!=1||tone!=DragonVoice.Tone.PLAIN;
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
        var voice=mixer.start(c,swap!=null?swap.event():id,s.getSource(),follow,pos,s.isRelative(),false,60,
                Clamp.value(Math.min(1,s.getVolume())*gain*(blocked?.42f:1),0f,1f),s.getPitch()*tint*(blocked?.81f:1),0,
                tone,Math.max(1,s.getVolume()),swap==null&&c==null);
        if(voice!=null){if(flap&&nearest!=null)scene.rememberFlap(nearest,voice);ev.setSound(null);}
    }
    private static boolean uses(Swaps.Slot slot,String key){return slot!=null&&slot.key().equals(key);}
    public static void expression(FaunaExpressionEventMessage msg){
        var app=instance;if(app==null||!app.cfg.on("enabled")||!app.cfg.on("emotions"))return;
        var a=app.scene.actors.get(msg.entityId());if(a==null||app.mixer.clock<a.nextCall)return;
        String cue="expression."+msg.key().toLowerCase(Locale.ROOT).replace(':','.').replace('/','.');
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
        String key=id+"@"+Math.round(pos.x)+","+Math.round(pos.y)+","+Math.round(pos.z);
        int now=app.mixer.clock;if(app.scene.impacts.getOrDefault(key,-20)>now-6)return;app.scene.impacts.put(key,now);
        for(var p:Profiles.BY_ID.values())if(p.attack().equals(id.getPath())){
            if(!app.cfg.on(switch(id.getPath()){case "fury_bolt"->"plasma";case "lightning_beam"->"electrical";default->"fire";}))return;
            boolean plasma=id.getPath().equals("fury_bolt");
            String surface=plasma?SpatialAudio.impactSurface(player.level(),pos):"air";
            int delay=plasma?AudioEffects.impactDelayTicks(distance):0;
            var hit=new IncomingImpact(now+delay,p,id.getPath(),pos,distance,surface);
            if(delay==0)app.playImpact(hit);
            else if(app.incoming.size()<32)app.incoming.add(hit);
            break;
        }
    }
    private void playImpact(IncomingImpact hit){
        var p=hit.species;
        boolean plasma=hit.attack.equals("fury_bolt");
        double clarity=plasma?AudioEffects.impactClarity(hit.distance):1;
        for(String stage:List.of("impact","dissipation")){
                var c=index.pick(p.folder()+".attacks."+hit.attack+"."+stage,Mixer.RNG);
                float volume=(float)(cfg.get("master")*cfg.get("impact")*cfg.get("explosion")*cfg.get(p.folder()+".volume")*(stage.equals("impact")?.78:.32));
                String fallback = null;
                float pitch = 1;
                if(plasma){
                    boolean crack=stage.equals("impact");
                    if(!crack){
                        var specific=index.pick(p.folder()+".attacks.fury_bolt.dissipation."+hit.surface,Mixer.RNG);
                        if(specific!=null)c=specific;
                    }
                    fallback=crack?"dragon_cinematic_audio:plasma_crack":"dragon_cinematic_audio:plasma_"+hit.surface;
                    volume *= (float)(crack?clarity:.46+.54*clarity);
                    pitch=(float)(.80+.20*clarity);
                }
                mixer.start(c,fallback,SoundSource.NEUTRAL,null,hit.position,false,false,88,volume,pitch,0);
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
