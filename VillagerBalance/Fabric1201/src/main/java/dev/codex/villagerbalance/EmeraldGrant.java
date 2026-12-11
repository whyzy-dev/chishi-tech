package dev.codex.villagerbalance;

import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.entity.ItemEntity;
import net.minecraft.inventory.Inventories;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.collection.DefaultedList;

import java.util.List;

final class EmeraldGrant {
    static final int GRANT = 10_000;
    private static final int BARREL_SLOTS = 27;
    private static final int STACK_SIZE = 64;

    private EmeraldGrant() {
    }

    static List<ItemStack> parcel() {
        int capacity = BARREL_SLOTS * STACK_SIZE;
        return List.of(barrels(GRANT / capacity, capacity), barrels(1, GRANT % capacity));
    }

    private static ItemStack barrels(int count, int emeraldsPerBarrel) {
        DefaultedList<ItemStack> contents = DefaultedList.ofSize(BARREL_SLOTS, ItemStack.EMPTY);
        for (int slot = 0; emeraldsPerBarrel > 0; slot++) {
            int amount = Math.min(STACK_SIZE, emeraldsPerBarrel);
            contents.set(slot, new ItemStack(Items.EMERALD, amount));
            emeraldsPerBarrel -= amount;
        }
        ItemStack barrel = new ItemStack(Items.BARREL, count);
        BlockItem.setBlockEntityNbt(barrel, BlockEntityType.BARREL, Inventories.writeNbt(new NbtCompound(), contents));
        return barrel;
    }

    static void deliver(ServerPlayerEntity player) {
        for (ItemStack barrel : parcel()) {
            int slot = player.getInventory().getEmptySlot();
            if (slot >= 0) {
                player.getInventory().setStack(slot, barrel);
            } else {
                ItemEntity overflow = player.dropItem(barrel, false, true);
                if (overflow != null) {
                    overflow.setOwner(player.getUuid());
                    overflow.setNeverDespawn();
                }
            }
        }
        player.getInventory().markDirty();
        player.sendMessage(Text.translatable("message.villager_balance.grant", GRANT));
    }
}
