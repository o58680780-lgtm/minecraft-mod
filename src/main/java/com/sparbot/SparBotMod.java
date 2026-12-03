package com.sparbot;

import static net.minecraft.server.command.CommandManager.argument;
import static net.minecraft.server.command.CommandManager.literal;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import java.util.List;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.command.CommandSource;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.mob.ZombieEntity;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class SparBotMod implements ModInitializer {
    public static final String MOD_ID = "sparbot";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    public static final RegistryKey<EntityType<?>> BOT_KEY =
            RegistryKey.of(RegistryKeys.ENTITY_TYPE, Identifier.of(MOD_ID, "bot"));

    public static final EntityType<BotEntity> BOT_TYPE = Registry.register(
            Registries.ENTITY_TYPE,
            BOT_KEY,
            EntityType.Builder.create(BotEntity::new, SpawnGroup.MONSTER)
                    .dimensions(0.6f, 1.95f)
                    .makeFireImmune()
                    .maxTrackingRange(10)
                    .build(BOT_KEY));

    private static final SuggestionProvider<ServerCommandSource> LEVELS =
            (ctx, builder) -> CommandSource.suggestMatching(ConfigManager.names(), builder);
    private static final SuggestionProvider<ServerCommandSource> FIELDS =
            (ctx, builder) -> CommandSource.suggestMatching(ConfigManager.fieldNames(), builder);

    @Override
    public void onInitialize() {
        ConfigManager.load();

        FabricDefaultAttributeRegistry.register(
                BOT_TYPE,
                ZombieEntity.createZombieAttributes().add(EntityAttributes.MAX_HEALTH, 20.0));

        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
                dispatcher.register(literal("sparbot")
                        .then(literal("spawn")
                                .executes(ctx -> spawn(ctx.getSource(), "pro"))
                                .then(argument("level", StringArgumentType.word())
                                        .suggests(LEVELS)
                                        .executes(ctx -> spawn(ctx.getSource(),
                                                StringArgumentType.getString(ctx, "level")))))
                        .then(literal("level")
                                .then(argument("level", StringArgumentType.word())
                                        .suggests(LEVELS)
                                        .executes(ctx -> setNearby(ctx.getSource(),
                                                StringArgumentType.getString(ctx, "level")))))
                        .then(literal("remove")
                                .executes(ctx -> removeNearby(ctx.getSource())))
                        .then(literal("reload")
                                .executes(ctx -> {
                                    ConfigManager.load();
                                    ctx.getSource().sendFeedback(
                                            () -> Text.literal("SparBot config reloaded: "
                                                    + String.join(", ", ConfigManager.names())),
                                            false);
                                    return 1;
                                }))
                        .then(literal("list")
                                .executes(ctx -> {
                                    ctx.getSource().sendFeedback(
                                            () -> Text.literal("Levels: " + String.join(", ", ConfigManager.names())
                                                    + " | Fields: " + String.join(", ", ConfigManager.fieldNames())),
                                            false);
                                    return 1;
                                }))
                        .then(literal("set")
                                .then(argument("level", StringArgumentType.word())
                                        .suggests(LEVELS)
                                        .then(argument("field", StringArgumentType.word())
                                                .suggests(FIELDS)
                                                .then(argument("value", StringArgumentType.word())
                                                        .executes(ctx -> setField(ctx.getSource(),
                                                                StringArgumentType.getString(ctx, "level"),
                                                                StringArgumentType.getString(ctx, "field"),
                                                                StringArgumentType.getString(ctx, "value")))))))));
    }

    private static int spawn(ServerCommandSource src, String level) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        level = level.toLowerCase();
        if (!ConfigManager.has(level)) {
            src.sendError(Text.literal("Unknown level '" + level + "'. Try /sparbot list"));
            return 0;
        }
        ServerPlayerEntity player = src.getPlayerOrThrow();
        ServerWorld world = src.getWorld();
        Vec3d look = player.getRotationVec(1.0f);
        double x = player.getX() + look.x * 4.0;
        double z = player.getZ() + look.z * 4.0;

        BotEntity bot = new BotEntity(BOT_TYPE, world);
        bot.refreshPositionAndAngles(x, player.getY(), z, player.getYaw() + 180.0f, 0.0f);
        bot.setOwner(player.getUuid());
        bot.setLevel(level);
        world.spawnEntity(bot);

        final String shown = level;
        src.sendFeedback(() -> Text.literal("Spawned bot: " + shown), false);
        return 1;
    }

    private static List<BotEntity> nearbyBots(ServerCommandSource src) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayerEntity player = src.getPlayerOrThrow();
        return src.getWorld().getEntitiesByClass(
                BotEntity.class, player.getBoundingBox().expand(64.0), e -> true);
    }

    private static int setNearby(ServerCommandSource src, String level) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        level = level.toLowerCase();
        if (!ConfigManager.has(level)) {
            src.sendError(Text.literal("Unknown level '" + level + "'. Try /sparbot list"));
            return 0;
        }
        List<BotEntity> bots = nearbyBots(src);
        for (BotEntity b : bots) b.setLevel(level);
        final int n = bots.size();
        final String shown = level;
        src.sendFeedback(() -> Text.literal("Switched " + n + " bot(s) to " + shown), false);
        return n;
    }

    private static int removeNearby(ServerCommandSource src) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        List<BotEntity> bots = nearbyBots(src);
        for (BotEntity b : bots) b.discard();
        final int n = bots.size();
        src.sendFeedback(() -> Text.literal("Removed " + n + " bot(s)"), false);
        return n;
    }

    private static int setField(ServerCommandSource src, String level, String field, String value) {
        String err = ConfigManager.setField(level, field, value);
        if (err != null) {
            src.sendError(Text.literal(err));
            return 0;
        }
        src.sendFeedback(() -> Text.literal("Set " + level + "." + field + " = " + value), false);
        return 1;
    }
}
