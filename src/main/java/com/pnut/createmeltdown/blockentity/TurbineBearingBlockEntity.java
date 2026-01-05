package com.pnut.createmeltdown.blockentity;

import com.simibubi.create.content.contraptions.bearing.MechanicalBearingBlockEntity;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import com.simibubi.create.foundation.advancement.AllAdvancements;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import com.simibubi.create.foundation.blockEntity.behaviour.scrollValue.INamedIconOptions;
import com.simibubi.create.foundation.blockEntity.behaviour.scrollValue.ScrollOptionBehaviour;
import com.simibubi.create.foundation.gui.AllIcons;
import com.simibubi.create.foundation.utility.CreateLang;
import com.simibubi.create.foundation.utility.ServerSpeedProvider;

import net.createmod.catnip.lang.Lang;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

import com.pnut.createmeltdown.contraption.TurbineBearingContraption;
import com.pnut.createmeltdown.CreateMeltdown;

import java.util.List;

public class TurbineBearingBlockEntity extends MechanicalBearingBlockEntity {

    protected ScrollOptionBehaviour<RotationDirection> movementDirection;
    protected float lastGeneratedSpeed;
    protected boolean queuedReassembly;
    
    // Helper methods to access protected fields
    public boolean isRunning() {
        return running;
    }
    
    public void setAssembleNextTick(boolean value) {
        assembleNextTick = value;
    }

    private static final int MAX_BLADES = 128;
    private static final int MAX_RPM = 256;
    private static final int BLADES_PER_RPM = 1; // 1 blade = 2 RPM (we'll multiply by 2 in getGeneratedSpeed)

    public TurbineBearingBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    @Override
    public void updateGeneratedRotation() {
        super.updateGeneratedRotation();
        lastGeneratedSpeed = getGeneratedSpeed();
        queuedReassembly = false;
    }

    @Override
    public void onSpeedChanged(float prevSpeed) {
        boolean cancelAssembly = assembleNextTick;
        super.onSpeedChanged(prevSpeed);
        assembleNextTick = cancelAssembly;
    }

    @Override
    public void tick() {
        super.tick();
        if (level.isClientSide())
            return;
        if (!queuedReassembly)
            return;
        queuedReassembly = false;
        if (!running)
            assembleNextTick = true;
    }

    public void disassembleForMovement() {
        if (!running)
            return;
        disassemble();
        queuedReassembly = true;
    }

    @Override
    public float getGeneratedSpeed() {
        if (!running)
            return 0;
        if (movedContraption == null)
            return lastGeneratedSpeed;
        
        // Get blade count directly from contraption (like windmill does with sails)
        int blades = 0;
        if (movedContraption.getContraption() instanceof TurbineBearingContraption turbineContraption) {
            blades = turbineContraption.getBladeBlocks();
        }
        
        // Calculate RPM: 2 RPM per blade, max 256 RPM with 128 blades
        // Match windmill pattern exactly: integer division-like calculation, then clamp, then multiply by direction
        if (blades < 8)
            return 0;
        
        // Use integer calculation like windmill (sails / sailsPerRPM gives int, then clamp)
        // For us: blades * 2 gives RPM directly, but we need to ensure it's an integer result
        int rpm = Math.min(blades * 2, MAX_RPM);
        // Clamp to ensure minimum (windmill clamps to 1-16, we don't need minimum since we check blades >= 8)
        // But we should ensure the result is stable
        float direction = getAngleSpeedDirection();
        // Return as float to match windmill pattern (Mth.clamp returns int, then * direction gives float)
        return (float)rpm * direction;
    }
    
    @Override
    public float calculateAddedStressCapacity() {
        if (!running || movedContraption == null)
            return 0;
        
        // Get blade count directly from contraption (no caching)
        int blades = 0;
        if (movedContraption.getContraption() instanceof TurbineBearingContraption turbineContraption) {
            blades = turbineContraption.getBladeBlocks();
        }
        
        // Calculate stress capacity per RPM
        // Create multiplies this by speed, so we need to return capacity per RPM
        // Target: 524288 SU at 256 RPM with 128 blades = 2048 SU per RPM
        // Scaling: 16 SU per blade per RPM
        if (blades < 8)
            return 0;
        
        // Scale linearly: 16 SU per blade per RPM
        // At 128 blades: 16 * 128 = 2048 SU per RPM
        // At 256 RPM: 2048 * 256 = 524288 SU total (correct!)
        float stressPerRPM = blades * 16.0f;
        // Cap at 2048 SU per RPM (128 blades)
        return Math.min(stressPerRPM, 2048.0f);
    }

    @Override
    protected boolean isWindmill() {
        return true;
    }

    @Override
    public float getAngularSpeed() {
        // Use the network speed (getSpeed()) instead of recalculating getGeneratedSpeed()
        // This ensures we use the stable value set by updateGeneratedRotation(), preventing jitter at high speeds
        float speed = convertToAngular(getSpeed());
        if (getSpeed() == 0)
            speed = 0;
        if (level.isClientSide) {
            speed *= ServerSpeedProvider.get();
            speed += clientAngleDiff / 3f;
        }
        return speed;
    }

    protected float getAngleSpeedDirection() {
        // movementDirection should always be initialized by the time this is called
        // (it's set up in addBehaviours which is called before the block entity is used)
        RotationDirection rotationDirection = RotationDirection.values()[movementDirection.getValue()];
        return (rotationDirection == RotationDirection.CLOCKWISE ? 1 : -1);
    }

    @Override
    public void assemble() {
        if (!(level.getBlockState(worldPosition).getBlock() instanceof com.simibubi.create.content.contraptions.bearing.BearingBlock))
            return;

        Direction direction = getBlockState().getValue(com.simibubi.create.content.contraptions.bearing.BearingBlock.FACING);
        TurbineBearingContraption contraption = new TurbineBearingContraption(direction);
        try {
            if (!contraption.assemble(level, worldPosition))
                return;

            lastException = null;
        } catch (com.simibubi.create.content.contraptions.AssemblyException e) {
            lastException = e;
            sendData();
            return;
        }

        award(AllAdvancements.WINDMILL);
        if (contraption.getBladeBlocks() >= 128)
            award(AllAdvancements.WINDMILL_MAXED);

        contraption.removeBlocksFromWorld(level, BlockPos.ZERO);
        movedContraption = com.simibubi.create.content.contraptions.ControlledContraptionEntity.create(level, this, contraption);
        BlockPos anchor = worldPosition.relative(direction);
        movedContraption.setPos(anchor.getX(), anchor.getY(), anchor.getZ());
        movedContraption.setRotationAxis(direction.getAxis());
        level.addFreshEntity(movedContraption);

        com.simibubi.create.AllSoundEvents.CONTRAPTION_ASSEMBLE.playOnServer(level, worldPosition);

        if (contraption.containsBlockBreakers())
            award(AllAdvancements.CONTRAPTION_ACTORS);

        running = true;
        angle = 0;
        sendData();
        updateGeneratedRotation();
    }

    @Override
    public void write(CompoundTag compound, HolderLookup.Provider registries, boolean clientPacket) {
        compound.putFloat("LastGenerated", lastGeneratedSpeed);
        compound.putBoolean("QueueAssembly", queuedReassembly);
        super.write(compound, registries, clientPacket);
    }

    @Override
    protected void read(CompoundTag compound, HolderLookup.Provider registries, boolean clientPacket) {
        if (!wasMoved)
            lastGeneratedSpeed = compound.getFloat("LastGenerated");
        queuedReassembly = compound.getBoolean("QueueAssembly");
        super.read(compound, registries, clientPacket);
    }

    @Override
    public void addBehaviours(List<BlockEntityBehaviour> behaviours) {
        super.addBehaviours(behaviours);
        behaviours.remove(movementMode);
        movementDirection = new ScrollOptionBehaviour<>(RotationDirection.class,
            CreateLang.translateDirect("contraptions.windmill.rotation_direction"), this, getMovementModeSlot());
        movementDirection.withCallback($ -> onDirectionChanged());
        behaviours.add(movementDirection);
        registerAwardables(behaviours, AllAdvancements.WINDMILL, AllAdvancements.WINDMILL_MAXED);
    }

    private void onDirectionChanged() {
        if (!running)
            return;
        if (!level.isClientSide)
            updateGeneratedRotation();
    }

    @Override
    public boolean isWoodenTop() {
        return true;
    }
    
    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        // Show blade count in kinetic_stats section first
        if (running && movedContraption != null) {
            int blades = 0;
            if (movedContraption.getContraption() instanceof TurbineBearingContraption turbineContraption) {
                blades = turbineContraption.getBladeBlocks();
            }
            
            if (blades > 0) {
                CreateLang.translate("gui.goggles.kinetic_stats")
                    .forGoggles(tooltip);
                CreateLang.number(blades)
                    .translate("createmeltdown.turbine.blades_attached")
                    .style(ChatFormatting.WHITE)
                    .forGoggles(tooltip, 1);
            }
        }
        
        // Show generator stats (stress) from parent class - this must be called to show stress
        return super.addToGoggleTooltip(tooltip, isPlayerSneaking);
    }

    public static enum RotationDirection implements INamedIconOptions {

        CLOCKWISE(AllIcons.I_REFRESH), COUNTER_CLOCKWISE(AllIcons.I_ROTATE_CCW),

        ;

        private String translationKey;
        private AllIcons icon;

        private RotationDirection(AllIcons icon) {
            this.icon = icon;
            translationKey = "create.generic." + Lang.asId(name());
        }

        @Override
        public AllIcons getIcon() {
            return icon;
        }

        @Override
        public String getTranslationKey() {
            return translationKey;
        }

    }
}
