package dev.codex.villagerbalance.mixin;

import dev.codex.villagerbalance.EmeraldPurge;
import net.minecraft.item.ItemStack;
import net.minecraft.loot.LootTable;
import net.minecraft.loot.context.LootContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import java.util.function.Consumer;

@Mixin(LootTable.class)
abstract class LootTableMixin {
    @ModifyVariable(method = "generateLoot(Lnet/minecraft/loot/context/LootContext;Ljava/util/function/Consumer;)V",
            at = @At("HEAD"), argsOnly = true)
    private Consumer<ItemStack> villagerBalance$filter(Consumer<ItemStack> output, LootContext lootContext,
                                                        Consumer<ItemStack> originalOutput) {
        if (!EmeraldPurge.isActive(lootContext.getWorld())) {
            return output;
        }
        return stack -> {
            EmeraldPurge.cleanStack(stack);
            if (!stack.isEmpty()) {
                output.accept(stack);
            }
        };
    }
}
