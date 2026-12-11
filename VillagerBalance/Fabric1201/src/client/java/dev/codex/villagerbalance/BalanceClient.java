package dev.codex.villagerbalance;

import dev.codex.villagerbalance.mixin.ItemGroupsAccessor;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.client.gui.screen.ingame.HandledScreens;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.screen.MerchantScreenHandler;

public final class BalanceClient implements ClientModInitializer {
    private boolean expired;
    private ClientPlayNetworkHandler pendingAnnouncement;

    @Override
    public void onInitializeClient() {
        HandledScreens.<MerchantScreenHandler, BalanceTradeScreen>register(ModMain.TRADE_SCREEN,
                (handler, inventory, title) -> new BalanceTradeScreen((BalanceTradeHandler) handler, inventory, title));
        ClientPlayNetworking.registerGlobalReceiver(ModMain.EXPIRED,
                (client, handler, buf, sender) -> client.execute(() -> updatePhase(true)));
        ClientPlayNetworking.registerGlobalReceiver(ModMain.ANNOUNCEMENT,
                (client, handler, buf, sender) -> client.execute(() -> pendingAnnouncement = handler));
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (pendingAnnouncement != null && client.player != null && client.currentScreen == null) {
                var connection = pendingAnnouncement;
                pendingAnnouncement = null;
                if (client.getNetworkHandler() == connection) {
                    client.setScreen(new AnnouncementBook(client.textRenderer));
                    ClientPlayNetworking.send(ModMain.ANNOUNCEMENT_SEEN, PacketByteBufs.empty());
                }
            }
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            pendingAnnouncement = null;
            updatePhase(false);
        });
        ItemGroupEvents.MODIFY_ENTRIES_ALL.register((group, entries) -> {
            if (expired) {
                entries.getDisplayStacks().removeIf(EmeraldPurge::isForbidden);
                entries.getSearchTabStacks().removeIf(EmeraldPurge::isForbidden);
            }
        });
    }

    private void updatePhase(boolean expired) {
        if (this.expired != expired) {
            this.expired = expired;
            ItemGroupsAccessor.villagerBalance$setDisplayContext(null);
        }
    }
}
