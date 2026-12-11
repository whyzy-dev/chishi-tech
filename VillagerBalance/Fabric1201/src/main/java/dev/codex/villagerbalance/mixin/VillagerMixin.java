package dev.codex.villagerbalance.mixin;

import dev.codex.villagerbalance.BalanceTradeHandler;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(VillagerEntity.class)
abstract class VillagerMixin {
    @Redirect(method = "beginTradeWith", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/entity/passive/VillagerEntity;sendOffers(Lnet/minecraft/entity/player/PlayerEntity;Lnet/minecraft/text/Text;I)V"))
    private void villagerBalance$open(VillagerEntity villager, PlayerEntity player, Text title, int level) {
        BalanceTradeHandler.open(villager, player, title, level);
    }
}
