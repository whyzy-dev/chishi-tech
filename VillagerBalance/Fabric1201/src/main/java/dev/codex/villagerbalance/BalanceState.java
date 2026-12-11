package dev.codex.villagerbalance;

import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtHelper;
import net.minecraft.nbt.NbtList;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.PersistentState;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

public final class BalanceState extends PersistentState {
    static final long DAY_TICKS = 24_000;
    private long deadline = -1;
    private boolean expired;
    private final Set<UUID> granted = new HashSet<>();
    private final Set<UUID> announcementSeen = new HashSet<>();

    public static BalanceState get(MinecraftServer server) {
        return server.getOverworld().getPersistentStateManager()
                .getOrCreate(BalanceState::read, BalanceState::new, ModMain.ID);
    }

    static BalanceState read(NbtCompound nbt) {
        BalanceState state = new BalanceState();
        if (nbt.contains("Deadline", NbtElement.LONG_TYPE)) {
            state.deadline = nbt.getLong("Deadline");
        }
        state.expired = nbt.getBoolean("Expired");
        readPlayers(nbt, "Granted", state.granted);
        readPlayers(nbt, "AnnouncementSeen", state.announcementSeen);
        return state;
    }

    private static void readPlayers(NbtCompound nbt, String key, Set<UUID> players) {
        for (NbtElement uuid : nbt.getList(key, NbtElement.INT_ARRAY_TYPE)) {
            players.add(NbtHelper.toUuid(uuid));
        }
    }

    @Override
    public NbtCompound writeNbt(NbtCompound nbt) {
        nbt.putLong("Deadline", deadline);
        nbt.putBoolean("Expired", expired);
        nbt.put("Granted", writePlayers(granted));
        nbt.put("AnnouncementSeen", writePlayers(announcementSeen));
        return nbt;
    }

    private static NbtList writePlayers(Set<UUID> players) {
        NbtList list = new NbtList();
        players.forEach(uuid -> list.add(NbtHelper.fromUuid(uuid)));
        return list;
    }

    boolean hasSeenAnnouncement(UUID player) {
        return announcementSeen.contains(player);
    }

    void markAnnouncementSeen(UUID player) {
        if (announcementSeen.add(player)) {
            markDirty();
        }
    }

    boolean registerPlayer(UUID player, long gameTime) {
        if (expired) {
            return false;
        }
        if (deadline < 0) {
            deadline = gameTime + DAY_TICKS;
        }
        if (granted.add(player)) {
            markDirty();
            return true;
        }
        return false;
    }

    boolean advance(long gameTime) {
        if (expired || deadline < 0 || gameTime < deadline) {
            return false;
        }
        expired = true;
        granted.clear();
        markDirty();
        return true;
    }

    boolean reschedule(long gameTime, int delayTicks) {
        if (expired) {
            return false;
        }
        deadline = gameTime + delayTicks;
        markDirty();
        return true;
    }

    long remainingTicks(long gameTime) {
        return deadline < 0 ? -1 : Math.max(0, deadline - gameTime);
    }

    public boolean expired() {
        return expired;
    }
}
