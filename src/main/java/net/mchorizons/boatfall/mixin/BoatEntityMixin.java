package net.mchorizons.boatfall.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.vehicle.VehicleEntity;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gamerules.GameRules;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractBoat.class)
public abstract class BoatEntityMixin extends VehicleEntity {
    protected BoatEntityMixin(EntityType<?> type, Level level) {
        super(type, level);
    }

    @Shadow
    protected abstract Item getDropItem();

    // Vanilla resets the distance here without damaging the boat or its passengers.
    @Inject(method = "checkFallDamage", at = @At("HEAD"))
    private void applyFallDamage(boolean onGround, BlockState state, BlockPos pos, CallbackInfo ci) {
        if (onGround && !isPassenger() && fallDistance > 3.0 && !isRemoved()
                && level() instanceof ServerLevel serverLevel) {
            causeFallDamage(fallDistance, 1.0F, damageSources().fall());
            kill(serverLevel);
            if (serverLevel.getGameRules().get(GameRules.ENTITY_DROPS)) {
                // Boat variants became separate entity types. Keep the original crash drops.
                Identifier boatId = BuiltInRegistries.ITEM.getKey(getDropItem());
                String wood = boatId.getPath().replaceFirst("_(chest_)?(boat|raft)$", "");
                Item planks = BuiltInRegistries.ITEM.getValue(Identifier.fromNamespaceAndPath(boatId.getNamespace(), wood + "_planks"));
                if (planks != null && planks != Items.AIR) {
                    for (int i = 0; i < 3; i++) spawnAtLocation(serverLevel, planks);
                }
                for (int i = 0; i < 2; i++) spawnAtLocation(serverLevel, Items.STICK);
            }
        }
    }
}
