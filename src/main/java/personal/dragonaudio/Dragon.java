package personal.dragonaudio;

import net.magister.liberanimalium.body.combat.*;
import net.magister.liberanimalium.body.keeping.Keeping;
import net.magister.liberanimalium.body.locomotion.Motor;
import net.magister.liberanimalium.body.needs.NeedsValues;
import net.magister.liberanimalium.body.state.FlightTells;
import net.magister.liberanimalium.chassis.FaunaCreature;
import net.magister.liberanimalium.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;

/** Everything the mod reads from a dragon. FAUNA's own animals, such as yaks and eels, are not dragons here. */
final class Dragon {
    private Dragon() {}

    static Profiles.Species species(Entity entity) {
        if (!(entity instanceof FaunaCreature)) return null;
        var key = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType());
        return key != null && key.getNamespace().equals("bookofdragons") ? Profiles.BY_ID.get(key.getPath()) : null;
    }
    /** The species as this one dragon uses it, with its own sounds if it was given any. */
    static Profiles.Species self(Entity entity) {
        var species = species(entity);
        return species == null ? null : species.only(id(entity));
    }
    static String id(Entity entity) { return "@" + entity.getUUID(); }
    static FaunaCreature of(Entity entity) { return species(entity) == null ? null : (FaunaCreature) entity; }
    /** Night Furies and Light Furies charge and fire the same kind of bolt. */
    static boolean plasma(String attack) { return attack.equals("fury_bolt") || attack.equals("light_fury_bolt"); }

    private static <T> T value(Entity dragon, Value<T> value, T otherwise) {
        var body = Fauna.body(dragon);
        return body != null && body.store().holds(value) ? body.store().get(value) : otherwise;
    }
    static boolean pose(Entity dragon, PoseFlag flag) {
        var body = Fauna.body(dragon);
        var poses = body == null ? null : body.get(Poses.FACET);
        return poses != null && poses.has(flag);
    }
    static boolean flying(FaunaCreature dragon) { var motor = Motor.of(dragon); return motor != null && motor.flying(); }
    /** Top speed in level flight, in blocks per tick. It differs from dragon to dragon. */
    static double cruise(FaunaCreature dragon) {
        var speed = dragon.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.FLYING_SPEED);
        return speed == null || !(speed.getValue() > .3) ? Motion.CRUISE : speed.getValue();
    }
    static boolean hovering(FaunaCreature dragon) { return Motor.of(dragon) != null && FlightTells.hovering(dragon); }
    static boolean climbing(FaunaCreature dragon) { return Motor.of(dragon) != null && FlightTells.climbing(dragon); }
    static boolean pushing(FaunaCreature dragon) { var motor = Motor.of(dragon); return motor != null && (motor.accelerating() || motor.boosting()); }
    static boolean slowing(FaunaCreature dragon) { var motor = Motor.of(dragon); return motor != null && (motor.diveBreaking() || motor.braking()); }
    static boolean rolling(FaunaCreature dragon) {
        var motor = Motor.of(dragon);
        return motor != null && motor.rolls() != null && motor.rolls().isActivelyRolling();
    }
    static float dodge(FaunaCreature dragon) { var motor = Motor.of(dragon); return motor == null ? 0 : motor.dodgeRoll(); }
    static float bank(FaunaCreature dragon) { return Motor.of(dragon) == null ? 0 : FlightTells.rollDegrees(dragon); }

    static boolean charging(FaunaCreature dragon) { return value(dragon, CombatValues.CHARGING, false) || value(dragon, CombatValues.WINDUP, 0) > 0; }
    static boolean breathing(FaunaCreature dragon) { return value(dragon, CombatValues.BREATHING, false); }
    static boolean channelling(FaunaCreature dragon) { return value(dragon, CombatValues.CHANNELLING, false); }
    static int cooldown(FaunaCreature dragon) { return value(dragon, CombatValues.ABILITY_COOLDOWN, 0); }
    static int cooldownLength(FaunaCreature dragon) { return value(dragon, CombatValues.ABILITY_COOLDOWN_MAX, 0); }
    static int charges(FaunaCreature dragon) { return value(dragon, CombatValues.ABILITY_CHARGES, -1); }
    /** The second ability's name, or null when this dragon has none. */
    static String ability(FaunaCreature dragon) {
        var combat = Combat.of(dragon);
        return combat == null || combat.secondary() == null ? null : combat.secondary().getId();
    }
    static boolean eating(FaunaCreature dragon) { return pose(dragon, PoseFlag.EATING) || value(dragon, NeedsValues.TELL_EATING, false); }
    static boolean sitting(FaunaCreature dragon) { return Keeping.sitOrdered(dragon); }
}
