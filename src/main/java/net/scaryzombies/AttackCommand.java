package net.scaryzombies;

import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import java.util.List;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.DoubleArgument;
import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.permissions.PermissionCheck;
import net.minecraft.server.permissions.Permissions;
import net.neoforged.neoforge.common.ModConfigSpec.ConfigValue;
import net.neoforged.neoforge.common.ModConfigSpec.Range;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

final class AttackCommand {
    private static final List<ConfigValue<? extends Number>> SETTINGS = List.of(ScaryZombiesConfig.WINDUP_TICKS, ScaryZombiesConfig.REACH,
            ScaryZombiesConfig.START_RANGE, ScaryZombiesConfig.MAX_LAG_TICKS);

    private static final PermissionCheck PERMISSION = new PermissionCheck.Require(Permissions.COMMANDS_GAMEMASTER);

    static void register(RegisterCommandsEvent event) {
        LiteralArgumentBuilder<CommandSourceStack> attack = Commands.literal("attack")
                .executes(context -> show(context.getSource(), false))
                .then(Commands.literal("reset").executes(context -> {
                    SETTINGS.forEach(AttackCommand::reset);
                    return show(context.getSource(), true);
                }));
        addWholeNumber(attack, ScaryZombiesConfig.WINDUP_TICKS);
        addDecimal(attack, ScaryZombiesConfig.REACH);
        addDecimal(attack, ScaryZombiesConfig.START_RANGE);
        addWholeNumber(attack, ScaryZombiesConfig.MAX_LAG_TICKS);
        event.getDispatcher().register(Commands.literal(ScaryZombiesMod.MOD_ID)
                .requires(Commands.hasPermission(PERMISSION))
                .then(attack));
    }

    private static void addWholeNumber(LiteralArgumentBuilder<CommandSourceStack> parent, ConfigValue<Integer> setting) {
        Range<Integer> range = setting.getSpec().getRange();
        add(parent, setting, IntegerArgument.integer(range.getMin(), range.getMax()), Integer.class);
    }

    private static void addDecimal(LiteralArgumentBuilder<CommandSourceStack> parent, ConfigValue<Double> setting) {
        Range<Double> range = setting.getSpec().getRange();
        add(parent, setting, DoubleArgument.doubleArg(range.getMin(), range.getMax()), Double.class);
    }

    private static <T extends Number> void add(LiteralArgumentBuilder<CommandSourceStack> parent, ConfigValue<T> setting, ArgumentType<T> type, Class<T> kind) {
        parent.then(Commands.literal(setting.getPath().getLast()).then(Commands.argument("value", type).executes(context -> {
            setting.set(context.getArgument("value", kind));
            setting.save();
            return show(context.getSource(), true);
        })));
    }

    private static <T> void reset(ConfigValue<T> setting) {
        setting.set(setting.getDefault());
        setting.save();
    }

    private static int show(CommandSourceStack source, boolean changed) {
        StringBuilder text = new StringBuilder("Zombie attack:");
        for (ConfigValue<? extends Number> setting : SETTINGS) {
            text.append(' ').append(setting.getPath().getLast()).append('=').append(setting.get());
            if (!setting.get().equals(setting.getDefault())) {
                text.append(" (default ").append(setting.getDefault()).append(')');
            }
        }
        source.sendSuccess(() -> Component.literal(text.toString()), changed);
        return 1;
    }

    private AttackCommand() {
    }
}
