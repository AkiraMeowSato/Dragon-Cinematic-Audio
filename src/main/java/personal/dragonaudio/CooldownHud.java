package personal.dragonaudio;

import net.magister.liberanimalium.chassis.FaunaCreature;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

public final class CooldownHud {
    private static FaunaCreature mount;
    private static AbilityCooldown tracker;

    static void clear() {
        mount = null;
        tracker = null;
    }

    static void tick(Minecraft client) {
        var dragon = client.player == null ? null : Dragon.of(client.player.getVehicle());
        if (dragon == null || dragon.getControllingPassenger() != client.player || !dragon.isAlive()
                || (Dragon.ability(dragon) == null && Dragon.cooldownLength(dragon) <= 0)) {
            clear();
            return;
        }
        if (mount != dragon) {
            mount = dragon;
            tracker = new AbilityCooldown();
        }
        tracker.sample(Dragon.cooldown(dragon), Dragon.charges(dragon),
                Dragon.channelling(dragon),
                Util.getMillis(), dragon.level().tickRateManager().millisecondsPerTick());
    }

    public static void requested() {
        if (DragonClient.instance == null || !DragonClient.instance.cfg.on("enabled")) return;
        tick(Minecraft.getInstance());
        if (tracker != null) tracker.request(Util.getMillis());
    }

    public static void notice(String key, String dragon) {
        var player = Minecraft.getInstance().player;
        if (tracker == null || player == null || player.getVehicle() != mount
                || !mount.getDisplayName().getString().equals(dragon)) return;
        switch (key) {
            case "liberanimalium.ability.cooldown", "liberanimalium.ability.cannot_use",
                 "liberanimalium.ability.no_stamina", "liberanimalium.ability.not_bonded" -> tracker.refused();
        }
    }

    static void render(Minecraft client, GuiGraphics graphics) {
        if (tracker == null || client.player.getVehicle() != mount || client.screen != null) return;
        var info = client.getConnection() == null ? null : client.getConnection().getPlayerInfo(client.player.getUUID());
        int ping = info == null ? 0 : Math.max(0, info.getLatency());
        long now = Util.getMillis();
        String prefix = "hud.dragon_cinematic_audio.cooldown.";
        var state = tracker.state(now,ping);
        Component label = switch (state) {
            case ESTIMATE -> Component.translatable(prefix + "estimate", (int)Math.ceil(tracker.estimateMillis(now, ping) / 1000));
            case WAITING -> Component.translatable(prefix + "waiting");
            case UNCONFIRMED -> Component.translatable(prefix + "unconfirmed");
            case ACTIVE -> Component.translatable(prefix + "active");
            case ENDED -> Component.translatable(prefix + "ended");
        };
        int accent = switch (state) {
            case WAITING, UNCONFIRMED -> 0xffe3b778;
            case ACTIVE, ENDED -> 0xff92d6bd;
            case ESTIMATE -> 0xffb7a0ea;
        };
        int width = client.font.width(label) + 15;
        int right = Math.min(graphics.guiWidth()-3, graphics.guiWidth()/2+120);
        int left = Math.max(2,right-width);
        int y = graphics.guiHeight()-43;
        graphics.fill(left,y,right,y+16,0xd5181b29);
        graphics.fill(left+1,y+1,left+3,y+13,accent);
        graphics.fill(left+5,y+5,left+10,y+6,accent);
        graphics.fill(left+6,y+6,left+9,y+8,accent);
        graphics.fill(left+5,y+9,left+10,y+10,accent);
        graphics.drawString(client.font,label,left+12,y+2,0xffeeeaf4);
        int maximum=Dragon.cooldownLength(mount);
        int remaining=Dragon.cooldown(mount);
        graphics.fill(left+4,y+13,right-2,y+15,0xff363549);
        if(maximum>0 && remaining>0){
            int span=right-left-6;
            int fill=Math.max(1,Math.round(span*Math.min(1f,(float)remaining/maximum)));
            graphics.fill(left+4,y+13,left+4+fill,y+15,accent);
        }
    }
}
