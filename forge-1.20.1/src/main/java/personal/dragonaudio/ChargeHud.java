package personal.dragonaudio;

import net.magister.bookofdragons.entity.base.dragon.DragonBase;
import net.magister.liberanimalium.attack.runtime.AttackPhaseClock;
import net.magister.liberanimalium.chassis.component.ranged.OmniAttackHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

final class ChargeHud {
    private static final Component PLASMA = Component.translatable("hud.dragon_cinematic_audio.plasma_charge");
    private static final Component CHARGING = Component.translatable("hud.dragon_cinematic_audio.attack_charge");
    private static final Component FULL = Component.translatable("hud.dragon_cinematic_audio.full_charge");
    private DragonBase mount;
    private float previous, current;
    private boolean plasma;

    void tick(Minecraft client) {
        if (client.player == null || !(client.player.getVehicle() instanceof DragonBase dragon)
                || !dragon.isAlive() || dragon.getControllingPassenger() != client.player) {
            clear();
            return;
        }
        float progress = progress(dragon);
        if (progress < 0) { clear(); return; }
        previous = mount == dragon && progress >= current ? current : progress;
        current = progress;
        mount = dragon;
        plasma = "bookofdragons:fury_bolt".equals(dragon.componentRegistry.get(OmniAttackHandler.class).getAttackId().toString());
    }

    static float progress(DragonBase dragon) {
        var attack = dragon.componentRegistry.get(OmniAttackHandler.class);
        if (attack == null || !attack.isCharging() || attack.chargeTicks() <= 0
                || attack.phaseClock().phase() != AttackPhaseClock.Phase.CHARGE) {
            return -1;
        }
        // FAUNA derives this clock from the synchronized charging flag and the attack definition.
        return attack.phaseClock().progress();
    }

    void clear() {
        mount = null;
        previous = current = 0;
    }

    void render(Minecraft client, GuiGraphics graphics, float partialTick) {
        if (mount == null || client.player.getVehicle() != mount || client.screen != null) return;
        boolean full = current >= 1;
        float progress = full ? 1 : Mth.lerp(partialTick, previous, current);
        int cx = graphics.guiWidth() / 2;
        int y = graphics.guiHeight() / 2 + 17;
        int left = cx - 32;
        int extent = Math.round(64 * progress);
        int rim = plasma ? 0xff7e64ae : 0xff578f93;
        int glow = full ? 0xfff2d8ff : plasma ? 0xffb68aff : 0xff96e2e5;
        graphics.fill(left-2,y-2,cx+34,y+6,0xc4191427);
        graphics.fill(left-1,y-1,cx+33,y, rim);
        graphics.fill(left-1,y+4,cx+33,y+5,rim);
        graphics.fill(left,y,cx+32,y+4,0xff31273e);
        if(extent>0){
            graphics.fillGradient(left,y,left+extent,y+4,glow,plasma?0xff6443b4:0xff31656e);
            graphics.fill(left,y+1,left+extent,y+2,full?0xffffffff:0xffdfeaff);
            int head=left+extent-1;
            graphics.fill(head,y-1,head+1,y+5,0xfffaf2ff);
            if (plasma) {
                // A small luminous knot travels with the measured charge and pulses at capacity.
                float phase = (mount.tickCount + partialTick) * (full ? .28f : .16f);
                int radius = full ? 3 : 2;
                int halo = ((int)(76 + 28 * Mth.sin(phase)) << 24) | 0x00bd8aff;
                graphics.fill(head-radius-1,y-1,head+radius+2,y+5,halo);
                graphics.fill(head-radius,y-2,head+radius+1,y+6,halo);
                graphics.fill(head-1,y,head+2,y+4,0xffd4baff);
                graphics.fill(head-2,y+1,head+3,y+3,0xffe6d8ff);
                graphics.fill(head,y+1,head+1,y+3,0xffffffff);
            }
        }
        for(int i=1;i<8;i++)graphics.fill(left+8*i,y+3,left+8*i+1,y+4,0xff443854);
        graphics.drawCenteredString(client.font, full ? FULL : plasma ? PLASMA : CHARGING,
                cx, y+8, full ? 0xffffe6bc : 0xffe4d9fa);
    }
}
