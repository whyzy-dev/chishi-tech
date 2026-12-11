package dev.codex.villagerbalance.mixin;

import dev.codex.villagerbalance.BalanceTradeScreen;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.MerchantScreen;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(MerchantScreen.class)
abstract class MerchantScreenMixin {
    @Redirect(method = {"renderFirstBuyItem", "render"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/DrawContext;drawItemInSlot(Lnet/minecraft/client/font/TextRenderer;Lnet/minecraft/item/ItemStack;II)V"))
    private void villagerBalance$drawStackCount(DrawContext context, TextRenderer renderer, ItemStack stack,
                                                int x, int y) {
        if ((Object) this instanceof BalanceTradeScreen) {
            BalanceTradeScreen.drawTradeStackCount(context, renderer, stack, x, y);
        } else {
            context.drawItemInSlot(renderer, stack, x, y);
        }
    }
}
