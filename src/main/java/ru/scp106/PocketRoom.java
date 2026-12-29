package ru.scp106;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;

/**
 * Зал-восьмиугольник с тремя проёмами на каждой стороне. Коридоры зациклены:
 * уходя в один проём, выходишь с противоположной стороны.
 */
public final class PocketRoom {
    private static final int R = 11;
    private static final int END = 27;
    public static final int LOOP_AT = 22;

    public static BlockPos center(int slot) {
        return new BlockPos(slot * 512, 64, 0);
    }

    private static boolean open(int x, int y, int z) {
        int ax = Math.abs(x);
        int az = Math.abs(z);
        if (y >= 0 && y < 9 && ax <= R && az <= R && ax + az <= R + 7) {
            return true;
        }
        if (y < 0 || y >= 4) {
            return false;
        }
        return corridor(ax, az) || corridor(az, ax);
    }

    private static boolean corridor(int along, int side) {
        return along >= R && along <= END && (side <= 1 || (side >= 4 && side <= 6));
    }

    public static void build(ServerWorld world, int slot) {
        BlockPos c = center(slot);
        if (world.getBlockState(c.down()).isOf(Scp106Mod.POCKET_STONE)) {
            return;
        }
        BlockState wall = Scp106Mod.POCKET_STONE.getDefaultState();
        BlockPos.Mutable pos = new BlockPos.Mutable();
        for (int x = -END - 1; x <= END + 1; x++) {
            for (int z = -END - 1; z <= END + 1; z++) {
                for (int y = -1; y <= 9; y++) {
                    pos.set(c.getX() + x, c.getY() + y, c.getZ() + z);
                    if (open(x, y, z)) {
                        world.setBlockState(pos, Blocks.AIR.getDefaultState(), Block.NOTIFY_LISTENERS);
                    } else if (touchesOpen(x, y, z)) {
                        world.setBlockState(pos, wall, Block.NOTIFY_LISTENERS);
                    }
                }
            }
        }
    }

    private static boolean touchesOpen(int x, int y, int z) {
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (open(x + dx, y + dy, z + dz)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }
}
