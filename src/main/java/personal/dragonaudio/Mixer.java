package personal.dragonaudio;

import java.io.*;
import java.nio.*;
import java.nio.channels.FileChannel;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import javax.sound.sampled.AudioFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.*;
import net.minecraft.client.sounds.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.*;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.system.MemoryUtil;

final class Mixer {
    static final ResourceLocation STREAM=ResourceLocation.fromNamespaceAndPath("dragon_cinematic_audio","stream");
    static final Random RNG=new Random();
    final List<Voice> voices=new ArrayList<>();
    final Map<String,Voice> loops=new HashMap<>();
    int clock; int limit=22;

    static final class Pcm implements AudioStream {
        final FileChannel file;final AudioFormat format; final int frameSize;final boolean loop,downmix;final DragonVoice.Filter filter;
        Pcm(Library.Clip clip,boolean loop,long startFrame,boolean mono,DragonVoice.Tone tone)throws IOException{
            file=FileChannel.open(clip.pcm());frameSize=clip.channels()*2;this.loop=loop;
            // OpenAL only positions mono sources.
            downmix=mono&&clip.channels()==2;int out=downmix?1:clip.channels();
            format=new AudioFormat(44100,16,out,true,false);filter=new DragonVoice.Filter(tone,out,44100);
            file.position(Math.clamp(startFrame,0,Math.max(0,clip.frames()-1))*frameSize);
        }
        public AudioFormat getFormat(){return format;}
        public ByteBuffer read(int requested)throws IOException{
            int len=Math.max(frameSize,requested-requested%frameSize);
            ByteBuffer buf=MemoryUtil.memAlloc(len);
            try{
                while(buf.hasRemaining()){
                    int read=file.read(buf);
                    if(read<0){if(!loop||file.size()==0)break;file.position(0);}
                    else if(read==0)break;
                }
                buf.flip();
                if(downmix){
                    var pcm=buf.duplicate().order(ByteOrder.LITTLE_ENDIAN).asShortBuffer();int frames=pcm.limit()/2;
                    for(int i=0;i<frames;i++)pcm.put(i,(short)((pcm.get(i*2)+pcm.get(i*2+1))/2));
                    buf.limit(frames*2);
                }
                filter.apply(buf);
                return buf;
            }catch(Throwable failure){MemoryUtil.memFree(buf);throw failure;}
        }
        public void close()throws IOException{file.close();}
    }
    static final class Voice extends AbstractTickableSoundInstance {
        final Library.Clip clip;final Entity anchor;final int priority;final long startFrame;
        Library.Index selectedFrom;
        float target,targetPitch=1,step=.12f;
        int age,lastTouch,releaseTicks=9; boolean ending,held;
        DragonVoice.Tone tone=DragonVoice.Tone.PLAIN; float reach=1; boolean measured;
        Voice(Library.Clip clip,String fallback,SoundSource category,Entity anchor,Vec3 at,boolean relative,boolean loop,int priority,long startFrame){
            super(SoundEvent.createVariableRangeEvent(clip==null?ResourceLocation.parse(fallback):STREAM),category,SoundInstance.createUnseededRandom());
            this.clip=clip;this.anchor=anchor;this.relative=relative;this.looping=loop;this.priority=priority;this.startFrame=startFrame;
            attenuation=relative?Attenuation.NONE:Attenuation.LINEAR;
            x=at.x;y=at.y;z=at.z;
        }
        public boolean canStartSilent(){return true;}
        @Override public WeighedSoundEvents resolve(SoundManager manager){
            var event=super.resolve(manager);
            if(clip==null&&event!=null&&sound!=SoundManager.EMPTY_SOUND&&(tone!=DragonVoice.Tone.PLAIN||reach!=1||measured))
                sound=TonedSound.adapt(sound,tone,reach,measured);
            return event;
        }
        public CompletableFuture<AudioStream> getStream(SoundBufferLibrary lib,Sound sound,boolean repeat){
            if(clip==null)return super.getStream(lib,sound,repeat);
            return CompletableFuture.supplyAsync(()->{try{return new Pcm(clip,repeat,startFrame,!relative,tone);}catch(IOException e){throw new CompletionException(e);}},net.minecraft.Util.backgroundExecutor());
        }
        void position(Vec3 at){x=at.x;y=at.y;z=at.z;}
        void begin(float gain,float tone){volume=gain;pitch=tone;}
        void envelope(float level,float speed){target=Math.clamp(level,0f,1f);targetPitch=Math.clamp(speed,.52f,1.95f);}
        void fade(int ticks){ending=true;target=0;step=Math.max(.0005f,volume/Math.max(1,ticks));}
        public void tick(){
            age++;if(anchor!=null){if(anchor.isRemoved()&&!ending)fade(4);x=anchor.getX();y=anchor.getY()+anchor.getBbHeight()*.55;z=anchor.getZ();}
            volume+=Math.clamp(target-volume,-step,step);pitch+=(targetPitch-pitch)*.18f;
            if(ending&&volume<=.0005f)stop();
        }
    }
    Voice start(Library.Clip clip,String fallback,SoundSource category,Entity entity,Vec3 at,boolean relative,boolean loop,int priority,float level,float pitch,long offset){
        return start(clip,fallback,category,entity,at,relative,loop,priority,level,pitch,offset,DragonVoice.Tone.PLAIN,1,false);
    }
    Voice start(Library.Clip clip,String fallback,SoundSource category,Entity entity,Vec3 at,boolean relative,boolean loop,int priority,float level,float pitch,long offset,DragonVoice.Tone tone,float reach,boolean measured){
        if(clip==null&&fallback==null||level<=0)return null;
        if(voices.size()>=limit){
            Voice victim=voices.stream().filter(v->v.priority<priority || (v.priority==priority&&v.ending))
                    .min(Comparator.comparingInt(v->v.priority)).orElse(null);
            if(victim==null)return null;cut(victim);
        }
        if(clip==null && "bookofdragons:nightfury_dive_loop".equals(fallback) && AudioEffects.available(fallback)==null)
            fallback="dragon_cinematic_audio:whistle";
        if(clip==null && "bookofdragons:nightfury_dive_end".equals(fallback) && AudioEffects.available(fallback)==null)
            fallback="dragon_cinematic_audio:pullout";
        Voice v=new Voice(clip,fallback,category,entity,at,relative,loop,priority,offset);
        v.tone=tone;v.reach=reach;v.measured=measured;
        v.envelope(level,pitch);v.begin(loop||category==SoundSource.MUSIC?.002f:level,pitch);
        voices.add(v);Minecraft.getInstance().getSoundManager().play(v);v.lastTouch=clock;return v;
    }
    Voice loop(String key,Library.Clip clip,String fallback,Entity anchor,boolean relative,int priority,float level,float pitch){
        return loop(key,clip,fallback,anchor,anchor==null?Vec3.ZERO:anchor.position(),relative,priority,level,pitch);
    }
    Voice loop(String key,Library.Clip clip,String fallback,Entity anchor,Vec3 position,boolean relative,int priority,float level,float pitch){
        Voice v=loops.get(key);
        if(v!=null&&(!Objects.equals(v.clip,clip)||v.isRelative()!=relative)){
            cut(v);v=null;
        }
        if(level<.012||clip==null&&fallback==null)return null;
        boolean dive=key.endsWith("/flight.whistle");
        if(v!=null && v.ending && !v.isStopped() && (key.endsWith("/flight.water_skim")||dive)){
            v.ending=false;
            v.step=dive?.035f:.075f;
        }
        if(v==null||v.isStopped()||v.ending){
            v=start(clip,fallback,key.startsWith("ambience/")?SoundSource.AMBIENT:SoundSource.NEUTRAL,anchor,position,relative,true,priority,level,pitch,0);
            if(v!=null){
                if(key.endsWith("/flight.whistle") || key.endsWith("/flight.pressure") || key.endsWith("/flight.turbulence")){
                    v.releaseTicks=24; v.step=.035f;
                }
                if(key.endsWith("/flight.wind")||key.endsWith("/flight.fast_wind")){
                    v.releaseTicks=22; v.step=.052f;
                }
                if (key.endsWith("/flight.flyby") || key.endsWith("/flight.water_skim")) {
                    v.releaseTicks=16; v.step=.075f;
                }
                loops.put(key,v);
            }
        }
        if(v!=null){v.lastTouch=clock;v.envelope(level,pitch);}
        return v;
    }
    void tick(){
        clock++;var sm=Minecraft.getInstance().getSoundManager();
        voices.removeIf(v->v.isStopped()||clock-v.lastTouch>4&&!sm.isActive(v)||v.age>5&&!sm.isActive(v));
        loops.values().removeIf(v->!voices.contains(v));
        for(Voice v:loops.values())if(clock-v.lastTouch>3&&!v.ending)v.fade(v.releaseTicks);
    }
    void cut(Voice v){Minecraft.getInstance().getSoundManager().stop(v);voices.remove(v);loops.values().removeIf(x->x==v);}
    void clear(){var sm=Minecraft.getInstance().getSoundManager();voices.forEach(sm::stop);voices.clear();loops.clear();}
}
