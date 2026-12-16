package io.github.flexibleheight;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import java.io.IOException;
import java.nio.file.Path;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.DynamicCommandExceptionType;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.BuiltinDimensionTypes;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

public final class BuildHeight implements ModInitializer {
    public static final int OVERWORLD_MIN_Y = -2000;
    public static final int OVERWORLD_DEFAULT_MAX_Y = 1000;
    // Dimension height must end at a section boundary.
    public static final int OVERWORLD_HEIGHT = 3008;
    private static final DynamicCommandExceptionType INVALID = new DynamicCommandExceptionType(
            value -> Component.literal(value.toString()));

    @Override
    public void onInitialize() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registry, environment) ->
                dispatcher.register(literal("buildheight")
                        .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                        .executes(ctx -> show(ctx.getSource()))
                        .then(literal("set").then(argument("minY", IntegerArgumentType.integer())
                                .then(argument("maxY", IntegerArgumentType.integer())
                                        .executes(ctx -> set(ctx.getSource(),
                                                IntegerArgumentType.getInteger(ctx, "minY"),
                                                IntegerArgumentType.getInteger(ctx, "maxY"))))))
                        .then(literal("min").then(argument("y", IntegerArgumentType.integer())
                                .executes(ctx -> set(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "y"),
                                        requestedBounds(ctx.getSource().getLevel()).max()))))
                        .then(literal("max").then(argument("y", IntegerArgumentType.integer())
                                .executes(ctx -> set(ctx.getSource(), requestedBounds(ctx.getSource().getLevel()).min(),
                                        IntegerArgumentType.getInteger(ctx, "y")))))
                        .then(literal("reset").executes(ctx -> {
                            Range defaults = defaults(ctx.getSource().getLevel());
                            return set(ctx.getSource(), defaults.min(), defaults.max());
                        }))));
    }

    private static int show(CommandSourceStack source) throws CommandSyntaxException {
        ServerLevel level = source.getLevel();
        Range current = bounds(level);
        source.sendSuccess(() -> Component.literal("Building Y " + current + " (available "
                + level.getMinY() + " to " + level.getMaxY() + ")"), false);
        HeightSettings settings = settings(level);
        if (needsRestart(level, settings)) {
            source.sendSuccess(() -> Component.literal("Scheduled building Y " + settings.allowed()
                    + ". Save and reopen the world to apply the expanded height."), false);
        }
        return 1;
    }

    private static int set(CommandSourceStack source, int min, int max) throws CommandSyntaxException {
        ServerLevel level = source.getLevel();
        if (min > max || min < DimensionType.MIN_Y || max > DimensionType.MAX_Y) {
            throw INVALID.create("Choose minY <= maxY within Y " + DimensionType.MIN_Y
                    + " to " + DimensionType.MAX_Y);
        }
        Range replacement = new Range(min, max);
        boolean outside = min < level.getMinY() || max > level.getMaxY();
        HeightSettings saved = settings(level);
        if (outside && !canExpand(level)) {
            throw INVALID.create("Choose minY <= maxY within Y " + level.getMinY() + " to " + level.getMaxY());
        }
        if (outside || saved != null) {
            int physicalMin = Math.min(level.getMinY(), min & ~15);
            int physicalMax = Math.max(level.getMaxY(), max | 15);
            if (saved != null) {
                physicalMin = Math.min(physicalMin, saved.minY());
                physicalMax = Math.max(physicalMax, saved.maxY());
            }
            HeightSettings updated = new HeightSettings(physicalMin, physicalMax, replacement);
            try {
                if (!updated.equals(saved)) {
                    updated.write(worldRoot(level));
                }
            } catch (IOException ex) {
                throw INVALID.create("Could not save world height settings: " + ex.getMessage());
            }
            if (!outside) {
                ((WorldBounds) level).flexibleHeight$setBounds(replacement);
            }
            return show(source);
        }
        if (!replacement.equals(bounds(level))) {
            State state = level.getDataStorage().computeIfAbsent(State.TYPE);
            state.range = replacement;
            state.setDirty();
            ((WorldBounds) level).flexibleHeight$setBounds(replacement);
        }
        return show(source);
    }

    private static boolean canExpand(ServerLevel level) {
        return level.dimension().equals(Level.OVERWORLD)
                && (level.dimensionTypeRegistration().is(BuiltinDimensionTypes.OVERWORLD)
                || level.dimensionTypeRegistration().is(BuiltinDimensionTypes.OVERWORLD_CAVES));
    }

    private static Path worldRoot(ServerLevel level) {
        return level.getServer().getWorldPath(LevelResource.ROOT);
    }

    private static HeightSettings settings(ServerLevel level) throws CommandSyntaxException {
        if (!canExpand(level)) {
            return null;
        }
        try {
            return HeightSettings.read(worldRoot(level));
        } catch (IOException ex) {
            throw INVALID.create("Could not read world height settings: " + ex.getMessage());
        }
    }

    private static boolean needsRestart(ServerLevel level, HeightSettings settings) {
        return settings != null && (settings.minY() < level.getMinY() || settings.maxY() > level.getMaxY());
    }

    private static Range requestedBounds(ServerLevel level) throws CommandSyntaxException {
        HeightSettings settings = settings(level);
        return needsRestart(level, settings) ? settings.allowed() : bounds(level);
    }

    private static Range defaults(ServerLevel level) {
        if (level.dimension().equals(Level.OVERWORLD)
                && level.getMinY() == OVERWORLD_MIN_Y && level.getHeight() == OVERWORLD_HEIGHT
                && level.dimensionType().logicalHeight() == 3001) {
            return new Range(OVERWORLD_MIN_Y, OVERWORLD_DEFAULT_MAX_Y);
        }
        return new Range(level.getMinY(), level.getMaxY());
    }

    private static Range bounds(ServerLevel level) {
        WorldBounds world = (WorldBounds) level;
        Range cached = world.flexibleHeight$getBounds();
        if (cached == null) {
            cached = loadBounds(level);
            world.flexibleHeight$setBounds(cached);
        }
        return cached;
    }

    private static Range loadBounds(ServerLevel level) {
        try {
            HeightSettings settings = settings(level);
            if (settings != null && settings.allowed().min() >= level.getMinY()
                    && settings.allowed().max() <= level.getMaxY()) {
                return settings.allowed();
            }
        } catch (CommandSyntaxException ex) {
            throw new IllegalStateException(ex.getMessage(), ex);
        }
        State state = level.getDataStorage().get(State.TYPE);
        return state == null ? defaults(level) : state.range;
    }

    public static Component rejection(ServerLevel level, int min, int max) {
        Range allowed = bounds(level);
        return min < allowed.min() || max > allowed.max()
                ? Component.literal("You can build between Y " + allowed + ".")
                : null;
    }

    public static void check(CommandSourceStack source, int min, int max) throws CommandSyntaxException {
        Component message = rejection(source.getLevel(), min, max);
        if (message != null) {
            throw INVALID.create(message.getString());
        }
    }

    public interface WorldBounds {
        Range flexibleHeight$getBounds();

        void flexibleHeight$setBounds(Range range);
    }

    public record Range(int min, int max) {
        @Override
        public String toString() {
            return min + " to " + max;
        }
    }

    private static final class State extends SavedData {
        private static final Codec<State> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.INT.fieldOf("min_y").forGetter((State state) -> state.range.min()),
                Codec.INT.fieldOf("max_y").forGetter((State state) -> state.range.max())
        ).apply(instance, (min, max) -> {
            State state = new State();
            state.range = new Range(min, max);
            return state;
        }));
        private static final SavedDataType<State> TYPE = new SavedDataType<>(
                Identifier.fromNamespaceAndPath("flexible_build_height", "limits"), State::new, CODEC,
                DataFixTypes.SAVED_DATA_COMMAND_STORAGE);
        private Range range;
    }
}
