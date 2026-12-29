package ru.scp106;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.PathAwareEntity;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.tag.DamageTypeTags;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.UUID;

public class Scp106Entity extends PathAwareEntity {
    public static final int EMERGING = 0;
    public static final int HUNTING = 1;
    public static final int SINKING = 2;
    public static final int EMERGE_TICKS = 80;
    public static final int SINK_TICKS = 28;

    public enum Mode { HUNTER, FINALE, ILLUSION }

    private static final TrackedData<Integer> STATE =
            DataTracker.registerData(Scp106Entity.class, TrackedDataHandlerRegistry.INTEGER);

    /** Возраст сущности в момент смены состояния (нужен клиенту для анимации). */
    public int stateStart;
    private int stateTicks;
    private int life;
    private int hidden;
    private boolean relocate;
    private Vec3d lastCheck = Vec3d.ZERO;
    private Mode mode = Mode.HUNTER;
    private UUID victim;
    private boolean forced;

    public Scp106Entity(EntityType<? extends Scp106Entity> type, World world) {
        super(type, world);
    }

    public static DefaultAttributeContainer.Builder createAttributes() {
        return MobEntity.createMobAttributes()
                .add(EntityAttributes.MAX_HEALTH, 100.0)
                .add(EntityAttributes.MOVEMENT_SPEED, 0.17)
                .add(EntityAttributes.FOLLOW_RANGE, 64.0)
                .add(EntityAttributes.STEP_HEIGHT, 1.0);
    }

    public void setup(Mode mode, ServerPlayerEntity target, boolean forced) {
        this.mode = mode;
        this.victim = target.getUuid();
        this.forced = forced;
        if (mode == Mode.ILLUSION) {
            setState(HUNTING);
        }
    }

    public Mode mode() {
        return mode;
    }

    public int getState() {
        return dataTracker.get(STATE);
    }

    private void setState(int state) {
        dataTracker.set(STATE, state);
        stateTicks = 0;
    }

    @Override
    protected void initDataTracker(DataTracker.Builder builder) {
        super.initDataTracker(builder);
        builder.add(STATE, EMERGING);
    }

    @Override
    public void onTrackedDataSet(TrackedData<?> data) {
        super.onTrackedDataSet(data);
        if (STATE.equals(data)) {
            stateStart = age;
        }
    }

    @Override
    protected void mobTick(ServerWorld world) {
        super.mobTick(world);
        stateTicks++;
        life++;

        ServerPlayerEntity target = victim == null ? null : world.getServer().getPlayerManager().getPlayer(victim);
        boolean valid = target != null && target.isAlive() && target.getWorld() == world
                && (forced || mode != Mode.HUNTER || SpawnDirector.canHunt(target));

        if (valid) {
            getLookControl().lookAt(target, 30.0F, 30.0F);
        }

        int state = getState();
        if (state != HUNTING) {
            getNavigation().stop();
            setVelocity(0, getVelocity().y, 0);
            if (valid) {
                face(target);
            }
            if (age % 3 == 0) {
                world.spawnParticles(ParticleTypes.SQUID_INK, getX(), getY() + 0.1, getZ(), 4, 0.5, 0.05, 0.5, 0.01);
            }
            if (state == EMERGING) {
                if (stateTicks == 5) {
                    laugh();
                }
                if (stateTicks >= EMERGE_TICKS) {
                    setState(HUNTING);
                    lastCheck = getPos();
                }
            } else if (stateTicks >= SINK_TICKS) {
                finishSinking(world, valid ? target : null);
            }
            return;
        }

        if (!valid) {
            sink(false);
            return;
        }

        if (mode == Mode.ILLUSION) {
            face(target);
            if (stateTicks > 50 || squaredDistanceTo(target) < 9) {
                world.spawnParticles(ParticleTypes.LARGE_SMOKE, getX(), getY() + 1, getZ(), 30, 0.3, 0.8, 0.3, 0.01);
                discard();
            }
            return;
        }

        double distance = squaredDistanceTo(target);
        if (distance < 2.6) {
            if (mode == Mode.FINALE) {
                PocketManager.jumpscare(target);
                discard();
            } else {
                PocketManager.capture(target, forced);
                sink(false);
            }
            return;
        }

        if (age % 10 == 0) {
            getNavigation().startMovingTo(target, mode == Mode.FINALE ? 1.25 : 1.0);
        }
        if (age % 140 == 0) {
            laugh();
        }
        if (age % 8 == 0) {
            world.spawnParticles(ParticleTypes.SQUID_INK, getX(), getY() + 0.05, getZ(), 2, 0.2, 0.0, 0.2, 0.0);
        }
        if (mode != Mode.HUNTER) {
            return;
        }

        // ловушка: лужа-портал недалеко от жертвы
        if (life % 500 == 0) {
            BlockPos trap = target.getBlockPos().add(random.nextInt(9) - 4, 0, random.nextInt(9) - 4);
            PortalBlock.place(world, trap, 300);
        }

        hidden = canSee(target) ? 0 : hidden + 1;
        boolean stuck = false;
        if (stateTicks % 50 == 0) {
            stuck = getPos().squaredDistanceTo(lastCheck) < 0.7;
            lastCheck = getPos();
        }
        if (life > 20 * 240) {
            sink(false);
        } else if (stuck || hidden > 70 || distance > 28 * 28) {
            // сквозь стены: уходит в своё измерение и выходит рядом с жертвой
            sink(true);
        }
    }

    private void face(Entity target) {
        float yaw = (float) Math.toDegrees(Math.atan2(target.getZ() - getZ(), target.getX() - getX())) - 90.0F;
        setYaw(yaw);
        setBodyYaw(yaw);
        setHeadYaw(yaw);
    }

    private void sink(boolean relocateAfter) {
        relocate = relocateAfter;
        hidden = 0;
        setState(SINKING);
    }

    private void finishSinking(ServerWorld world, ServerPlayerEntity target) {
        Vec3d spot = relocate && target != null ? SpawnDirector.findSpot(world, target, 4, 9) : null;
        if (spot == null) {
            discard();
            return;
        }
        refreshPositionAndAngles(spot.x, spot.y, spot.z, getYaw(), 0.0F);
        face(target);
        setState(EMERGING);
    }

    private void laugh() {
        getWorld().playSound(null, getX(), getY() + 1.5, getZ(), Scp106Mod.LAUGH, SoundCategory.HOSTILE, 1.4F, 1.0F);
    }

    @Override
    public boolean damage(ServerWorld world, DamageSource source, float amount) {
        if (source.isIn(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return super.damage(world, source, amount);
        }
        if (source.getAttacker() != null && getState() == HUNTING) {
            laugh();
        }
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }
}
