package dev.codex.villagerbalance;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import it.unimi.dsi.fastutil.ints.Int2ObjectMaps;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.block.Blocks;
import net.minecraft.block.entity.BarrelBlockEntity;
import net.minecraft.entity.EntityType;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.loot.LootPool;
import net.minecraft.loot.LootTable;
import net.minecraft.loot.context.LootContextParameterSet;
import net.minecraft.loot.context.LootContextTypes;
import net.minecraft.loot.entry.ItemEntry;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.network.packet.c2s.play.ClickSlotC2SPacket;
import net.minecraft.network.packet.c2s.play.SelectMerchantTradeC2SPacket;
import net.minecraft.screen.MerchantScreenHandler;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.village.TradeOffer;
import net.minecraft.village.TradeOfferList;
import net.minecraft.village.VillagerProfession;

import java.util.UUID;

public final class BalanceGameTests implements FabricGameTest {
    @GameTest(templateName = FabricGameTest.EMPTY_STRUCTURE)
    public void parcelAndDeadline(TestContext test) {
        int total = 0;
        for (ItemStack barrels : EmeraldGrant.parcel()) {
            int perBarrel = 0;
            for (NbtElement item : barrels.getSubNbt("BlockEntityTag").getList("Items", NbtElement.COMPOUND_TYPE)) {
                ItemStack stack = ItemStack.fromNbt((NbtCompound) item);
                test.assertTrue(stack.isOf(Items.EMERALD) && stack.getCount() <= 64, "Expected a legal emerald stack");
                perBarrel += stack.getCount();
            }
            total += perBarrel * barrels.getCount();
        }
        test.assertTrue(total == 10_000, "Delivery must contain precisely 10,000 emeralds");
        var state = new BalanceState();
        UUID player = UUID.randomUUID();
        test.assertFalse(state.hasSeenAnnouncement(player), "First join has no announcement receipt");
        state.markAnnouncementSeen(player);
        test.assertTrue(state.registerPlayer(player, 800), "First join grants emeralds");
        state = BalanceState.read(state.writeNbt(new NbtCompound()));
        test.assertTrue(state.hasSeenAnnouncement(player), "Announcement receipt survives saving and loading");
        test.assertFalse(state.registerPlayer(player, 900), "Rejoining must not grant emeralds again");
        test.assertFalse(state.advance(24_799), "Still active one tick before the deadline");
        test.assertTrue(state.advance(24_800), "Expire after exactly one game day");
        var saved = BalanceState.read(state.writeNbt(new NbtCompound()));
        test.assertTrue(saved.expired(), "Expiration survives saving and loading");
        test.assertTrue(saved.hasSeenAnnouncement(player), "Expiration preserves announcement receipts");
        test.assertFalse(saved.hasSeenAnnouncement(UUID.randomUUID()), "Announcement receipt is per player");
        test.assertFalse(BalanceState.read(new NbtCompound()).hasSeenAnnouncement(player),
                "Existing saves without receipts can show the announcement");
        test.assertFalse(saved.registerPlayer(UUID.randomUUID(), 25_000), "Late joiners cannot regain emeralds");

        var rescheduled = new BalanceState();
        rescheduled.registerPlayer(player, 800);
        test.assertTrue(rescheduled.reschedule(1000, 220), "Active countdown can be rescheduled");
        rescheduled = BalanceState.read(rescheduled.writeNbt(new NbtCompound()));
        test.assertTrue(rescheduled.remainingTicks(1100) == 120, "New deadline survives saving and loading");
        test.assertFalse(rescheduled.registerPlayer(player, 1100), "Rescheduling does not grant emeralds again");
        test.assertFalse(rescheduled.advance(1219), "Wait for the changed deadline");
        test.assertTrue(rescheduled.advance(1220), "Expire at the changed deadline");
        test.complete();
    }

    @GameTest(templateName = FabricGameTest.EMPTY_STRUCTURE, tickLimit = 180)
    public void livePurgeAndMerchantTrade(TestContext test) throws CommandSyntaxException {
        var world = test.getWorld();
        var server = world.getServer();
        var state = BalanceState.get(server);
        var console = server.getCommandSource();
        var commands = server.getCommandManager().getDispatcher();
        test.assertTrue(commands.execute("villagerbalance time", console) == 1, "Countdown can be queried");
        commands.execute("villagerbalance time 1d", console);
        test.assertTrue(state.remainingTicks(world.getTime()) == 24_000, "Command accepts game days");
        commands.execute("villagerbalance time 3s", console);
        test.assertTrue(state.remainingTicks(world.getTime()) == 60, "Command accepts seconds and resets the deadline");
        expectCommandFailure(test, console.withLevel(0), "villagerbalance time 0");
        expectCommandFailure(test, console, "villagerbalance time -1t");
        var player = test.createMockCreativeServerPlayerInWorld();
        test.assertTrue(state.remainingTicks(world.getTime()) == 60, "First join preserves the configured deadline");
        var inventory = player.getInventory();
        var pos = test.getAbsolutePos(new BlockPos(1, 1, 1));
        player.refreshPositionAndAngles(pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5, 0, 0);
        test.assertTrue(inventory.main.stream().filter(stack -> stack.isOf(Items.BARREL))
                .mapToInt(ItemStack::getCount).sum() == 6, "A real join must deliver six loaded barrels");
        var survival = test.createMockSurvivalPlayer();
        world.setBlockState(pos, Blocks.BARREL.getDefaultState());
        test.assertTrue(BlockItem.writeNbtToBlockEntity(world, survival, pos, EmeraldGrant.parcel().get(0)),
                "A non-operator can place a loaded barrel");
        var barrel = (BarrelBlockEntity) world.getBlockEntity(pos);
        test.assertTrue(barrel.getStack(0).isOf(Items.EMERALD), "Placed barrel must contain emeralds");
        barrel.setStack(0, new ItemStack(Items.IRON_INGOT, 3));
        player.getEnderChestInventory().setStack(0, new ItemStack(Items.EMERALD_ORE, 2));
        inventory.setStack(8, new ItemStack(Items.EMERALD, 6));
        world.setBlockState(pos.east(), Blocks.EMERALD_BLOCK.getDefaultState());
        world.setBlockState(pos.east(2), Blocks.EMERALD_ORE.getDefaultState());
        world.setBlockState(pos.east(3), Blocks.DEEPSLATE_EMERALD_ORE.getDefaultState());
        var drop = test.spawnItem(Items.EMERALD, new BlockPos(1, 2, 1));
        drop.setPickupDelay(200);
        var villager = test.spawnEntity(EntityType.VILLAGER, new BlockPos(1, 2, 2));
        villager.setAiDisabled(true);
        villager.setVillagerData(villager.getVillagerData().withProfession(VillagerProfession.FARMER));
        var buy = new TradeOffer(new ItemStack(Items.EMERALD, 2), new ItemStack(Items.APPLE), 1, 2, 0);
        var sell = new TradeOffer(new ItemStack(Items.COAL, 10), new ItemStack(Items.EMERALD, 3), 1, 2, 0);
        var offers = new TradeOfferList();
        offers.add(buy);
        offers.add(sell);
        villager.setOffers(offers);
        villager.interactMob(player, Hand.MAIN_HAND);
        test.assertTrue(player.currentScreenHandler.getClass() == MerchantScreenHandler.class,
                "Vanilla trading before expiration");
        commands.execute("villagerbalance time 0", console);

        test.waitAndRun(65, () -> {
            test.assertTrue(state.expired(), "Zero-delay command must trigger expiration");
            expectCommandFailure(test, console, "villagerbalance time 1d");
            test.assertTrue(player.currentScreenHandler == player.playerScreenHandler, "Old merchant UI must close");
            test.assertTrue(inventory.getStack(8).isEmpty() && player.getEnderChestInventory().getStack(0).isEmpty(),
                    "Player inventory and ender chest must be cleaned");
            test.assertTrue(inventory.getStack(0).isOf(Items.BARREL)
                    && inventory.getStack(0).getSubNbt("BlockEntityTag").getList("Items", NbtElement.COMPOUND_TYPE).isEmpty(),
                    "Portable delivery barrels must also be emptied");
            test.assertTrue(barrel.getStack(0).getCount() == 3 && barrel.getStack(1).isEmpty(),
                    "Block container must keep unrelated items and lose emeralds");
            test.assertTrue(drop.isRemoved(), "Existing emerald drops must be removed");
            for (int offset = 1; offset <= 3; offset++) {
                test.assertTrue(world.isAir(pos.east(offset)), "Emerald block or ore remains in the chunk");
            }
            test.assertFalse(world.setBlockState(pos.east(), Blocks.EMERALD_BLOCK.getDefaultState()),
                    "Emerald block placement must be rejected after expiration");
            var recipes = world.getRecipeManager();
            test.assertTrue(recipes.get(new Identifier("emerald")).isEmpty()
                    && recipes.get(new Identifier("emerald_block")).isEmpty()
                    && recipes.get(new Identifier("emerald_from_smelting_emerald_ore")).isEmpty()
                    && recipes.get(new Identifier("diamond_block")).isPresent(), "Only emerald recipes should be removed");
            var loot = LootTable.builder().pool(LootPool.builder().with(ItemEntry.builder(Items.EMERALD)))
                    .pool(LootPool.builder().with(ItemEntry.builder(Items.DIAMOND))).build();
            var generated = loot.generateLoot(new LootContextParameterSet.Builder(world).build(LootContextTypes.EMPTY));
            test.assertTrue(generated.size() == 1 && generated.get(0).isOf(Items.DIAMOND),
                    "New loot must exclude emeralds");

            villager.interactMob(player, Hand.MAIN_HAND);
            test.assertTrue(player.currentScreenHandler instanceof BalanceTradeHandler, "Vanilla interaction opens new trading");
            var handler = (BalanceTradeHandler) player.currentScreenHandler;
            test.assertTrue(handler.slots.size() == 39 && handler.getSlot(0).getStack().isEmpty()
                    && handler.getSlot(2).getStack().isEmpty(), "Native merchant slots do not hold preview stacks");
            inventory.setStack(8, new ItemStack(Items.DIAMOND_BLOCK, 64));
            inventory.setStack(9, new ItemStack(Items.DIAMOND_BLOCK, 3));
            clickOutput(player, SlotActionType.PICKUP);
            test.assertTrue(buy.getUses() == 0 && inventory.count(Items.DIAMOND_BLOCK) == 67,
                    "Enough funds in the backpack must not allow checkout");
            placePayment(player, 38);
            clickOutput(player, SlotActionType.PICKUP);
            test.assertTrue(buy.getUses() == 0 && handler.depositedCurrency(0).getCount() == 64,
                    "An insufficient deposit must remain in the payment slot");
            placePayment(player, 3);
            test.assertTrue(handler.depositedCurrency(0).getCount() == 67 && inventory.count(Items.DIAMOND_BLOCK) == 0,
                    "A second stack must add to the same payment slot");
            clickOutput(player, SlotActionType.PICKUP);
            test.assertTrue(inventory.count(Items.DIAMOND) == 3 && buy.getUses() == 1
                    && inventory.count(Items.APPLE) == 1, "Exchange must charge exactly 600 and return change");
            inventory.setStack(8, new ItemStack(Items.COAL, 14));
            player.networkHandler.onSelectMerchantTrade(new SelectMerchantTradeC2SPacket(1));
            clickOutput(player, SlotActionType.QUICK_MOVE);
            test.assertTrue(inventory.count(Items.COAL) == 14 && inventory.count(Items.GREEN_DYE) == 0,
                    "Selecting the offer must leave items in the backpack");
            placePayment(player, 38);
            test.assertTrue(handler.getSlot(0).getStack().isOf(Items.COAL)
                    && handler.getSlot(0).getStack().getCount() == 14, "Coal must occupy the real trading slot");
            clickOutput(player, SlotActionType.QUICK_MOVE);
            test.assertTrue(handler.getSlot(0).getStack().getCount() == 4 && inventory.count(Items.GREEN_DYE) == 3
                    && inventory.count(Items.EMERALD) == 0, "Exactly 10 coal must buy 3 green dye");
            clickOutput(player, SlotActionType.PICKUP);
            test.assertTrue(handler.getSlot(0).getStack().getCount() == 4 && inventory.count(Items.GREEN_DYE) == 3,
                    "Sold-out offers cannot be used again");
            player.closeHandledScreen();
            test.assertTrue(villager.getCustomer() == null && inventory.count(Items.COAL) == 4,
                    "Closing must return the leftover coal and release the villager");
            villager.discard();
            var trader = test.spawnEntity(EntityType.WANDERING_TRADER, new BlockPos(1, 2, 2));
            trader.getOffers().clear();
            trader.getOffers().add(new TradeOffer(new ItemStack(Items.EMERALD), new ItemStack(Items.SAND), 1, 1, 0));
            trader.interactMob(player, Hand.MAIN_HAND);
            test.assertTrue(player.currentScreenHandler instanceof BalanceTradeHandler,
                    "Wandering trader opens native merchant slots");
            inventory.setStack(8, new ItemStack(Items.DIAMOND_BLOCK, 34));
            placePayment(player, 38);
            player.closeHandledScreen();
            test.assertTrue(inventory.count(Items.DIAMOND_BLOCK) == 34 && inventory.count(Items.SAND) == 0,
                    "Closing before purchase must return all deposited blocks");
            trader.interactMob(player, Hand.MAIN_HAND);
            inventory.remove(stack -> stack.isOf(Items.DIAMOND_BLOCK), 34, inventory);
            inventory.setStack(8, new ItemStack(Items.DIAMOND_BLOCK, 34));
            placePayment(player, 38);
            clickOutput(player, SlotActionType.PICKUP);
            test.assertTrue(inventory.count(Items.DIAMOND_BLOCK) == 0 && inventory.count(Items.DIAMOND) == 9
                    && inventory.count(Items.SAND) == 1,
                    "Wandering trader uses the same exchange rate");
            player.closeHandledScreen();
            trader.discard();
            world.getServer().getPlayerManager().remove(player);
            player.discard();
            test.complete();
        });
    }

    private static void clickOutput(ServerPlayerEntity player, SlotActionType action) {
        clickSlot(player, 2, action);
    }

    private static void placePayment(ServerPlayerEntity player, int source) {
        clickSlot(player, source, SlotActionType.PICKUP);
        clickSlot(player, 0, SlotActionType.PICKUP);
    }

    private static void clickSlot(ServerPlayerEntity player, int slot, SlotActionType action) {
        var handler = player.currentScreenHandler;
        player.networkHandler.onClickSlot(new ClickSlotC2SPacket(handler.syncId, handler.getRevision(), slot, 0,
                action, ItemStack.EMPTY, Int2ObjectMaps.emptyMap()));
    }

    private static void expectCommandFailure(TestContext test, ServerCommandSource source, String command) {
        try {
            source.getServer().getCommandManager().getDispatcher().execute(command, source);
            test.assertTrue(false, "Expected command rejection: " + command);
        } catch (CommandSyntaxException expected) {
            // The dispatcher rejected the command.
        }
    }
}
