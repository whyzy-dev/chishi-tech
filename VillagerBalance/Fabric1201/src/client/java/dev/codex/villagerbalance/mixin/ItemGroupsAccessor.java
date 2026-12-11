package dev.codex.villagerbalance.mixin;

import net.minecraft.item.ItemGroup;
import net.minecraft.item.ItemGroups;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ItemGroups.class)
public interface ItemGroupsAccessor {
    @Accessor("displayContext")
    static void villagerBalance$setDisplayContext(ItemGroup.DisplayContext context) {
        throw new AssertionError();
    }
}
