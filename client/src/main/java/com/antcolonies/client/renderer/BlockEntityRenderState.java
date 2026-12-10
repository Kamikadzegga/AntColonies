package com.antcolonies.client.renderer;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;

/** What every block entity drawing reads, filled right before it is drawn (1.20.1 draws at once: one state per renderer). */
public class BlockEntityRenderState {
    public BlockPos blockPos = BlockPos.ZERO;
    public int lightCoords;

    public static void extractBase(BlockEntity blockEntity, BlockEntityRenderState state, int light) {
        state.blockPos = blockEntity.getBlockPos();
        state.lightCoords = light;
    }

    /** Where the camera is, as the newer game hands it to each block entity's state. */
    public static Vec3 camera() {
        return Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
    }
}
