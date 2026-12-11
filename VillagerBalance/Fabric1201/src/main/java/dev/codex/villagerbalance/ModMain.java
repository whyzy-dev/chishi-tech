package dev.codex.villagerbalance;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.screenhandler.v1.ExtendedScreenHandlerType;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.screen.ScreenHandlerType;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

public final class ModMain implements ModInitializer {
    public static final String ID = "villager_balance";
    public static final Identifier EXPIRED = id("expired");
    public static final Identifier ANNOUNCEMENT = id("announcement");
    public static final Identifier ANNOUNCEMENT_SEEN = id("announcement_seen");
    public static final ScreenHandlerType<BalanceTradeHandler> TRADE_SCREEN = Registry.register(
            Registries.SCREEN_HANDLER, id("trade"), new ExtendedScreenHandlerType<>(BalanceTradeHandler::new));

    public static Identifier id(String path) {
        return new Identifier(ID, path);
    }

    @Override
    public void onInitialize() {
        BalanceCommand.register();
        ServerPlayNetworking.registerGlobalReceiver(ANNOUNCEMENT_SEEN, (server, player, handler, buf, sender) ->
                server.execute(() -> BalanceState.get(server).markAnnouncementSeen(player.getUuid())));
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            BalanceState state = BalanceState.get(server);
            if (state.expired()) {
                EmeraldPurge.cleanPlayer(handler.player);
                EmeraldPurge.syncPhase(handler.player);
            } else if (state.registerPlayer(handler.player.getUuid(), server.getOverworld().getTime())) {
                EmeraldGrant.deliver(handler.player);
            }
            if (!state.hasSeenAnnouncement(handler.player.getUuid())
                    && ServerPlayNetworking.canSend(handler.player, ANNOUNCEMENT)) {
                sender.sendPacket(ANNOUNCEMENT, PacketByteBufs.empty());
            }
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            BalanceState state = BalanceState.get(server);
            if (state.advance(server.getOverworld().getTime())) {
                EmeraldPurge.activate(server);
                server.getPlayerManager().broadcast(Text.translatable("message.villager_balance.expired"), false);
            }
            if (state.expired()) {
                EmeraldPurge.tick(server);
            }
        });
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            if (BalanceState.get(server).expired()) {
                EmeraldPurge.activate(server);
            }
        });
        ServerLifecycleEvents.END_DATA_PACK_RELOAD.register((server, manager, success) -> {
            if (success && BalanceState.get(server).expired()) {
                EmeraldPurge.removeRecipes(server);
            }
        });
        ServerChunkEvents.CHUNK_LOAD.register(EmeraldPurge::chunkLoaded);
        ServerChunkEvents.CHUNK_UNLOAD.register(EmeraldPurge::chunkUnloaded);
        ServerEntityEvents.ENTITY_LOAD.register(EmeraldPurge::entityLoaded);
        ServerLifecycleEvents.SERVER_STOPPED.register(EmeraldPurge::serverStopped);
    }
}
