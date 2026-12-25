package personal.dragonaudio;
import java.util.*;
import net.magister.bookofdragons.entity.base.dragon.DragonBase;
import net.magister.bookofdragons.entity.custom.dragon.*;
import net.magister.liberanimalium.chassis.FaunaBase;
import net.magister.liberanimalium.body.anim.binding.AnimSignalSync;
import net.magister.liberanimalium.body.state.FlightTells;
import net.magister.liberanimalium.fauna.api.PoseFlag;
import net.magister.liberanimalium.attack.entity.AttackProjectileEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

final class Scene {
    final DragonClient app;
    final Motion motion=new Motion();
    final Map<Integer,Actor> actors=new LinkedHashMap<>();
    final Set<AttackProjectileEntity> launched=Collections.newSetFromMap(new WeakHashMap<>());
    final List<AttackProjectileEntity> missiles=new ArrayList<>();
    final List<Exchange> talks=new ArrayList<>();
    final Map<String,Integer> impacts=new HashMap<>();
    DragonBase mount;
    Vec3 previous;
    float yaw;
    int nextManeuver,combat,bond,resting,flightTime,nextSleepAudio;
    boolean bank,roll,nearGround;
    private Mixer.Voice sleepingVoice;
    private final Deque<Reflection> reflections = new ArrayDeque<>(2);
    private record Reflection(int due, Library.Clip clip, String event, Vec3 position, float volume, float pitch) {}
    String ability="—",species="—";
    Scene(DragonClient app){this.app=app;}
    static class Actor {
        final DragonBase d;final Profiles.Species p;
        int cooldown,nextCall,lastAbility;float hp;boolean primed,breath,charge,special,sleep,eat,tame,near;
        String mood="idle"; boolean ordered;
        int secondaryCooldown = -1, nextSleep, sleepStage, nextSplash;
        boolean lightningActive; int lightningObservedAt = -1;
        Vec3 skimPosition, travel = Vec3.ZERO;
        double passRange = Double.NaN;
        int flybyUntil, nextFlyby, nextBeat, lastTipTick=-100, lastWingbeat=-100;
        final Motion nearbyDive=new Motion();
        final Wing left = new Wing(), right = new Wing();
        Mixer.Voice sleepVoice, wingVoice;
        boolean airborneFlap;
        int nativeLaunchTick=-100, projectileLaunchTick=-100;
        net.minecraft.client.resources.sounds.SoundInstance nativeFlap;
        Actor(DragonBase d,Profiles.Species p){this.d=d;this.p=p;hp=d.getHealth();}
    }
    private static final class Wing {
        Vec3 lastTip;
        double lastHeight;
        boolean descending, sprayed;
        void reset(){lastTip=null;descending=false;sprayed=false;}
    }
    static class Exchange {
        final Actor a,b;String mood;int turn,next;final int turns=Mixer.RNG.nextDouble()<.30?3:2;Mixer.Voice speaking;
        Exchange(Actor a,Actor b,String mood,int now){this.a=a;this.b=b;this.mood=mood;next=now;}
    }
    void clear(){
        for(var a:actors.values())rememberFlap(a,null);
        reflections.clear();sleepingVoice=null;mount=null;previous=null;actors.clear();missiles.clear();launched.clear();talks.clear();impacts.clear();motion.reset();
        ability=species="—";combat=bond=resting=flightTime=nextManeuver=nextSleepAudio=0;roll=bank=nearGround=false;
    }
    static Profiles.Species profile(Entity d){
        var key=BuiltInRegistries.ENTITY_TYPE.getKey(d.getType());
        return key!=null&&key.getNamespace().equals("bookofdragons")?Profiles.BY_ID.get(key.getPath()):null;
    }
    void track(DragonBase d){
        var p=profile(d);if(p!=null)actors.computeIfAbsent(d.getId(),id->new Actor(d,p));
    }
    float gain(Actor a,String channel,double scale){return (float)Clamp.value(scale*app.cfg.get(channel)*app.cfg.get("master")*app.cfg.get("intensity")*app.cfg.get(a.p.folder()+".volume"),0,1);}
    float tint(Actor a){return DragonVoice.pitch(a.d.getUUID(),app.cfg.get("voice_variety"));}
    DragonVoice.Tone tone(Actor a){return app.cfg.on("performance")?DragonVoice.Tone.PLAIN:DragonVoice.tone(a.d.getUUID(),app.cfg.get("voice_variety"));}
    /** A real animal closer to the sound than the dragon is the one that made it. */
    boolean rival(net.minecraft.resources.ResourceLocation sound,Vec3 at,double dragonDistance){
        String[] parts=sound.getPath().split("\\.");
        var type=parts.length>2&&parts[0].equals("entity")?BuiltInRegistries.ENTITY_TYPE.getOptional(sound.withPath(parts[1])).orElse(null)
                :net.minecraft.world.entity.EntityType.PLAYER;
        if(type==null)return false;
        double reach=Math.sqrt(dragonDistance)+.1;
        return !Minecraft.getInstance().level.getEntities((Entity)null,new net.minecraft.world.phys.AABB(at,at).inflate(reach),
                e->e.getType()==type&&e.distanceToSqr(at)<=dragonDistance+.01).isEmpty();
    }
    Library.Clip asset(Actor a,String cue){return app.index.pick(a.p.folder()+"."+cue,Mixer.RNG);}
    Mixer.Voice say(Actor a,String cue,String fallback,String channel,double volume,int priority){
        var c=asset(a,cue);String id=fallback==null?null:a.p.sounds().get(fallback);
        if (channel.equals("voices"))
            return vocal(a, c, id, gain(a,channel,volume), a.d.isBaby()?1.10f:1, priority, cue.endsWith(".roar"));
        return app.mixer.start(c,id,SoundSource.NEUTRAL,a.d,a.d.position(),false,false,priority,gain(a,channel,volume),a.d.isBaby()?1.10f:1,0);
    }
    void layer(Actor a,String cue,String generic,String fallback,String channel,double volume,double pitch,boolean relative,int priority){
        String key=a.d.getId()+(cue.equals("flight.whistle")&&!relative?"/nearby/":"/")+cue;
        var v=app.mixer.loops.get(key);
        Library.Clip clip;
        if(v!=null&&v.selectedFrom==app.index)clip=v.clip;
        else{
            clip=asset(a,cue);
            if(clip==null&&generic!=null)clip=app.index.pick(generic,Mixer.RNG);
            if(clip==null&&"flight.water_skim".equals(cue))clip=app.index.pick("environments.ocean",Mixer.RNG);
        }
        v=app.mixer.loop(key,clip,fallback,relative?null:a.d,relative,priority,gain(a,channel,volume),(float)pitch);
        if(v!=null)v.selectedFrom=app.index;
    }
    void tick(){
        var mc=Minecraft.getInstance();var player=mc.player;int now=app.mixer.clock;
        boolean lite=app.cfg.on("performance");int radius=lite?32:52;
        DragonBase rider=player.getVehicle() instanceof DragonBase d?d:null;
        if(rider!=mount){
            var old=mount==null?null:actors.get(mount.getId());
            if(old!=null&&old.wingVoice!=null&&old.wingVoice.isRelative()){
                old.wingVoice.fade(2);old.wingVoice=null;
            }
            mount=rider;previous=null;motion.reset();roll=bank=nearGround=false;flightTime=0;species="—";
        }
        if(now%(lite?20:10)==0||rider!=null&&!actors.containsKey(rider.getId())){
            var nearby=mc.level.getEntitiesOfClass(DragonBase.class,player.getBoundingBox().inflate(radius),d->d.isAlive()&&d.distanceToSqr(player)<radius*radius);
            nearby.sort(Comparator.comparingDouble(d->d.distanceToSqr(player)));
            if(nearby.size()>(lite?8:18))nearby=nearby.subList(0,lite?8:18);
            var keep=new HashSet<Integer>();for(var d:nearby){keep.add(d.getId());track(d);}
            if(rider!=null){keep.add(rider.getId());track(rider);}
            actors.values().removeIf(a -> {
                if (keep.contains(a.d.getId()) && !a.d.isRemoved()) return false;
                stopSleep(a);rememberFlap(a,null);
                return true;
            });
        }
        resting=0;
        for(var a:actors.values())if(!a.d.isRemoved()){observe(a,now);flybyAndWake(a,now);if(a.sleep||a.d.hasFaunaPose(PoseFlag.LOAFING)||a.d.getSyncedIsOrderedToSit())resting++;}
        if(rider!=null&&actors.containsKey(rider.getId()))flight(actors.get(rider.getId()),now);
        missiles.removeIf(p->p.isRemoved()||p.distanceToSqr(player)>72*72);
        for(var p:missiles)projectile(p);
        conversation(now);combat=Math.max(0,combat-1);bond=Math.max(0,bond-1);
        if(now%100==0)impacts.values().removeIf(t->t<now-8);
        String ctx=player.getHealth()<player.getMaxHealth()*.3?"danger":combat>0?"combat":motion.airborne?
            (!app.score.firstPlayed&&flightTime<800?"first_flight":motion.speed>1.15?"fast_flight":rider.getY()>130?"high_altitude":"flight"):
            bond>0?"bonding":resting>=3?"sanctuary":!talks.isEmpty()?"conversation":resting>0?"relaxing":app.ambience.underground?"underground":app.ambience.nightOutside?"night":"exploration";
        while (!reflections.isEmpty() && reflections.peekFirst().due <= now) {
            var echo = reflections.removeFirst();
            app.mixer.start(echo.clip, echo.event, SoundSource.NEUTRAL, null, echo.position, false, false,
                    42, echo.volume, echo.pitch, 0);
        }
        boolean nearSleeper = !motion.airborne && actors.values().stream().anyMatch(a -> a.sleep
                && a.d.distanceToSqr(player) <= 64);
        if(app.score.justLanded && nearSleeper && (sleepingVoice==null||!app.mixer.voices.contains(sleepingVoice))){
            var closest=actors.values().stream().filter(a->a.sleep&&a.d.distanceToSqr(player)<=64)
                    .min(Comparator.comparingDouble(a->a.d.distanceToSqr(player))).orElse(null);
            if(closest!=null){closest.sleepStage=0;closest.nextSleep=now+8;nextSleepAudio=now+8;}
        }
        app.score.tick(ctx, nearSleeper);
    }
    void flight(Actor a,int now){
        var d=a.d;species=a.p.folder();Vec3 pos=d.position(),delta=previous==null?Vec3.ZERO:pos.subtract(previous);
        Vec3 velocity=d.getDeltaMovement();
        if(d.isControlledByLocalInstance()&&delta.lengthSqr()<=81&&velocity.lengthSqr()>.001
            && velocity.distanceToSqr(delta)<.36)delta=delta.lerp(velocity,.35);
        previous=pos;boolean flying=d.isFlying();double turn=Math.abs(net.minecraft.util.Mth.wrapDegrees(d.getYRot()-yaw));yaw=d.getYRot();
        double precedingDive=motion.intensity;
        var edge=motion.sample(flying,d.hasFaunaPose(PoseFlag.GLIDING),FlightTells.hovering(d),FlightTells.climbing(d),d.getXRot(),delta.x,delta.y,delta.z);
        if(edge.takeoff())maneuver(a,"takeoff");if(edge.land()){
            maneuver(a,"landing");
            if(flightTime>=24)app.score.afterLanding();
        }
        if(edge.fold())maneuver(a,"wing_fold");
        if(edge.pullout()){
            pullout(a,precedingDive,true);
            maneuver(a,"wing_open");
        }
        if(!flying){flightTime=0;return;}flightTime++;
        double speed=Math.min(1.6,motion.speed),dive=motion.intensity;
        double rush=dive*app.cfg.get("dive");
        layer(a,"flight.wind","effects.wind","dragon_cinematic_audio:saddle_wind","wind",.095+.34*speed+.26*rush,.72+.27*speed+.31*rush,true,55);
        layer(a,"flight.fast_wind","effects.fast_wind",null,"fast_wind",Math.max(0,speed-.55)*.35,.88+.25*speed,true,52);
        layer(a,"flight.turbulence","effects.turbulence",null,"dive",dive*.55,.8+.45*dive,true,65);
        layer(a,"flight.pressure","effects.pressure",null,"dive",dive*.35,.72+.2*dive,true,64);
        if(motion.diving)diveWhistle(a,dive,true);
        if(!app.cfg.on("performance")){
            layer(a,"flight.breathing",null,null,"voices",.12+.08*speed,.95+.1*speed,false,12);
            if(d.isSaddled())layer(a,"flight.harness","effects.harness",null,"maneuvers",.12*speed,1,true,10);
        }
        boolean rolling=d.isActivelyRolling()||Math.abs(d.getEntityData().get(FaunaBase.DATA_DODGE_ROLL))>75;
        boolean banking=Math.abs(FlightTells.rollDegrees(d))>30;
        if(now>=nextManeuver){String cue=rolling&&!roll?"roll":banking&&!bank?"bank":turn>11?"turn":edge.surge()?"accelerate":edge.brake()?"brake":null;
            if(cue!=null){maneuver(a,cue);nextManeuver=now+18;}}
        roll=rolling;bank=banking;
        if(app.cfg.on("environmental_wind")){
            if(now%10==0&&d.level().hasChunkAt(d.blockPosition())){
                int y=d.level().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,d.getBlockX(),d.getBlockZ());
                nearGround=pos.y-y<10&&!d.level().getFluidState(new BlockPos(d.getBlockX(),y-1,d.getBlockZ())).is(FluidTags.WATER);
            }
            if(nearGround)layer(a,"flight.surface","environments.ground",null,"environment",speed*.24,1,true,20);
            if(d.level().isRainingAt(d.blockPosition()))layer(a,"flight.rain","environments.rain",null,"environment",.22,1,true,18);
        }
    }
    private void diveWhistle(Actor a,double intensity,boolean riding){
        if(intensity<=0)return;
        layer(a,"flight.whistle",null,a.p.sounds().get("dive_loop"),"whistle",
                intensity*app.cfg.get("dive")*.86,.94+.14*intensity,riding,riding?70:51);
    }
    private void pullout(Actor a,double strength,boolean riding){
        var loop=app.mixer.loops.get(a.d.getId()+(riding?"/":"/nearby/")+"flight.whistle");
        if(loop!=null&&!loop.ending)loop.fade(12);
        app.mixer.start(asset(a,"flight.pullout"),a.p.sounds().get("dive_end"),SoundSource.NEUTRAL,
                null,riding?Vec3.ZERO:a.d.position(),riding,false,riding?84:57,
                gain(a,"maneuvers",(.62+.33*strength)*app.cfg.get("dive")),(float)(.93+.16*strength),0);
    }
    void maneuver(Actor a,String k){say(a,"flight."+k,null,"maneuvers",.65,56);}
    boolean attacks(Actor a){return switch(a.p.attack()){
        case "fury_bolt"->app.cfg.on("plasma");case "lightning_beam"->app.cfg.on("electrical");default->app.cfg.on("fire");};}
    static boolean poweredWings(DragonBase dragon,Actor actor){
        if(!dragon.isFlying()||dragon.hasFaunaPose(PoseFlag.GLIDING)||dragon.isDiveBreaking()
                ||dragon.isBraking()||dragon.isActivelyRolling())return false;
        if(dragon.isAccelerating()||dragon.isBoosting()||FlightTells.climbing(dragon)
                ||dragon.hasFaunaPose(PoseFlag.WALL_HIT))return true;
        if(!FlightTells.hovering(dragon)||actor==null||actor.skimPosition==null)return false;
        // Remote dragons can change position while their reported velocity is zero.
        return actor.travel.lengthSqr()<.08*.08&&dragon.position().distanceToSqr(actor.skimPosition)<.08*.08;
    }
    void rememberFlap(Actor a,net.minecraft.client.resources.sounds.SoundInstance sound){
        if(a.nativeFlap!=null)Minecraft.getInstance().getSoundManager().stop(a.nativeFlap);
        a.nativeFlap=sound;
        a.airborneFlap=sound!=null&&a.d.isFlying();
    }
    void observe(Actor a,int now){
        var d=a.d;
        if((a.nativeFlap!=null||a.wingVoice!=null)&&!poweredWings(d,a)){
            if(d.isFlying()||a.airborneFlap)rememberFlap(a,null);
            if(a.wingVoice!=null&&app.mixer.voices.contains(a.wingVoice))a.wingVoice.fade(2);
            a.wingVoice=null;
        }
        var data=d.getEntityData();boolean charge=data.get(FaunaBase.PROJ_IS_CHARGING)||data.get(FaunaBase.BREATH_WINDUP_TICKS)>0;
        boolean plasma = a.p.attack().equals("fury_bolt");
        float progress = plasma ? ChargeHud.progress(d) : -1;
        if (plasma) charge = progress >= 0;
        boolean fire=data.get(FaunaBase.BREATH_IS_BREATHING);
        boolean special=d.abilityLoopActive()||d instanceof SkrillEntity s&&s.isLightningShieldActive();
        int cooldown=d.getAbilityCooldownTicks();
        boolean sleep=d.hasFaunaPose(PoseFlag.SLEEPING),eat=d.hasFaunaPose(PoseFlag.EATING)||AnimSignalSync.eatingOf(d.getSyncedAnimSignalsPacked());
        boolean near=d.distanceToSqr(Minecraft.getInstance().player)<36;
        String mood=d.hasFaunaPose(PoseFlag.FLEEING)||d.hasFaunaPose(PoseFlag.STARTLED)?"fear":d.hasFaunaPose(PoseFlag.POSTURING)?"warning":d.hasFaunaPose(PoseFlag.PLAYFUL)?"playful":d.hasFaunaPose(PoseFlag.INVITING)?"affection":sleep?"rest":"idle";
        if(attacks(a)&&!a.p.attack().equals("melee_only")){
            String base="attacks."+a.p.attack()+".";
            if(a.primed&&charge&&!a.charge)say(a,base+"charge",null,"impact",.72,74);
            if(charge){
                layer(a,base+"buildup",null,plasma?"dragon_cinematic_audio:plasma_core":null,"impact",
                        plasma?.20+.45*progress:.48,plasma?.72+1.03*Math.pow(progress,.82):1,d==mount && plasma,68);
                layer(a,base+"rumble",null,null,"impact",.30,.88,false,67);
            } else if(plasma && a.charge){
                var hum=app.mixer.loops.get(d.getId()+"/"+base+"buildup");
                if(hum!=null)hum.fade(2);
            }
            if(a.primed&&fire!=a.breath)say(a,base+(fire?"ignition":"shutdown"),null,"impact",.65,75);
            if(fire)layer(a,base+"active",null,null,"impact",.66,1,false,72);
            if(charge||fire){ability=a.p.attack();combat=160;app.score.duck=36;}
        }
        var secondary = d.getSecondaryAbility();
        if (d instanceof NightfuryEntity && secondary != null && secondary.getId().equals("lightning_strike")) {
            lightning(a, data.get(FaunaBase.getSecondaryCooldownData()), now);
        } else if(app.cfg.on("abilities")&&secondary!=null){
            String id=secondary.getId().replace(':','.');
            if(a.primed&&((special&&!a.special)||(cooldown>a.lastAbility+1))){say(a,"abilities."+id+".activate",null,"impact",.7,74);ability=id;combat=140;app.score.duck=30;}
            if(special)layer(a,"abilities."+id+".active",null,null,"impact",.5,1,false,70);
            if(a.primed&&!special&&a.special)say(a,"abilities."+id+".shutdown",null,"impact",.6,68);
        }
        if(a.primed&&app.cfg.on("player_voices")&&near){
            String cue=!a.tame&&d.isTame()?"bond":a.sleep&&!sleep?"wake":!a.eat&&eat?"eating":d.getHealth()>a.hp+.1?"heal":d.getSyncedIsOrderedToSit()!=a.ordered?"command":!a.near&&d.isOwnedBy(Minecraft.getInstance().player)?"greeting":null;
            if(cue!=null){if(cue.equals("bond"))bond=400;say(a,"vocalizations."+cue,null,"voices",.55,50);}
        }
        if(!sleep&&app.cfg.on("emotions")&&a.primed&&!mood.equals(a.mood)&&now>=a.nextCall&&Mixer.RNG.nextDouble()<app.cfg.get("voice_frequency")*app.cfg.get(a.p.folder()+".frequency")){
            say(a,"vocalizations."+mood,null,"voices",.55,45);a.nextCall=now+100;
        }
        if(a.primed&&d.getHealth()<a.hp){combat=180;}
        if (sleep && d.isAlive()) sleeping(a, now);
        else {
            stopSleep(a);
            if(d.hasFaunaPose(PoseFlag.LOAFING)&&!app.cfg.on("performance"))layer(a,"vocalizations.breathing",null,null,"voices",.15,.95,false,8);
        }
        a.charge=charge;a.breath=fire;a.special=special;a.lastAbility=cooldown;a.hp=d.getHealth();a.sleep=sleep;a.eat=eat;a.tame=d.isTame();a.near=near;a.ordered=d.getSyncedIsOrderedToSit();a.mood=mood;a.primed=true;
    }
    private void lightning(Actor a, int cooldown, int now) {
        String cue = "abilities.lightning_strike.";
        boolean activated = AudioEffects.lightningStarted(a.secondaryCooldown, cooldown);
        if (activated) a.lightningObservedAt = now;
        // Cooldown metadata and the invisibility effect can arrive in different client ticks.
        boolean observingStrike = a.lightningObservedAt >= 0 && now - a.lightningObservedAt <= 20;
        boolean active = cooldown > 0 && a.d.hasEffect(MobEffects.INVISIBILITY)
                && (observingStrike || a.lightningActive);
        if (app.cfg.on("abilities")) {
            if (activated) {
                var onset = asset(a, cue + "activate");
                var discharge = asset(a, cue + "release");
                if (onset == null && discharge == null)
                    onset = asset(a, "vocalizations.roar");
                String fallback = onset == null && discharge == null ? AudioEffects.available(a.p.sounds().get("roar")) : null;
                if (onset == null && discharge == null && fallback == null)
                    fallback = "minecraft:entity.lightning_bolt.impact";
                app.mixer.start(onset, fallback, SoundSource.NEUTRAL, a.d, a.d.position(), false,
                        false, 83, gain(a, "impact", .72), .84f, 0);
                if (discharge != onset) app.mixer.start(discharge, null, SoundSource.NEUTRAL, a.d,
                        a.d.position(), false, false, 88, gain(a, "impact", .92), 1, 0);
                // Book of Dragons already plays thunder on the strike.
                ability = "lightning_strike";
                combat = 140;
                app.score.duck = 40;
            }
            if (active) layer(a, cue + "active", null, null, "impact", .34, .92, false, 70);
            if (!active && a.lightningActive) say(a, cue + "shutdown", null, "impact", .38, 68);
        }
        a.secondaryCooldown = cooldown;
        a.lightningActive = active;
    }

    private void sleeping(Actor a, int now) {
        if (!a.sleep) {
            a.nextSleep = now + 30 + Mixer.RNG.nextInt(70);
            a.sleepStage = 0;
        }
        if (now < a.nextSleep || now < nextSleepAudio || a.d.distanceToSqr(Minecraft.getInstance().player) > 400
                || sleepingVoice != null && app.mixer.voices.contains(sleepingVoice)) return;
        int stage = a.sleepStage++ % 6;
        boolean small = a.d.getBbWidth() < 1.3;
        boolean fury = a.d instanceof NightfuryEntity;
        String cue = switch (stage) {
            case 1, 4 -> "snore";
            case 3 -> fury || small ? "purr" : "snore";
            case 5 -> "asleep";
            default -> "breathing";
        };
        var swap = Swaps.find(app, a.p, "asleep");
        if (swap != null && swap.silent()) { a.nextSleep = now + 200; return; }
        var clip = swap != null ? swap.clip() : asset(a, "vocalizations." + cue);
        String nativeSleep = a.p.sounds().get("asleep");
        if (swap == null && clip == null && "asleep".equals(cue) && nativeSleep != null && nativeSleep.startsWith("bookofdragons:"))
            clip = app.index.pick("native." + nativeSleep.substring("bookofdragons:".length()), Mixer.RNG);
        String fallback = swap != null ? swap.event() : "asleep".equals(cue) ? AudioEffects.available(nativeSleep) : null;
        if (clip == null && fallback == null) {
            if ("purr".equals(cue)) fallback = "minecraft:entity.cat.purr";
            else if ("asleep".equals(cue) && fury) fallback = AudioEffects.available(a.p.sounds().get("pet"));
            if (fallback == null) fallback = "breathing".equals(cue) ? "dragon_cinematic_audio:rest_breath" : "minecraft:entity.fox.sleep";
        }
        float pitch = (swap != null ? .94f : small ? 1.13f : fury ? .81f : .68f) + Mixer.RNG.nextFloat() * .12f;
        pitch *= tint(a);
        a.sleepVoice = app.mixer.start(clip, fallback, SoundSource.NEUTRAL, a.d, a.d.position(), false,
                false, 15, gain(a, "voices", stage == 5 ? .26 : .19), pitch, 0, tone(a), 1, false);
        a.nextSleep = now + 95 + Mixer.RNG.nextInt(125);
        if (a.sleepVoice != null) {
            sleepingVoice = a.sleepVoice;
            nextSleepAudio = now + 35;
        }
    }

    boolean managesSleep(Actor a, String event) {
        return a.d.isAlive() && a.d.hasFaunaPose(PoseFlag.SLEEPING)
                && a.d.distanceToSqr(Minecraft.getInstance().player) <= 400
                && event.equals(a.p.sounds().get("asleep")) && gain(a, "voices", 1) > 0;
    }

    private void stopSleep(Actor a) {
        if (a.sleepVoice == null) return;
        if (app.mixer.voices.contains(a.sleepVoice)) a.sleepVoice.fade(4);
        a.sleepVoice = null;
    }

    private void flybyAndWake(Actor a, int now) {
        var dragon = a.d;
        var position = dragon.position();
        var last = a.skimPosition;
        a.skimPosition = position;
        if (last == null || position.distanceToSqr(last) > 81 || !dragon.isFlying()) {
            a.nearbyDive.reset();
            a.left.reset();
            a.right.reset();
            a.travel = Vec3.ZERO;
            a.lastTipTick=-100;
            a.passRange = Double.NaN;
            a.flybyUntil = 0;
            return;
        }
        a.travel = a.travel.lerp(position.subtract(last), .45);
        var listener = Minecraft.getInstance().player;
        double range = dragon.distanceTo(listener);
        if(dragon==mount||range>32)a.nearbyDive.reset();
        else{
            Vec3 delta=position.subtract(last);
            Motion dive=a.nearbyDive;
            double prior=dive.intensity;
            var edge=dive.sample(true,dragon.hasFaunaPose(PoseFlag.GLIDING),false,false,dragon.getXRot(),delta.x,delta.y,delta.z);
            if(dive.diving)diveWhistle(a,dive.intensity,false);
            if(edge.pullout())pullout(a,prior,false);
        }
        double closing = Double.isNaN(a.passRange) ? 0 : a.passRange - range;
        a.passRange = range;
        if (dragon != mount && dragon != listener.getVehicle() && app.cfg.on("environmental_wind")) {
            double strength = AudioEffects.passGain(a.travel.length(), range);
            if (closing > .10 && strength > .035 && now >= a.nextFlyby) {
                a.flybyUntil = now + 45;
                a.nextFlyby = now + 64;
            }
            if (now < a.flybyUntil) {
                layer(a,"flight.flyby","effects.flyby","dragon_cinematic_audio:flyby_rush",
                        "fast_wind", strength * 1.2, 1 + Clamp.value(closing * .24, -.30, .30), false, 53);
                if (range < 11 && strength > .20) app.score.duckFor(14);
            }
        }
        if(range<=24){
            sampleWing(a,a.left,"left",now);
            sampleWing(a,a.right,"right",now);
        }
        skim(a, now, position, a.travel);
    }

    private void sampleWing(Actor a, Wing wing, String side, int now) {
        var tip=net.magister.liberanimalium.render.FaunaRenderer.WingTipPositionCache.get(a.d.getId(),side);
        if(tip==null || tip.distanceToSqr(a.d.position())>24*24){wing.reset();return;}
        if(tip.equals(wing.lastTip))return;
        a.lastTipTick=now;
        double height=tip.y-a.d.getY();
        double change=height-wing.lastHeight;
        boolean first=wing.lastTip==null;
        wing.lastTip=tip;
        wing.lastHeight=height;
        if(first)return;
        if(change>.075){wing.descending=false;wing.sprayed=false;return;}
        if(change>=-.075)return;
        if(!wing.descending){
            wing.descending=true;
            wingbeat(a,now);
        }
        if(!wing.sprayed && now>=a.nextSplash && a.travel.horizontalDistance()>.18
                && app.cfg.on("environmental_wind") && !a.d.isInWater()){
            var level=a.d.level();
            var from=tip.add(0,.6,0);
            if(!level.hasChunkAt(BlockPos.containing(from)))return;
            var hit=level.clip(new ClipContext(from,tip.add(0,-1.7,0),ClipContext.Block.COLLIDER,ClipContext.Fluid.ANY,a.d));
            if(hit.getType()==HitResult.Type.MISS || !level.getFluidState(hit.getBlockPos()).is(FluidTags.WATER)
                    || !level.getBlockState(hit.getBlockPos()).getCollisionShape(level,hit.getBlockPos()).isEmpty())return;
            double strength=AudioEffects.sprayStrength(a.travel.horizontalDistance(),tip.y-hit.getLocation().y);
            if(strength<=.025)return;
            var clip=asset(a,"flight.water_splash");
            if(clip==null)clip=app.index.pick("environments.water_splash",Mixer.RNG);
            app.mixer.start(clip,"dragon_cinematic_audio:tip_spray",SoundSource.NEUTRAL,null,hit.getLocation(),
                    false,false,48,gain(a,"environment",.82*strength),.97f+Mixer.RNG.nextFloat()*.09f,0);
            wing.sprayed=true;
            a.nextSplash=now+5;
        }
    }

    void wingbeat(Actor a,int now){
        if(now<a.nextBeat||!poweredWings(a.d,a))return;
        a.nextBeat=now+6;
        a.lastWingbeat=now;
        boolean riding=Minecraft.getInstance().player.getVehicle()==a.d;
        double range=a.d.distanceTo(Minecraft.getInstance().player);
        double level=riding?.57:AudioEffects.passGain(a.travel.length(),range)*1.12;
        if(level<.025)return;
        var cue=riding?"saddle_flex":"passing_wing";
        var clip=asset(a,"flight."+cue);
        if(a.wingVoice!=null&&app.mixer.voices.contains(a.wingVoice))app.mixer.cut(a.wingVoice);
        a.wingVoice=app.mixer.start(clip,"dragon_cinematic_audio:"+cue,SoundSource.NEUTRAL,riding?null:a.d,
                riding?Vec3.ZERO:a.d.position(),riding,false,54,gain(a,"wingbeats",level),.94f+Mixer.RNG.nextFloat()*.09f,0);
    }

    private void skim(Actor a, int now, Vec3 position, Vec3 delta) {
        var dragon = a.d;
        // Looking for water below costs a ray cast, so dragons away from it only check now and then.
        if ((now + dragon.getId()) % 4 != 0 && !app.mixer.loops.containsKey(dragon.getId()+"/flight.water_skim")) return;
        if (!app.cfg.on("environmental_wind") || !dragon.isFlying() || dragon.isInWater()
                || dragon.distanceToSqr(Minecraft.getInstance().player) > 576
                || !dragon.level().hasChunkAt(dragon.blockPosition())) return;
        if (delta.lengthSqr() > 81 || delta.horizontalDistanceSqr() <= .14 * .14) return;
        Vec3 feet = position.add(0, .08, 0);
        var hit = dragon.level().clip(new ClipContext(feet, feet.add(0, -8.08, 0),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, dragon));
        if (hit.getType() == HitResult.Type.MISS) return;
        var fluid = dragon.level().getFluidState(hit.getBlockPos());
        double surface = hit.getBlockPos().getY() + fluid.getHeight(dragon.level(), hit.getBlockPos());
        if (!fluid.is(FluidTags.WATER)
                || !dragon.level().getBlockState(hit.getBlockPos()).getCollisionShape(dragon.level(), hit.getBlockPos()).isEmpty()) return;
        double strength = AudioEffects.skimIntensity(delta.horizontalDistance(), position.y - surface);
        if (strength <= 0) return;
        var behind = position.subtract(new Vec3(delta.x, 0, delta.z).normalize().scale(1.5));
        var wake = new Vec3(behind.x, surface + .08, behind.z);
        if (!dragon.level().getFluidState(BlockPos.containing(wake.add(0,-.30,0))).is(FluidTags.WATER))
            wake = new Vec3(position.x, surface + .08, position.z);
        String key = dragon.getId()+"/flight.water_skim";
        var old = app.mixer.loops.get(key);
        var rush = old == null ? asset(a,"flight.water_skim") : old.clip;
        if (old == null && rush == null) rush = app.index.pick("environments.water_skim",Mixer.RNG);
        if (old == null && rush == null) rush = app.index.pick("environments.ocean",Mixer.RNG);
        var loop = app.mixer.loop(key,rush,"dragon_cinematic_audio:water_wake",null,wake,false,39,
                gain(a,"environment",strength * .93),(float)(.80 + strength * .48));
        if (loop != null) loop.position(wake);
        if(now-a.lastTipTick>12 && now-a.lastWingbeat<=1 && now>=a.nextSplash){
            double spray=AudioEffects.sprayStrength(delta.horizontalDistance(),position.y-surface);
            if(spray>.06){
                var clip=asset(a,"flight.water_splash");
                if(clip==null)clip=app.index.pick("environments.water_splash",Mixer.RNG);
                app.mixer.start(clip,"dragon_cinematic_audio:tip_spray",SoundSource.NEUTRAL,null,wake,false,false,
                        42,gain(a,"environment",.65*spray),1.03f,0);
                a.nextSplash=now+10;
            }
        }

    }

    // The positional fire sound and replicated bolt independently announce the same launch.
    // Consume only an opposite-source match, so consecutive shots from one source still play.
    boolean customNativeLaunch(Actor a){
        if(!a.p.attack().equals("fury_bolt")||!attacks(a))return false;
        var clip=asset(a,"attacks.fury_bolt.release");
        if(clip==null)return false;
        int now=app.mixer.clock;
        if(now-a.projectileLaunchTick<=5){a.projectileLaunchTick=-100;return true;}
        var voice=app.mixer.start(clip,null,SoundSource.NEUTRAL,a.d,a.d.position(),false,false,85,gain(a,"impact",.9),1,0);
        if(voice==null)return false;
        a.nativeLaunchTick=now;
        return true;
    }
    void projectile(AttackProjectileEntity p){
        if(!(p.getOwner() instanceof DragonBase d))return;
        Actor a=actors.get(d.getId());if(a==null||!attacks(a))return;
        String id=p.getAttackId();if(!id.startsWith("bookofdragons:"))return;
        String k="attacks."+id.substring(14)+"."; // namespace and separator
        float scale=Clamp.value(p.getChargeScale(),.15f,1f);
        String key="projectile/"+p.getId();
        if(launched.add(p)){
            if(id.equals("bookofdragons:fury_bolt")){
                var hum = app.mixer.loops.get(d.getId()+"/"+k+"buildup");
                if (hum != null) hum.fade(1);
                if(app.mixer.clock-a.nativeLaunchTick<=5)a.nativeLaunchTick=-100;
                else if(Swaps.find(app,a.p,"shoot")!=null){} // The chosen launch sound already played.
                else{
                    var clip=asset(a,k+"release");
                    var voice=app.mixer.start(clip,"dragon_cinematic_audio:plasma_blast",SoundSource.NEUTRAL,
                            d,d.position(),false,false,85,gain(a,"impact",.45+.5*scale),1.16f-.28f*scale,0);
                    if(voice!=null&&voice.clip!=null)a.projectileLaunchTick=app.mixer.clock;
                }
            } else say(a,k+"release",null,"impact",.45+.5*scale,85);
            say(a,k+"ignition",null,"impact",.32+.25*scale,75);combat=180;if(d.distanceToSqr(Minecraft.getInstance().player)<=24*24)app.score.duckFor(24);
        }
        var v=app.mixer.loops.get(key);
        app.mixer.loop(key,v==null?asset(a,k+"travel"):v.clip,null,p,false,78,gain(a,"impact",.28+.32*scale),.9f+.15f*scale);
    }
    boolean valid(Actor a){return actors.get(a.d.getId())==a&&a.d.isAlive()&&!a.d.isRemoved();}
    boolean busy(Actor a){for(var x:talks)if(x.a==a||x.b==a)return true;return false;}
    private boolean canConverse(Actor actor){
        return valid(actor) && !actor.sleep && !actor.d.isVehicle()
            && !actor.charge && !actor.breath && !actor.special
            && actor.d.distanceToSqr(Minecraft.getInstance().player)<=14*14
            && gain(actor,"voices",1)>0;
    }
    private Mixer.Voice socialCall(Actor speaker,String mood,String role,int turn){
        var clip=asset(speaker,"conversation."+mood+"."+role);
        String[] calls=switch(mood){
            case "defensive" -> new String[]{"growl","wary_fight","roar","idle"};
            case "drowsy" -> new String[]{"purr","rest","pet"};
            case "playful" -> new String[]{"playful",turn==1?"pet":"curious","friendly","idle"};
            default -> new String[]{turn==0?"curious":"friendly","idle","call"};
        };
        Swaps.Choice swap=null;
        for(String call:calls)if(swap==null)swap=Swaps.find(app,speaker.p,call);
        if(swap!=null&&swap.silent())return null;
        if(swap!=null)clip=swap.clip();
        else for(String call:calls)if(clip==null)clip=asset(speaker,"vocalizations."+call);
        String articulation=switch(mood){case "defensive"->"warning";case "drowsy"->"sleepy";default->"friendly";};
        String nativeId=swap!=null?swap.event():"dragon_cinematic_audio:"+speaker.p.folder()+"_"+articulation;
        float tone=speaker.d.isBaby()?1.10f:1;
        if(turn==1)tone*=.93f;
        if(mood.equals("playful"))tone*=1.13f;
        float volume=gain(speaker,"voices",(.62+.22*app.cfg.get("social_intensity"))*(turn==2?.78:1));
        return vocal(speaker,clip,nativeId,volume*(mood.equals("drowsy")?.65f:1),tone,52,
                mood.equals("defensive") && (nativeId==null || !nativeId.endsWith("_growl")));
    }
    private Mixer.Voice vocal(Actor speaker, Library.Clip clip, String event, float volume,
                              float pitch, int priority, boolean roar) {
        if (clip == null && event == null) return null;
        var soundPosition = speaker.d.getEyePosition();
        var player = Minecraft.getInstance().player;
        if (player != null && player.distanceToSqr(soundPosition) <= 30*30
                && app.cfg.on("environmental_wind") && SpatialAudio.blocked(player,soundPosition)) {
            volume *= .42f;
            pitch *= .81f;
        }
        pitch*=tint(speaker);
        var voice=app.mixer.start(clip,event,SoundSource.NEUTRAL,speaker.d,soundPosition,false,false,priority,volume,pitch,0,tone(speaker),1,false);
        if(voice!=null && roar) roarSpace(clip,event,soundPosition,volume,pitch);
        return voice;
    }

    void roarSpace(Library.Clip clip, String event, Vec3 position, float volume, float pitch) {
        var player = Minecraft.getInstance().player;
        if (player == null || player.distanceToSqr(position)>24*24 || volume<.04) return;
        app.score.duckFor(32);
        if (reflections.size()<2 && !app.cfg.on("performance") && app.cfg.on("environmental_wind")
                && SpatialAudio.enclosed(player,position)) {
            var reflected = position.lerp(player.getEyePosition(),.28).add(0,1.2,0);
            reflections.addLast(new Reflection(app.mixer.clock+4,clip,event,reflected,volume*.24f,pitch*.87f));
        }
    }

    void conversation(int now){
        if(!app.cfg.on("conversations")){talks.clear();return;}
        for(var it=talks.iterator();it.hasNext();){
            var x=it.next();
            if(!canConverse(x.a)||!canConverse(x.b)||x.a.d.distanceToSqr(x.b.d)>144){it.remove();continue;}
            if(x.speaking!=null){
                if(app.mixer.voices.contains(x.speaking))continue;
                if(x.turn>=x.turns){it.remove();continue;}
                x.speaking=null;
                x.next=now+9+Mixer.RNG.nextInt(18);
            }
            if(now<x.next)continue;
            Actor speaker=x.turn==1?x.b:x.a;
            if(speaker.mood.equals("warning"))x.mood="defensive";
            x.speaking=socialCall(speaker,x.mood,x.turn==0?"greet":x.turn==1?"reply":"ack",x.turn);
            if(x.speaking==null){it.remove();continue;}
            x.turn++;
        }
        if(now%30!=0||talks.size()>=app.cfg.get("max_conversations")||app.cfg.get("social_frequency")<=0)return;
        Actor first=null,second=null;String selectedMood="friendly";double best=0;
        for(Actor a:actors.values()){
            if(a.cooldown>now||busy(a)||!canConverse(a))continue;
            for(Actor b:actors.values()){
                if(b.d.getId()<=a.d.getId()||b.cooldown>now||busy(b)||!canConverse(b))continue;
                double dist=a.d.distanceToSqr(b.d);if(dist>100||dist<.1)continue;
                Vec3 line=b.d.position().subtract(a.d.position()).normalize();
                double lookA=a.d.getLookAngle().dot(line),lookB=-b.d.getLookAngle().dot(line);
                boolean play=a.mood.equals("playful")||b.mood.equals("playful");
                boolean threat=a.mood.equals("warning")||b.mood.equals("warning");
                boolean approach=a.d.getDeltaMovement().subtract(b.d.getDeltaMovement()).dot(line)>.035;
                double chance=play||threat?.52:approach||Math.max(lookA,lookB)>.55?.27:dist<=49?.10:.015;
                chance*=app.cfg.get(a.p.folder()+".frequency")*app.cfg.get(b.p.folder()+".frequency");
                if(chance<=0||chance<best||!a.d.hasLineOfSight(b.d))continue;
                Actor lead=lookA>=lookB?a:b,reply=lead==a?b:a;
                boolean resting = a.d.hasFaunaPose(PoseFlag.LOAFING) || b.d.hasFaunaPose(PoseFlag.LOAFING);
                String mood=threat?"defensive":play?"playful":resting?"drowsy":"friendly";

                if(chance==best && Mixer.RNG.nextBoolean())continue;
                best=chance;first=lead;second=reply;selectedMood=mood;
            }
        }
        if(first!=null&&Mixer.RNG.nextDouble()<best*app.cfg.get("social_frequency")){
            talks.add(new Exchange(first,second,selectedMood,now+4));
            first.cooldown=second.cooldown=now+700+Mixer.RNG.nextInt(600);
        }
    }
}
