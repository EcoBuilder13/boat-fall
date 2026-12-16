package net.mchorizons.boatfall.test;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

public class BoatServerTest {
    @GameTest(maxTicks = 100)
    public void stoneLanding(GameTestHelper helper) {
        landing(helper, Blocks.STONE);
    }

    @GameTest(maxTicks = 100)
    public void hayLanding(GameTestHelper helper) {
        landing(helper, Blocks.HAY_BLOCK);
    }

    @GameTest(maxTicks = 100)
    public void slimeLanding(GameTestHelper helper) {
        landing(helper, Blocks.SLIME_BLOCK);
    }

    private void landing(GameTestHelper helper, Block floor) {
        var level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(1, 2, 1));
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                level.setBlockAndUpdate(pos.offset(x, 0, z), floor.defaultBlockState());
                for (int y = 1; y <= 9; y++) {
                    level.setBlockAndUpdate(pos.offset(x, y, z), Blocks.AIR.defaultBlockState());
                }
            }
        }
        AbstractBoat boat = EntityTypes.OAK_BOAT.create(level, EntitySpawnReason.COMMAND);
        boat.setPos(pos.getX() + 0.5, pos.getY() + 7, pos.getZ() + 0.5);
        level.addFreshEntity(boat);
        helper.runAfterDelay(60, () -> {
            if (!boat.isRemoved()) throw new AssertionError("Six-block fall must destroy boat on " + floor);
            helper.succeed();
        });
    }
}
