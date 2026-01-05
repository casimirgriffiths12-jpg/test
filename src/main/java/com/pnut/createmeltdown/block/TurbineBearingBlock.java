package com.pnut.createmeltdown.block;

import com.simibubi.create.content.contraptions.bearing.BearingBlock;
import com.simibubi.create.foundation.block.IBE;

import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

import com.pnut.createmeltdown.blockentity.TurbineBearingBlockEntity;

public class TurbineBearingBlock extends BearingBlock implements IBE<TurbineBearingBlockEntity> {

    public TurbineBearingBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hitResult) {
        if (!player.mayBuild())
            return ItemInteractionResult.FAIL;
        if (player.isShiftKeyDown())
            return ItemInteractionResult.FAIL;
        if (stack.isEmpty()) {
            if (level.isClientSide)
                return ItemInteractionResult.SUCCESS;
            withBlockEntityDo(level, pos, be -> {
                if (be instanceof TurbineBearingBlockEntity turbineBE) {
                    if (turbineBE.isRunning()) {
                        turbineBE.disassemble();
                        return;
                    }
                    turbineBE.setAssembleNextTick(true);
                }
            });
            return ItemInteractionResult.SUCCESS;
        }
        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    @Override
    public Class<TurbineBearingBlockEntity> getBlockEntityClass() {
        return TurbineBearingBlockEntity.class;
    }

    @Override
    public BlockEntityType<? extends TurbineBearingBlockEntity> getBlockEntityType() {
        return (BlockEntityType<? extends TurbineBearingBlockEntity>) com.pnut.createmeltdown.CreateMeltdown.TURBINE_BEARING_ENTITY.get();
    }
}
