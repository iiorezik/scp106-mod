package ru.scp106;

import com.mojang.brigadier.Command;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.block.AbstractBlock;
import net.minecraft.block.Block;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.entity.damage.DamageType;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundEvent;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.world.World;

public class Scp106Mod implements ModInitializer {
    public static final String MOD_ID = "scp106";

    public static final RegistryKey<World> POCKET = RegistryKey.of(RegistryKeys.WORLD, id("pocket"));
    public static final RegistryKey<DamageType> DAMAGE = RegistryKey.of(RegistryKeys.DAMAGE_TYPE, id("pocket"));
    public static final SoundEvent LAUGH = SoundEvent.of(id("laugh"));

    public static Block POCKET_STONE;
    public static Block PORTAL;
    public static EntityType<Scp106Entity> SCP106;

    public static Identifier id(String path) {
        return Identifier.of(MOD_ID, path);
    }

    @Override
    public void onInitialize() {
        Config.load();
        Registry.register(Registries.SOUND_EVENT, id("laugh"), LAUGH);

        RegistryKey<Block> stoneKey = RegistryKey.of(RegistryKeys.BLOCK, id("pocket_stone"));
        POCKET_STONE = Registry.register(Registries.BLOCK, stoneKey,
                new Block(AbstractBlock.Settings.create().registryKey(stoneKey).strength(-1.0F, 3600000.0F)));
        RegistryKey<Block> portalKey = RegistryKey.of(RegistryKeys.BLOCK, id("portal"));
        PORTAL = Registry.register(Registries.BLOCK, portalKey,
                new PortalBlock(AbstractBlock.Settings.create().registryKey(portalKey)
                        .noCollision().nonOpaque().replaceable().strength(-1.0F, 3600000.0F)));

        RegistryKey<EntityType<?>> entityKey = RegistryKey.of(RegistryKeys.ENTITY_TYPE, id("scp106"));
        SCP106 = Registry.register(Registries.ENTITY_TYPE, entityKey,
                EntityType.Builder.<Scp106Entity>create(Scp106Entity::new, SpawnGroup.MONSTER)
                        .dimensions(0.6F, 2.3F)
                        .maxTrackingRange(8)
                        .disableSaving()
                        .build(entityKey));
        FabricDefaultAttributeRegistry.register(SCP106, Scp106Entity.createAttributes());

        PayloadTypeRegistry.playS2C().register(ScarePayload.ID, ScarePayload.CODEC);

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            PocketManager.tick(server);
            SpawnDirector.tick(server);
        });
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            SpawnDirector.onJoin(server, handler.player);
            PocketManager.onJoin(server, handler.player);
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> PocketManager.onLeave(handler.player));
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (entity instanceof ServerPlayerEntity player) {
                PocketManager.onDeath(player);
            }
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            PocketManager.reset();
            SpawnDirector.reset();
        });

        registerCommands();
    }

    private static void registerCommands() {
        CommandRegistrationCallback.EVENT.register((dispatcher, access, environment) ->
                dispatcher.register(CommandManager.literal("scp106")
                        .requires(source -> source.hasPermissionLevel(2))
                        .then(CommandManager.literal("summon").executes(ctx -> {
                            ServerPlayerEntity player = ctx.getSource().getPlayerOrThrow();
                            boolean ok = SpawnDirector.spawnNear(player, true);
                            return reply(ctx.getSource(), ok ? "SCP-106 выходит из портала" : "Нет места для портала");
                        }))
                        .then(CommandManager.literal("take").executes(ctx -> {
                            PocketManager.capture(ctx.getSource().getPlayerOrThrow(), true);
                            return reply(ctx.getSource(), "Тебя затягивает...");
                        }))
                        .then(CommandManager.literal("back").executes(ctx -> {
                            PocketManager.release(ctx.getSource().getPlayerOrThrow());
                            return reply(ctx.getSource(), "Возврат из измерения");
                        }))));
    }

    private static int reply(ServerCommandSource source, String text) {
        source.sendFeedback(() -> Text.literal(text), false);
        return Command.SINGLE_SUCCESS;
    }
}
