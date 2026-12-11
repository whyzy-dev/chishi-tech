package dev.codex.villagerbalance.mixin;

import dev.codex.villagerbalance.BalanceTradeHandler;
import net.minecraft.entity.passive.WanderingTraderEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(WanderingTraderEntity.class)
abstract class WanderingTraderMixin {
    @Redirect(method = "interactMob", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/entity/passive/WanderingTraderEntity;sendOffers(Lnet/minecraft/entity/player/PlayerEntity;Lnet/minecraft/text/Text;I)V"))
    private void villagerBalance$open(WanderingTraderEntity trader, PlayerEntity player, Text title, int level) {
        BalanceTradeHandler.open(trader, player, title, level);
    }
}
