package personal.dragonaudio;

final class Motion {
    /** Faster than level flight at full throttle, in blocks per tick: the air starts to whistle. */
    static final double FAST=1.5;
    /** Close to the fastest dive, where the whistle does not wait. */
    static final double TOP=2.0;
    static final int WHISTLE_AFTER=40;
    boolean ready, airborne, diving, whistling;
    int diveTicks;
    double speed, vertical, intensity;
    int falling, leveling;
    String state="Grounded";
    record Change(boolean takeoff,boolean land,boolean fold,boolean pullout,boolean surge,boolean brake) {}
    Change sample(boolean flying,boolean glide,boolean hover,boolean climbing,double pitch,double dx,double dy,double dz) {
        double raw=Math.sqrt(dx*dx+dy*dy+dz*dz);
        if(raw>9 || !Double.isFinite(raw)) {reset();return new Change(false,false,false,false,false,false);}
        boolean initial=!ready, priorAir=airborne, priorDive=diving;
        double priorSpeed=speed,priorVertical=vertical;
        speed=initial?raw:speed+(raw-speed)*0.24;
        vertical=initial?dy:vertical+(dy-vertical)*0.30;
        airborne=flying;
        double descent=-vertical;
        double downwardAcceleration=priorVertical-vertical;
        boolean pitchedDown=pitch>=16;
        boolean committedDescent=descent>=.58 && descent>=speed*.48;
        boolean entering=descent>=.30 && descent>=speed*.30
            && (pitchedDown || committedDescent)
            && (downwardAcceleration>=.014 || committedDescent || falling>0);
        falling=flying && entering?falling+1:0;
        boolean recovering=descent<.18 || descent<speed*.19
            || (pitch<7 && downwardAcceleration<-.025 && descent<.48);
        leveling=recovering?leveling+1:0;
        if(!flying || leveling>=3) diving=false;
        else if(falling>16 && speed>=.39) diving=true;
        diveTicks=diving?priorDive?diveTicks+1:falling:0;
        whistling=diving && (whistling ? speed>=FAST*.9 : speed>=TOP || speed>=FAST && diveTicks>=WHISTLE_AFTER);
        double target=diving?Clamp.value(.22+(descent-.30)*.43+(speed-.40)*.12,0.20,1):0;
        intensity+=(target-intensity)*(diving?.13:.072);
        state=!flying?"Grounded":diving?(intensity>.74?"Extreme dive":"Diving"):hover?"Hovering":climbing?"Climbing":glide?"Gliding":speed>1.15?"Fast flight":"Flying";
        ready=true;
        return new Change(!initial&&!priorAir&&flying,!initial&&priorAir&&!flying,!priorDive&&diving,priorDive&&!diving&&flying,
            !initial&&speed-priorSpeed>.12,!initial&&priorSpeed-speed>.12);
    }
    void reset(){ready=false;airborne=false;diving=whistling=false;diveTicks=0;speed=vertical=intensity=0;falling=leveling=0;state="Grounded";}
}
