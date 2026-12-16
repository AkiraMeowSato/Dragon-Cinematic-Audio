package personal.dragonaudio;
import java.nio.file.*;
import java.util.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

final class Console extends Screen {
    final DragonClient app;final Screen parent;
    int tab,page,section,selection=-1;int x,w,rows;String feedback="";
    final String[] sections={"General","Flight","Voices","Combat","Music","Species"};
    static final String[] groups={
        "enabled master intensity performance debug attack_charge_bar",
        "wind fast_wind dive whistle wingbeats maneuvers environmental_wind environment",
        "voices voice_frequency emotions player_voices conversations social_frequency max_conversations social_intensity",
        "plasma fire electrical abilities impact explosion",
        "music music_volume autoplay contextual reunion music_frequency shuffle repeat crossfade_seconds music_gap_seconds reunion_cooldown_minutes now_playing"};
    static final Set<String> switches=Set.of("enabled","performance","debug","attack_charge_bar","environmental_wind","emotions","player_voices","conversations","plasma","fire","electrical","abilities","music","autoplay","contextual","reunion","shuffle","repeat","now_playing");
    static final List<String> presets=List.of("Cinematic HTTYD","Movie Authentic","Peaceful Sanctuary","Epic Flying","Performance");
    EditBox map;
    Library.Index displayedIndex;
    boolean displayedBusy;
    Console(DragonClient app,Screen parent){super(Component.literal("Dragon Cinematic Audio"));this.app=app;this.parent=parent;}
    static Component t(String s){return Component.literal(s);}
    static String label(String k){String s=k.replace('_',' ').replace('.',' ');return Character.toUpperCase(s.charAt(0))+s.substring(1);}
    void button(int left,int y,int width,String name,Runnable action){addRenderableWidget(Button.builder(t(name),b->action.run()).bounds(left,y,width,19).build());}
    void refresh(){rebuildWidgets();}
    protected void init(){
        displayedIndex=app.index;displayedBusy=app.busy;
        w=Math.min(490,width-24);x=(width-w)/2;
        String[] tabs={"Soundtrack","Library","Settings","HUD"};for(int i=0;i<tabs.length;i++){int n=i;button(x+i*w/tabs.length,29,w/tabs.length-2,(i==tab?"• ":"")+tabs[i],()->{tab=n;selection=-1;page=0;refresh();});}
        if(tab==0)player();else if(tab==1)library();else if(tab==2)settings();else hud();
        button(x+w-58,height-23,58,"Done",this::onClose);
    }
    @Override public void tick(){
        if(displayedIndex!=app.index||displayedBusy!=app.busy){
            if(displayedIndex!=app.index){selection=-1;feedback="";}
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
        list(app.score.playlist(),y+67,false);
    }
    void library(){
        button(x,54,w/3-2,app.busy?"Reading…":"Rescan",()->app.scan(null,false));
        button(x+w/3,54,w/3-2,"Open assets",()->app.io.execute(()->net.minecraft.Util.getPlatform().openFile(app.library.assets.toFile())));
        button(x+w*2/3,54,w/3-2,"Import report",()->app.io.execute(()->net.minecraft.Util.getPlatform().openFile(app.library.config.resolve("library-report.json").toFile())));
        list(app.index.clips(),94,true);
        if(selection>=0&&selection<app.index.clips().size()){
            var clip=app.index.clips().get(selection);int y=height-69;
            map=addRenderableWidget(new EditBox(font,x,y,w-78,19,t("Event or music context")));map.setMaxLength(160);map.setValue(clip.cue());
            button(x+w-76,y,76,"Assign",()->{
                String cue=map.getValue().strip().toLowerCase(Locale.ROOT);
                if(cue.equals("dive_loop")||cue.equals("dive_end")){
                    feedback="Include the dragon, e.g. night_fury.flight."+cue;return;
                }
                if(!cue.matches("[a-z0-9_]+(\\.[a-z0-9_]+)*")){feedback="Use an event name such as music.flight";return;}
                if(app.busy)return;
                app.scan(issues->{var edits=app.library.edits();var e=edits.get(clip.source());
                    if(e==null)e=new Library.Edit();e.cue=cue;app.library.edit(clip.source(),e);},false);
            });
        }
    }
    void list(List<Library.Clip> items,int y,boolean edit){
        rows=Math.max(1,(height-y-(edit?76:46))/21);int pages=Math.max(1,(items.size()+rows-1)/rows);
        page=Math.clamp(page,0,pages-1);
        for(int i=page*rows;i<Math.min(items.size(),(page+1)*rows);i++){
            var c=items.get(i);int n=i;
            String text=edit?(i==selection?"› ":"")+c.title()+"  ·  "+c.cue():c.title()+"  ·  "+c.cue().substring(6);
            button(x,y+(i%rows)*21,w-2,font.plainSubstrByWidth(text,w-12),()->{
                selection=n;if(!edit||c.music())app.score.play(c,true,0);
                else{if(preview!=null)app.mixer.cut(preview);preview=app.mixer.start(c,null,SoundSource.NEUTRAL,null,Vec3.ZERO,true,false,95,.5f,1,0);}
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
        if(app.busy){feedback="Wait for the current import to finish";return;}
        feedback="";app.scan(issues->app.library.importFiles(files,issues),false);tab=1;page=0;refresh();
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
        }else if(tab==1)g.drawString(font,font.plainSubstrByWidth(feedback.isEmpty()?"Drop recordings here · "+app.status:feedback,w),x,78,0xffb2cec6);
    }
    static String time(int seconds){return String.format(Locale.ROOT,"%d:%02d",seconds/60,seconds%60);}
    public boolean isPauseScreen(){return false;}
    public void onClose(){
        if(preview!=null)app.mixer.cut(preview);
        if(minecraft.level==null){app.score.reset();app.mixer.clear();}
        app.save();minecraft.setScreen(parent);
    }
}
