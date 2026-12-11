package dev.codex.villagerbalance;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.command.argument.TimeArgumentType;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.text.Text;

import static net.minecraft.server.command.CommandManager.argument;
import static net.minecraft.server.command.CommandManager.literal;

final class BalanceCommand {
    private static final String TIME_KEY = "commands.villager_balance.time.";
    private static final SimpleCommandExceptionType EXPIRED =
            new SimpleCommandExceptionType(Text.translatable(TIME_KEY + "expired"));

    private BalanceCommand() {
    }

    static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
                dispatcher.register(literal("villagerbalance")
                        .requires(source -> source.hasPermissionLevel(2))
                        .then(literal("time")
                                .executes(context -> showTime(context.getSource()))
                                .then(argument("delay", TimeArgumentType.time(0))
                                        .executes(context -> setTime(context.getSource(),
                                                context.getArgument("delay", Integer.class)))))));
    }

    private static int showTime(ServerCommandSource source) {
        var server = source.getServer();
        BalanceState state = BalanceState.get(server);
        long remainingTicks = state.remainingTicks(server.getOverworld().getTime());
        if (state.expired()) {
            source.sendFeedback(() -> Text.translatable(TIME_KEY + "expired"), false);
        } else if (remainingTicks < 0) {
            source.sendFeedback(() -> Text.translatable(TIME_KEY + "pending", BalanceState.DAY_TICKS), false);
        } else {
            source.sendFeedback(() -> Text.translatable(TIME_KEY + "remaining", remainingTicks), false);
        }
        return Command.SINGLE_SUCCESS;
    }

    private static int setTime(ServerCommandSource source, int delayTicks) throws CommandSyntaxException {
        var server = source.getServer();
        if (!BalanceState.get(server).reschedule(server.getOverworld().getTime(), delayTicks)) {
            throw EXPIRED.create();
        }
        source.sendFeedback(() -> Text.translatable(TIME_KEY + "updated", delayTicks), true);
        return Command.SINGLE_SUCCESS;
    }
}
