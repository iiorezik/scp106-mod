package ru.scp106;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.entity.Entity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.World;

/** Временная чёрная лужа на полу: кто наступил - того затягивает. */
public class PortalBlock extends Block {
    public PortalBlock(Settings settings) {
        super(settings);
    }

    @Override
    protected void onEntityCollision(BlockState state, World world, BlockPos pos, Entity entity) {
        if (!world.isClient && !(entity instanceof Scp106Entity)) {
            PocketManager.touchPortal(entity);
        }
    }

    @Override
    protected void scheduledTick(BlockState state, ServerWorld world, BlockPos pos, Random random) {
        world.removeBlock(pos, false);
    }

    /** Ставится только в воздух над твёрдым блоком, постройки не ломает. */
    public static void place(ServerWorld world, BlockPos pos, int lifetime) {
        BlockPos below = pos.down();
        if (world.getBlockState(pos).isAir()
                && world.getBlockState(below).isSideSolidFullSquare(world, below, Direction.UP)) {
            world.setBlockState(pos, Scp106Mod.PORTAL.getDefaultState());
            world.scheduleBlockTick(pos, Scp106Mod.PORTAL, lifetime);
        }
    }
}
