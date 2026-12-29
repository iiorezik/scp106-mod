package ru.scp106;

import net.minecraft.entity.SpawnReason;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Difficulty;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Таймеры: когда и к кому приходит SCP-106. */
public final class SpawnDirector {
    private static final Map<UUID, Integer> SAFE_UNTIL = new HashMap<>();
    private static Scp106Entity hunter;
    private static int nextSpawn;

    public static void reset() {
        SAFE_UNTIL.clear();
        hunter = null;
        nextSpawn = 0;
    }

    public static void onJoin(MinecraftServer server, ServerPlayerEntity player) {
        SAFE_UNTIL.put(player.getUuid(), server.getTicks() + Config.grace * 20);
    }

    public static boolean canHunt(ServerPlayerEntity player) {
        MinecraftServer server = player.getServer();
        return server != null && player.isAlive() && !player.isCreative() && !player.isSpectator()
                && !PocketManager.isTaken(player)
                && server.getTicks() >= SAFE_UNTIL.getOrDefault(player.getUuid(), 0);
    }

    /** Следующее появление - не раньше чем через cooldown. */
    public static void startCooldown(MinecraftServer server) {
        nextSpawn = server.getTicks() + Config.cooldown * 20;
    }

    public static void tick(MinecraftServer server) {
        if (server.getTicks() % 20 != 0) {
            return;
        }
        if (hunter != null) {
            if (!hunter.isRemoved()) {
                return;
            }
            hunter = null;
            startCooldown(server);
        }
        if (server.getTicks() < nextSpawn || PocketManager.busy()) {
            return;
        }
        List<ServerPlayerEntity> candidates = new ArrayList<>();
        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            ServerWorld world = player.getServerWorld();
            if (canHunt(player) && world.getRegistryKey() != Scp106Mod.POCKET
                    && world.getDifficulty() != Difficulty.PEACEFUL) {
                candidates.add(player);
            }
        }
        if (!candidates.isEmpty()) {
            spawnNear(candidates.get(server.getOverworld().random.nextInt(candidates.size())), false);
        }
    }

    public static boolean spawnNear(ServerPlayerEntity player, boolean forced) {
        ServerWorld world = player.getServerWorld();
        Vec3d spot = findSpot(world, player, forced ? 6 : 12, forced ? 9 : 20);
        if (spot == null) {
            return false;
        }
        Scp106Entity entity = spawn(world, spot, player, Scp106Entity.Mode.HUNTER, forced);
        if (entity == null) {
            return false;
        }
        if (hunter != null) {
            hunter.discard();
        }
        hunter = entity;
        return true;
    }

    public static Scp106Entity spawn(ServerWorld world, Vec3d pos, ServerPlayerEntity target,
                                     Scp106Entity.Mode mode, boolean forced) {
        Scp106Entity entity = Scp106Mod.SCP106.create(world, SpawnReason.EVENT);
        if (entity == null) {
            return null;
        }
        float yaw = (float) Math.toDegrees(Math.atan2(target.getZ() - pos.z, target.getX() - pos.x)) - 90.0F;
        entity.refreshPositionAndAngles(pos.x, pos.y, pos.z, yaw, 0.0F);
        entity.setBodyYaw(yaw);
        entity.setHeadYaw(yaw);
        entity.setup(mode, target, forced);
        world.spawnEntity(entity);
        return entity;
    }

    /** Ищет свободное место на полу в кольце вокруг игрока. */
    public static Vec3d findSpot(ServerWorld world, ServerPlayerEntity player, int min, int max) {
        for (int attempt = 0; attempt < 80; attempt++) {
            double angle = world.random.nextDouble() * Math.PI * 2;
            double radius = min + world.random.nextDouble() * (max - min);
            BlockPos base = BlockPos.ofFloored(player.getX() + Math.cos(angle) * radius, player.getY(),
                    player.getZ() + Math.sin(angle) * radius);
            for (int dy = 3; dy >= -5; dy--) {
                BlockPos pos = base.up(dy);
                BlockPos below = pos.down();
                Box box = new Box(pos.getX() + 0.2, pos.getY(), pos.getZ() + 0.2,
                        pos.getX() + 0.8, pos.getY() + 2.3, pos.getZ() + 0.8);
                if (world.getBlockState(below).isSideSolidFullSquare(world, below, Direction.UP)
                        && world.isSpaceEmpty(box)) {
                    return new Vec3d(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
                }
            }
        }
        return null;
    }
}
