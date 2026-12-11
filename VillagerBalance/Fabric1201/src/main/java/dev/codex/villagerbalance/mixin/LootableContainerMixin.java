package dev.codex.villagerbalance.mixin;

import dev.codex.villagerbalance.LootableContainerAccess;
import net.minecraft.block.entity.LootableContainerBlockEntity;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(LootableContainerBlockEntity.class)
abstract class LootableContainerMixin implements LootableContainerAccess {
    @Shadow protected Identifier lootTableId;

    @Override
    public boolean villagerBalance$hasLootTable() {
        return lootTableId != null;
    }
}
