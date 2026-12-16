package personal.dragonaudio;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

final class SpatialAudio {
    private SpatialAudio() {}

    static boolean blocked(Entity listener, Vec3 source) {
        return hits(listener, listener.getEyePosition(), source);
    }

    static boolean enclosed(Entity listener, Vec3 source) {
        Vec3 roof = source.add(0, 7, 0);
        return hits(listener, source, roof) && (hits(listener, source, source.add(4, 2, 0))
                || hits(listener, source, source.add(0, 2, 4)));
    }

    private static boolean hits(Entity listener, Vec3 from, Vec3 to) {
        return listener.level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, listener)).getType() != HitResult.Type.MISS;
    }

    static String impactSurface(Level level, Vec3 position) {
        BlockPos center = BlockPos.containing(position);
        if (level.getFluidState(center).is(FluidTags.WATER)) return "water";
        String hit = solidSurface(level, center);
        if (hit != null) return hit;
        for (var direction : Direction.values()) {
            hit = solidSurface(level, BlockPos.containing(position.add(direction.getStepX() * .45,
                    direction.getStepY() * .45, direction.getStepZ() * .45)));
            if (hit != null) return hit;
        }
        return level.getFluidState(center.below()).is(FluidTags.WATER) ? "water" : "air";
    }

    private static String solidSurface(Level level, BlockPos position) {
        var block = level.getBlockState(position);
        if (block.getCollisionShape(level, position).isEmpty()) return null;
        return block.is(BlockTags.MINEABLE_WITH_SHOVEL) ? "earth" : "stone";
    }
}
