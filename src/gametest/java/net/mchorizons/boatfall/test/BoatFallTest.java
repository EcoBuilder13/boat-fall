package net.mchorizons.boatfall.test;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.entity.vehicle.boat.AbstractChestBoat;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.AABB;

public class BoatFallTest implements FabricClientGameTest {
    private AbstractBoat boat;
    private LivingEntity rider;
    private double peakFallDistance;

    @Override
    public void runTest(ClientGameTestContext context) {
        try (TestSingleplayerContext sp = context.worldBuilder().create()) {
            context.waitTicks(100);
            drop(context, sp, "land", 6, true, false, false, true);
            drop(context, sp, "water", 13, true, false, false, true);
            drop(context, sp, "edge", 6, true, false, false, true);
            drop(context, sp, "land", 3, false, false, false, true);
            drop(context, sp, "land", 13, false, false, false, true);
            drop(context, sp, "land", 6, false, true, false, true);
            drop(context, sp, "land", 6, false, true, false, false);
            drop(context, sp, "land", 6, false, false, true, true);
        }
    }

    private void drop(ClientGameTestContext context, TestSingleplayerContext sp, String surface,
            int height, boolean player, boolean chest, boolean raft, boolean drops) {
        String name = surface + " height=" + height + " player=" + player + " chest=" + chest + " raft=" + raft + " drops=" + drops;
        sp.getServer().runOnServer(server -> {
            var level = server.overworld();
            level.getGameRules().set(GameRules.ENTITY_DROPS, drops, server);
            for (var item : level.getEntitiesOfClass(ItemEntity.class, new AABB(-10, 90, -10, 20, 140, 20))) item.discard();
            for (int x = 0; x < 9; x++) for (int z = 0; z < 9; z++) {
                level.setBlockAndUpdate(new BlockPos(x, 100, z), surface.equals("edge") && x >= 5 ? Blocks.AIR.defaultBlockState() : Blocks.STONE.defaultBlockState());
                level.setBlockAndUpdate(new BlockPos(x, 101, z), surface.equals("water") ? Blocks.WATER.defaultBlockState() : Blocks.AIR.defaultBlockState());
            }
            boat = (chest ? EntityTypes.OAK_CHEST_BOAT : raft ? EntityTypes.BAMBOO_RAFT : EntityTypes.OAK_BOAT).create(level, EntitySpawnReason.COMMAND);
            boat.setPos(surface.equals("edge") ? 5.1 : 4.5, 101 + height, 4.5);
            if (chest) ((AbstractChestBoat) boat).setItem(0, new ItemStack(Items.DIAMOND, 7));
            level.addFreshEntity(boat);
            if (player) {
                var p = server.getPlayerList().getPlayers().getFirst();
                p.setGameMode(GameType.SURVIVAL);
                p.setHealth(20);
                p.teleportTo(boat.getX(), boat.getY(), boat.getZ());
                rider = p;
            } else {
                var pig = EntityTypes.PIG.create(level, EntitySpawnReason.COMMAND);
                pig.setNoAi(true);
                pig.setPos(boat.position());
                level.addFreshEntity(pig);
                rider = pig;
            }
            if (!rider.startRiding(boat)) throw new AssertionError("Mount failed");
            peakFallDistance = 0;
        });
        for (int tick = 0; tick < 100; tick++) {
            context.waitTick();
            boolean settled = sp.getServer().computeOnServer(server -> {
                peakFallDistance = Math.max(peakFallDistance, boat.fallDistance);
                return boat.isRemoved() || boat.onGround() || (surface.equals("water") && boat.isInWater());
            });
            if (settled) break;
        }
        if (surface.equals("water")) context.waitTicks(20);
        sp.getServer().runOnServer(server -> {
            boolean impact = !surface.equals("water") && height > 3;
            float maxHealth = player ? 20 : 10;
            float expectedHealth = impact ? Math.max(0, maxHealth - (height - 3)) : maxHealth;
            int planks = 0, sticks = 0, diamonds = 0;
            for (var item : server.overworld().getEntitiesOfClass(ItemEntity.class, new AABB(-10, 90, -10, 20, 140, 20))) {
                if (item.getItem().is(raft ? Items.BAMBOO_PLANKS : Items.OAK_PLANKS)) planks += item.getItem().getCount();
                if (item.getItem().is(Items.STICK)) sticks += item.getItem().getCount();
                if (item.getItem().is(Items.DIAMOND)) diamonds += item.getItem().getCount();
            }
            System.out.println("BOAT_FALL " + name + " removed=" + boat.isRemoved() + " health=" + rider.getHealth() + " expectedHealth=" + expectedHealth + " peakFall=" + peakFallDistance + " finalFall=" + boat.fallDistance + " planks=" + planks + " sticks=" + sticks + " diamonds=" + diamonds);
            if (boat.isRemoved() != impact) throw new AssertionError(name + " boat destruction mismatch");
            if (rider.getHealth() != expectedHealth) throw new AssertionError(name + " passenger damage mismatch");
            if (boat.fallDistance != 0) throw new AssertionError(name + " fall distance did not reset");
            if (peakFallDistance < height - 2) throw new AssertionError(name + " did not actually fall");
            if (planks != (impact && drops ? 3 : 0) || sticks != (impact && drops ? 2 : 0)) throw new AssertionError(name + " crash drops mismatch");
            if (diamonds != (chest && impact && drops ? 7 : 0)) throw new AssertionError(name + " chest inventory drops mismatch");
        });
        if (player) {
            float expectedClientHealth = surface.equals("water") ? 20 : 17;
            context.waitFor(client -> client.player.getHealth() == expectedClientHealth
                    && (surface.equals("water") || !client.player.isPassenger()));
            context.runOnClient(client -> client.player.setXRot(60));
            sp.getConnection().waitForChunksRender();
            context.takeScreenshot("boat-fall-" + surface);
        }
        sp.getServer().runOnServer(server -> {
            rider.stopRiding();
            if (rider instanceof Pig) rider.discard();
            else {
                var p = server.getPlayerList().getPlayers().getFirst();
                p.setGameMode(GameType.CREATIVE);
                p.teleportTo(4.5, 105, 12);
            }
            boat.discard();
            server.overworld().getGameRules().set(GameRules.ENTITY_DROPS, true, server);
        });

    }
}
