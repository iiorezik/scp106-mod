package ru.scp106;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.network.packet.s2c.play.SubtitleS2CPacket;
import net.minecraft.network.packet.s2c.play.TitleS2CPacket;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.RegistryKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Затягивание, издевательства и смерть в карманном измерении. */
public final class PocketManager {
    private static final int DRAG_TICKS = 40;
    private static final String[] WHISPERS = {
            "Обернись.", "Выхода нет.", "Ты здесь уже был.", "Он за спиной.",
            "Беги. Мне так интереснее.", "Эта дверь ведёт назад.", "Никто не придёт.", "Ты гниёшь."
    };

    private static final class Session {
        RegistryKey<World> from;
        Vec3d fromPos;
        int slot;
        int ticks;
        int duration;
        int nextEvent = 60;
        int finaleAt = -1;
        int scareAt = -1;
    }

    private static final class Drag {
        Entity entity;
        Vec3d start;
        int ticks;
        int slot;
    }

    private static final class Loot {
        RegistryKey<World> from;
        Vec3d fromPos;
        Vec3d deathPos;
        int delay = 5;
    }

    private static final Map<UUID, Session> SESSIONS = new HashMap<>();
    private static final Map<UUID, Drag> DRAGS = new HashMap<>();
    private static final List<Loot> LOOT = new ArrayList<>();
    private static final Set<Entity> TOUCHED = new HashSet<>();

    public static void reset() {
        SESSIONS.clear();
        DRAGS.clear();
        LOOT.clear();
        TOUCHED.clear();
    }

    public static boolean busy() {
        return !SESSIONS.isEmpty() || !DRAGS.isEmpty();
    }

    public static boolean isTaken(Entity entity) {
        return SESSIONS.containsKey(entity.getUuid()) || DRAGS.containsKey(entity.getUuid());
    }

    public static void touchPortal(Entity entity) {
        TOUCHED.add(entity);
    }

    private static int freeSlot() {
        for (int slot = 0; ; slot++) {
            boolean used = false;
            for (Session s : SESSIONS.values()) {
                used |= s.slot == slot;
            }
            for (Drag d : DRAGS.values()) {
                used |= d.slot == slot;
            }
            if (!used) {
                return slot;
            }
        }
    }

    /** Забирает игрока и всё вокруг него в радиусе 4 блоков. */
    public static void capture(ServerPlayerEntity victim, boolean forced) {
        ServerWorld world = victim.getServerWorld();
        if (isTaken(victim) || victim.isSpectator() || world.getRegistryKey() == Scp106Mod.POCKET) {
            return;
        }
        int slot = freeSlot();
        List<Entity> around = new ArrayList<>(world.getOtherEntities(victim, victim.getBoundingBox().expand(4.0),
                e -> (e instanceof LivingEntity || e instanceof ItemEntity) && !(e instanceof Scp106Entity)));
        around.add(victim);
        for (Entity entity : around) {
            if (isTaken(entity)) {
                continue;
            }
            // игроков, у которых ещё идёт защита, заодно не утаскиваем
            if (entity instanceof ServerPlayerEntity other && other != victim && !SpawnDirector.canHunt(other)) {
                continue;
            }
            startDrag(world, entity, slot);
        }
        SpawnDirector.startCooldown(victim.getServer());
    }

    private static void startDrag(ServerWorld world, Entity entity, int slot) {
        Drag drag = new Drag();
        drag.entity = entity;
        drag.start = entity.getPos();
        drag.slot = slot;
        DRAGS.put(entity.getUuid(), drag);
        PortalBlock.place(world, entity.getBlockPos(), 200);
        if (entity instanceof ServerPlayerEntity player) {
            player.stopRiding();
            player.addStatusEffect(new StatusEffectInstance(StatusEffects.DARKNESS, 100, 0, false, false));
            player.playSoundToPlayer(Scp106Mod.LAUGH, SoundCategory.HOSTILE, 1.0F, 0.8F);
        }
    }

    public static void onJoin(MinecraftServer server, ServerPlayerEntity player) {
        // вышел из игры внутри измерения - мучения начинаются заново
        if (player.getServerWorld().getRegistryKey() == Scp106Mod.POCKET) {
            ServerWorld overworld = server.getOverworld();
            startSession(player, overworld.getRegistryKey(),
                    Vec3d.ofBottomCenter(overworld.getSpawnPos()), freeSlot());
            enterRoom(player, SESSIONS.get(player.getUuid()).slot);
        }
    }

    public static void onLeave(ServerPlayerEntity player) {
        SESSIONS.remove(player.getUuid());
        DRAGS.remove(player.getUuid());
    }

    public static void onDeath(ServerPlayerEntity player) {
        DRAGS.remove(player.getUuid());
        Session s = SESSIONS.remove(player.getUuid());
        if (s != null && player.getServerWorld().getRegistryKey() == Scp106Mod.POCKET) {
            Loot loot = new Loot();
            loot.from = s.from;
            loot.fromPos = s.fromPos;
            loot.deathPos = player.getPos();
            LOOT.add(loot);
        }
    }

    public static void release(ServerPlayerEntity player) {
        DRAGS.remove(player.getUuid());
        Session s = SESSIONS.remove(player.getUuid());
        ServerWorld target = s == null ? null : player.getServer().getWorld(s.from);
        Vec3d pos = s == null ? null : s.fromPos;
        if (target == null) {
            target = player.getServer().getOverworld();
            pos = Vec3d.ofBottomCenter(target.getSpawnPos());
        }
        player.teleport(target, pos.x, pos.y, pos.z, Set.of(), player.getYaw(), 0.0F, true);
    }

    private static void startSession(ServerPlayerEntity player, RegistryKey<World> from, Vec3d fromPos, int slot) {
        Session s = new Session();
        s.from = from;
        s.fromPos = fromPos;
        s.slot = slot;
        s.duration = 20 * (Config.tormentMin
                + player.getRandom().nextInt(Config.tormentMax - Config.tormentMin + 1));
        SESSIONS.put(player.getUuid(), s);
    }

    private static void enterRoom(Entity entity, int slot) {
        MinecraftServer server = entity.getServer();
        ServerWorld pocket = server == null ? null : server.getWorld(Scp106Mod.POCKET);
        if (pocket == null) {
            System.err.println("[scp106] pocket dimension is missing");
            return;
        }
        PocketRoom.build(pocket, slot);
        BlockPos c = PocketRoom.center(slot);
        double x = c.getX() + 0.5 + pocket.random.nextInt(7) - 3;
        double z = c.getZ() + 0.5 + pocket.random.nextInt(7) - 3;
        entity.teleport(pocket, x, c.getY(), z, Set.of(), pocket.random.nextFloat() * 360.0F, 0.0F, true);
    }

    public static void tick(MinecraftServer server) {
        tickPortals();
        tickDrags(server);
        tickSessions(server);
        tickLoot(server);
    }

    private static void tickPortals() {
        for (Entity entity : TOUCHED) {
            if (entity.isRemoved() || isTaken(entity) || !(entity.getWorld() instanceof ServerWorld world)
                    || world.getRegistryKey() == Scp106Mod.POCKET) {
                continue;
            }
            if (entity instanceof ServerPlayerEntity player) {
                if (SpawnDirector.canHunt(player)) {
                    capture(player, false);
                }
            } else if (entity instanceof LivingEntity || entity instanceof ItemEntity) {
                startDrag(world, entity, freeSlot());
            }
        }
        TOUCHED.clear();
    }

    private static void tickDrags(MinecraftServer server) {
        List<Drag> done = new ArrayList<>();
        for (Iterator<Drag> it = DRAGS.values().iterator(); it.hasNext(); ) {
            Drag d = it.next();
            Entity e = d.entity;
            if (e.isRemoved() || !(e.getWorld() instanceof ServerWorld world)) {
                it.remove();
                continue;
            }
            d.ticks++;
            double y = d.start.y - 1.5 * d.ticks / DRAG_TICKS;
            if (e instanceof ServerPlayerEntity player) {
                player.networkHandler.requestTeleport(d.start.x, y, d.start.z, player.getYaw(), player.getPitch());
            } else {
                e.setVelocity(Vec3d.ZERO);
                e.refreshPositionAndAngles(d.start.x, y, d.start.z, e.getYaw(), e.getPitch());
            }
            world.spawnParticles(ParticleTypes.SQUID_INK, d.start.x, d.start.y + 0.1, d.start.z,
                    3, 0.3, 0.05, 0.3, 0.01);
            if (d.ticks >= DRAG_TICKS) {
                done.add(d);
            }
        }
        for (Drag d : done) {
            DRAGS.remove(d.entity.getUuid());
            if (d.entity instanceof ServerPlayerEntity player) {
                startSession(player, player.getServerWorld().getRegistryKey(), d.start, d.slot);
            }
            enterRoom(d.entity, d.slot);
        }
    }

    private static void tickSessions(MinecraftServer server) {
        for (UUID uuid : new ArrayList<>(SESSIONS.keySet())) {
            Session s = SESSIONS.get(uuid);
            ServerPlayerEntity player = server.getPlayerManager().getPlayer(uuid);
            if (s == null || player == null || !player.isAlive()) {
                continue;
            }
            ServerWorld world = player.getServerWorld();
            if (world.getRegistryKey() != Scp106Mod.POCKET) {
                SESSIONS.remove(uuid);
                continue;
            }
            s.ticks++;
            loopCorridors(player, s);

            if (s.scareAt >= 0) {
                if (s.ticks >= s.scareAt + 55) {
                    player.damage(world, world.getDamageSources().create(Scp106Mod.DAMAGE), Float.MAX_VALUE);
                    if (player.isAlive()) {
                        release(player);
                    }
                }
                continue;
            }
            if (s.finaleAt >= 0) {
                // не дошёл за 15 секунд - хватает сразу
                if (s.ticks > s.finaleAt + 300) {
                    jumpscare(player);
                }
                continue;
            }
            if (s.ticks >= s.duration) {
                startFinale(world, player, s);
            } else if (s.ticks >= s.nextEvent) {
                s.nextEvent = s.ticks + 50 + world.random.nextInt(60);
                torment(world, player, s);
            }
        }
    }

    private static void loopCorridors(ServerPlayerEntity player, Session s) {
        BlockPos c = PocketRoom.center(s.slot);
        double cx = c.getX() + 0.5;
        double cz = c.getZ() + 0.5;
        double dx = player.getX() - cx;
        double dz = player.getZ() - cz;
        if (Math.abs(dx) > PocketRoom.LOOP_AT || Math.abs(dz) > PocketRoom.LOOP_AT) {
            player.networkHandler.requestTeleport(cx - dx, player.getY(), cz - dz,
                    player.getYaw(), player.getPitch());
        }
    }

    private static void torment(ServerWorld world, ServerPlayerEntity player, Session s) {
        Vec3d look = player.getRotationVector();
        Vec3d flat = new Vec3d(look.x, 0, look.z).normalize();
        Vec3d behind = player.getPos().subtract(flat.multiply(5));
        BlockPos c = PocketRoom.center(s.slot);

        switch (world.random.nextInt(8)) {
            case 0 -> world.playSound(null, behind.x, behind.y + 1.5, behind.z, Scp106Mod.LAUGH,
                    SoundCategory.HOSTILE, 1.5F, 0.6F + world.random.nextFloat() * 0.5F);
            case 1 -> {
                // мираж: стоит, смотрит и растворяется
                Vec3d spot = SpawnDirector.findSpot(world, player, 6, 12);
                if (spot != null) {
                    SpawnDirector.spawn(world, spot, player, Scp106Entity.Mode.ILLUSION, true);
                }
            }
            case 2 -> {
                // перепутать: другое место и другое направление
                player.addStatusEffect(new StatusEffectInstance(StatusEffects.BLINDNESS, 30, 0, false, false));
                player.networkHandler.requestTeleport(
                        c.getX() + 0.5 + world.random.nextInt(15) - 7, c.getY(),
                        c.getZ() + 0.5 + world.random.nextInt(15) - 7,
                        world.random.nextFloat() * 360.0F, 0.0F);
                player.playSoundToPlayer(SoundEvents.ENTITY_ENDERMAN_TELEPORT, SoundCategory.HOSTILE, 1.0F, 0.5F);
            }
            case 3 -> {
                String text = WHISPERS[world.random.nextInt(WHISPERS.length)];
                player.networkHandler.sendPacket(new SubtitleS2CPacket(Text.literal(text).formatted(Formatting.DARK_RED)));
                player.networkHandler.sendPacket(new TitleS2CPacket(Text.literal(" ")));
            }
            case 4 -> {
                ServerPlayNetworking.send(player, new ScarePayload(0, 6));
                player.playSoundToPlayer(SoundEvents.ENTITY_ENDERMAN_STARE, SoundCategory.HOSTILE, 0.8F, 0.5F);
            }
            case 5 -> {
                player.addStatusEffect(new StatusEffectInstance(StatusEffects.NAUSEA, 140, 0, false, false));
                player.playSoundToPlayer(SoundEvents.ENTITY_WARDEN_HEARTBEAT, SoundCategory.HOSTILE, 2.0F, 1.0F);
            }
            case 6 -> {
                player.addStatusEffect(new StatusEffectInstance(StatusEffects.DARKNESS, 100, 0, false, false));
                player.playSoundToPlayer(SoundEvents.ENTITY_WARDEN_NEARBY_CLOSE, SoundCategory.HOSTILE, 1.0F, 0.7F);
            }
            default -> {
                // удар из темноты, но не смертельный
                world.playSound(null, behind.x, behind.y, behind.z, SoundEvents.BLOCK_SCULK_STEP,
                        SoundCategory.HOSTILE, 2.0F, 0.5F);
                if (player.getHealth() > 6.0F) {
                    player.damage(world, world.getDamageSources().create(Scp106Mod.DAMAGE), 2.0F);
                }
                player.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 60, 1, false, false));
            }
        }
    }

    private static void startFinale(ServerWorld world, ServerPlayerEntity player, Session s) {
        s.finaleAt = s.ticks;
        for (Scp106Entity old : world.getEntitiesByClass(Scp106Entity.class,
                Box.of(player.getPos(), 80, 80, 80), e -> e.mode() == Scp106Entity.Mode.ILLUSION)) {
            old.discard();
        }
        Vec3d spot = SpawnDirector.findSpot(world, player, 5, 8);
        if (spot == null || SpawnDirector.spawn(world, spot, player, Scp106Entity.Mode.FINALE, true) == null) {
            jumpscare(player);
        }
    }

    public static void jumpscare(ServerPlayerEntity player) {
        Session s = SESSIONS.get(player.getUuid());
        if (s == null || s.scareAt >= 0) {
            return;
        }
        s.scareAt = s.ticks;
        player.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 80, 10, false, false));
        ServerPlayNetworking.send(player, new ScarePayload(1, 50));
        player.playSoundToPlayer(Scp106Mod.LAUGH, SoundCategory.HOSTILE, 2.0F, 1.0F);
    }

    /** Вещи погибшего возвращаются туда, откуда его утащили. */
    private static void tickLoot(MinecraftServer server) {
        for (Iterator<Loot> it = LOOT.iterator(); it.hasNext(); ) {
            Loot loot = it.next();
            if (--loot.delay > 0) {
                continue;
            }
            it.remove();
            ServerWorld pocket = server.getWorld(Scp106Mod.POCKET);
            ServerWorld from = server.getWorld(loot.from);
            if (pocket == null || from == null) {
                continue;
            }
            Box box = Box.of(loot.deathPos, 16, 16, 16);
            for (ItemEntity item : pocket.getEntitiesByClass(ItemEntity.class, box, e -> true)) {
                item.teleport(from, loot.fromPos.x, loot.fromPos.y + 0.5, loot.fromPos.z,
                        Set.of(), 0.0F, 0.0F, true);
            }
        }
    }
}
