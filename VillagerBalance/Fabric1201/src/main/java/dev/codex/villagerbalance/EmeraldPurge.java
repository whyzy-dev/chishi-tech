package dev.codex.villagerbalance;

import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.LootableContainerBlockEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.FallingBlockEntity;
import net.minecraft.entity.InventoryOwner;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.decoration.ItemFrameEntity;
import net.minecraft.entity.mob.EndermanEntity;
import net.minecraft.entity.vehicle.VehicleInventory;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.network.packet.s2c.play.SynchronizeRecipesS2CPacket;
import net.minecraft.recipe.Ingredient;
import net.minecraft.recipe.Recipe;
import net.minecraft.recipe.RecipeManager;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.Slot;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.chunk.ChunkSection;
import net.minecraft.world.chunk.WorldChunk;

import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class EmeraldPurge {
    private static final int CHUNKS_PER_TICK = 16;
    private static final Map<ServerWorld, Set<WorldChunk>> LOADED = new HashMap<>();
    private static final Set<WorldChunk> PENDING_CHUNKS = new LinkedHashSet<>();
    private static final Set<Entity> PENDING_ENTITIES = new LinkedHashSet<>();

    private EmeraldPurge() {
    }

    public static boolean isActive(ServerWorld world) {
        MinecraftServer server = world.getServer();
        return server.getOverworld() != null && BalanceState.get(server).expired();
    }

    public static boolean isForbidden(ItemStack stack) {
        return stack.isOf(Items.EMERALD) || stack.isOf(Items.EMERALD_ORE)
                || stack.isOf(Items.DEEPSLATE_EMERALD_ORE) || stack.isOf(Items.EMERALD_BLOCK);
    }

    public static boolean isForbidden(BlockState state) {
        return state.isOf(Blocks.EMERALD_ORE) || state.isOf(Blocks.DEEPSLATE_EMERALD_ORE)
                || state.isOf(Blocks.EMERALD_BLOCK);
    }

    static void chunkLoaded(ServerWorld world, WorldChunk chunk) {
        LOADED.computeIfAbsent(world, ignored -> new LinkedHashSet<>()).add(chunk);
        if (isActive(world)) {
            PENDING_CHUNKS.add(chunk);
        }
    }

    static void chunkUnloaded(ServerWorld world, WorldChunk chunk) {
        Set<WorldChunk> chunks = LOADED.get(world);
        if (chunks != null) {
            chunks.remove(chunk);
        }
        PENDING_CHUNKS.remove(chunk);
    }

    static void entityLoaded(Entity entity, ServerWorld world) {
        if (isActive(world)) {
            PENDING_ENTITIES.add(entity);
        }
    }

    static void serverStopped(MinecraftServer server) {
        LOADED.keySet().removeIf(world -> world.getServer() == server);
        PENDING_CHUNKS.removeIf(chunk -> chunk.getWorld().getServer() == server);
        PENDING_ENTITIES.removeIf(entity -> entity.getServer() == server);
    }

    static void activate(MinecraftServer server) {
        removeRecipes(server);
        for (ServerWorld world : server.getWorlds()) {
            PENDING_CHUNKS.addAll(LOADED.getOrDefault(world, Set.of()));
            world.iterateEntities().forEach(PENDING_ENTITIES::add);
        }
        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            cleanPlayer(player);
            player.closeHandledScreen();
            syncPhase(player);
        }
    }

    static void tick(MinecraftServer server) {
        for (Entity entity : List.copyOf(PENDING_ENTITIES)) {
            if (entity.getServer() == server) {
                PENDING_ENTITIES.remove(entity);
                if (!entity.isRemoved() && !(entity instanceof ServerPlayerEntity)) {
                    cleanEntity(entity);
                }
            }
        }
        // Block changes can load neighboring chunks, so keep their callbacks outside this iteration.
        List<WorldChunk> batch = PENDING_CHUNKS.stream()
                .filter(chunk -> chunk.getWorld().getServer() == server).limit(CHUNKS_PER_TICK).toList();
        PENDING_CHUNKS.removeAll(batch);
        for (WorldChunk chunk : batch) {
            cleanChunk((ServerWorld) chunk.getWorld(), chunk);
        }
        server.getPlayerManager().getPlayerList().forEach(EmeraldPurge::cleanPlayer);
    }

    static void syncPhase(ServerPlayerEntity player) {
        if (ServerPlayNetworking.canSend(player, ModMain.EXPIRED)) {
            ServerPlayNetworking.send(player, ModMain.EXPIRED, PacketByteBufs.empty());
        }
    }

    static void removeRecipes(MinecraftServer server) {
        RecipeManager manager = server.getRecipeManager();
        List<Recipe<?>> remaining = manager.values().stream()
                .filter(recipe -> !isForbidden(recipe.getOutput(server.getRegistryManager()))
                        && recipe.getIngredients().stream().noneMatch(EmeraldPurge::requiresForbiddenItem))
                .toList();
        if (remaining.size() != manager.values().size()) {
            manager.setRecipes(remaining);
            server.getPlayerManager().sendToAll(new SynchronizeRecipesS2CPacket(remaining));
        }
    }

    private static boolean requiresForbiddenItem(Ingredient ingredient) {
        ItemStack[] choices = ingredient.getMatchingStacks();
        return choices.length > 0 && Arrays.stream(choices).allMatch(EmeraldPurge::isForbidden);
    }

    static void cleanPlayer(ServerPlayerEntity player) {
        cleanInventory(player.getInventory());
        cleanInventory(player.getEnderChestInventory());
        ScreenHandler handler = player.currentScreenHandler;
        if (cleanStack(handler.getCursorStack()) && handler.getCursorStack().isEmpty()) {
            handler.setCursorStack(ItemStack.EMPTY);
        }
        for (Slot slot : handler.slots) {
            if (slot.inventory != player.getInventory() && cleanStack(slot.getStack())) {
                slot.markDirty();
            }
        }
    }

    static void cleanChunk(ServerWorld world, WorldChunk chunk) {
        ChunkSection[] sections = chunk.getSectionArray();
        BlockPos.Mutable pos = new BlockPos.Mutable();
        for (int sectionIndex = 0; sectionIndex < sections.length; sectionIndex++) {
            ChunkSection section = sections[sectionIndex];
            if (!section.hasAny(EmeraldPurge::isForbidden)) {
                continue;
            }
            int baseY = world.sectionIndexToCoord(sectionIndex) * 16;
            for (int y = 0; y < 16; y++) {
                for (int z = 0; z < 16; z++) {
                    for (int x = 0; x < 16; x++) {
                        if (isForbidden(section.getBlockState(x, y, z))) {
                            pos.set(chunk.getPos().getStartX() + x, baseY + y, chunk.getPos().getStartZ() + z);
                            world.setBlockState(pos, Blocks.AIR.getDefaultState(), Block.NOTIFY_LISTENERS);
                        }
                    }
                }
            }
        }
        for (BlockPos blockPos : chunk.getBlockEntityPositions()) {
            BlockEntity blockEntity = chunk.getBlockEntity(blockPos);
            if (blockEntity instanceof Inventory inventory
                    && (!(blockEntity instanceof LootableContainerBlockEntity lootable)
                    || !((LootableContainerAccess) lootable).villagerBalance$hasLootTable())) {
                cleanInventory(inventory);
            }
        }
    }

    private static void cleanEntity(Entity entity) {
        if (entity instanceof ItemEntity drop && cleanStack(drop.getStack())) {
            if (drop.getStack().isEmpty()) {
                drop.discard();
            } else {
                drop.setStack(drop.getStack().copy());
            }
        }
        if (entity instanceof ItemFrameEntity frame && cleanStack(frame.getHeldItemStack())) {
            frame.setHeldItemStack(frame.getHeldItemStack().copy(), false);
        }
        if (entity instanceof FallingBlockEntity falling && isForbidden(falling.getBlockState())) {
            falling.discard();
        }
        if (entity instanceof EndermanEntity enderman && enderman.getCarriedBlock() != null
                && isForbidden(enderman.getCarriedBlock())) {
            enderman.setCarriedBlock(null);
        }
        if (entity instanceof VehicleInventory vehicle && vehicle.getLootTableId() == null) {
            cleanInventory(vehicle);
        }
        if (entity instanceof InventoryOwner owner) {
            cleanInventory(owner.getInventory());
        }
        if (entity instanceof LivingEntity living) {
            for (EquipmentSlot slot : EquipmentSlot.values()) {
                ItemStack stack = living.getEquippedStack(slot);
                if (cleanStack(stack) && stack.isEmpty()) {
                    living.equipStack(slot, ItemStack.EMPTY);
                }
            }
        }
    }

    private static void cleanInventory(Inventory inventory) {
        boolean changed = false;
        for (int i = 0; i < inventory.size(); i++) {
            changed |= cleanStack(inventory.getStack(i));
        }
        if (changed) {
            inventory.markDirty();
        }
    }

    public static boolean cleanStack(ItemStack stack) {
        if (isForbidden(stack)) {
            stack.setCount(0);
            return true;
        }
        NbtCompound nbt = stack.getNbt();
        return nbt != null && (cleanContents(nbt) | (nbt.contains("BlockEntityTag", NbtElement.COMPOUND_TYPE)
                && cleanContents(nbt.getCompound("BlockEntityTag"))));
    }

    private static boolean cleanContents(NbtCompound container) {
        NbtList items = container.getList("Items", NbtElement.COMPOUND_TYPE);
        boolean changed = false;
        for (int index = items.size() - 1; index >= 0; index--) {
            NbtCompound itemNbt = items.getCompound(index);
            ItemStack item = ItemStack.fromNbt(itemNbt);
            if (cleanStack(item)) {
                if (item.isEmpty()) {
                    items.remove(index);
                } else {
                    item.writeNbt(itemNbt);
                }
                changed = true;
            }
        }
        return changed;
    }
}
