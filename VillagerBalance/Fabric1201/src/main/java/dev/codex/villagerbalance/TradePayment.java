package dev.codex.villagerbalance;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtHelper;

import java.util.List;

final class TradePayment {
    static final int DIAMONDS_PER_BLOCK = 9;

    record Payment(int firstRemaining, int secondRemaining, int diamondsRemaining, int blocksRemaining, int change) {
    }

    private TradePayment() {
    }

    static int diamondCost(ItemStack first, ItemStack second) {
        return BalanceTradeHandler.DIAMONDS_PER_EMERALD * (emeralds(first) + emeralds(second));
    }

    static int diamondValue(ItemStack stack) {
        if (stack.isOf(Items.DIAMOND)) {
            return stack.getCount();
        }
        return stack.isOf(Items.DIAMOND_BLOCK) ? stack.getCount() * DIAMONDS_PER_BLOCK : 0;
    }

    static Payment reserve(ItemStack firstCost, ItemStack secondCost, ItemStack firstInput, ItemStack secondInput,
                           int diamonds, int blocks) {
        // The last two stacks are used for counting only. Deposits can exceed a slot's stack limit.
        var inputs = List.of(firstInput, secondInput,
                new ItemStack(Items.DIAMOND, diamonds), new ItemStack(Items.DIAMOND_BLOCK, blocks));
        int[] counts = {firstInput.getCount(), secondInput.getCount(), diamonds, blocks};
        if (!reserveItem(firstCost, inputs, counts) || !reserveItem(secondCost, inputs, counts)) {
            return null;
        }

        int stillOwed = reserveCurrency(diamondCost(firstCost, secondCost), Items.DIAMOND, inputs, counts);
        int blocksNeeded = (stillOwed + DIAMONDS_PER_BLOCK - 1) / DIAMONDS_PER_BLOCK;
        if (reserveCurrency(blocksNeeded, Items.DIAMOND_BLOCK, inputs, counts) != 0) {
            return null;
        }

        return new Payment(counts[0], counts[1], counts[2], counts[3], blocksNeeded * DIAMONDS_PER_BLOCK - stillOwed);
    }

    private static int emeralds(ItemStack item) {
        return item.isOf(Items.EMERALD) ? item.getCount() : 0;
    }

    private static boolean reserveItem(ItemStack required, List<ItemStack> inputs, int[] counts) {
        if (required.isEmpty() || required.isOf(Items.EMERALD)) {
            return true;
        }
        int remaining = required.getCount();
        for (int i = 0; i < counts.length && remaining > 0; i++) {
            ItemStack supplied = inputs.get(i);
            if (ItemStack.areItemsEqual(required, supplied)
                    && (!required.hasNbt() || NbtHelper.matches(required.getNbt(), supplied.getNbt(), false))) {
                int amount = Math.min(remaining, counts[i]);
                counts[i] -= amount;
                remaining -= amount;
            }
        }
        return remaining == 0;
    }

    private static int reserveCurrency(int remaining, Item currency, List<ItemStack> inputs, int[] counts) {
        for (int i = 0; i < counts.length && remaining > 0; i++) {
            if (inputs.get(i).isOf(currency)) {
                int amount = Math.min(remaining, counts[i]);
                counts[i] -= amount;
                remaining -= amount;
            }
        }
        return remaining;
    }
}
