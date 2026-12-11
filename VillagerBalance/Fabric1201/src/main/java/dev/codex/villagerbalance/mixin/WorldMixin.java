package dev.codex.villagerbalance.mixin;

import dev.codex.villagerbalance.EmeraldPurge;
import net.minecraft.block.BlockState;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(World.class)
abstract class WorldMixin {
    @Inject(method = "setBlockState(Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/block/BlockState;II)Z",
            at = @At("HEAD"), cancellable = true)
    private void villagerBalance$blockPlacement(BlockPos pos, BlockState state, int flags, int depth,
                                                CallbackInfoReturnable<Boolean> cir) {
        if ((Object) this instanceof ServerWorld world && EmeraldPurge.isForbidden(state)
                && EmeraldPurge.isActive(world)) {
            cir.setReturnValue(false);
        }
    }
}
