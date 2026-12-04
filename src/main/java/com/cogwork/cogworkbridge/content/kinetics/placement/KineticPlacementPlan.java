package com.cogwork.cogworkbridge.content.kinetics.placement;

import java.util.Objects;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.block.state.IBlockState;

public final class KineticPlacementPlan {
    private final BlockPos target;
    private final EnumFacing.Axis axis;
    private final boolean valid;
    private final boolean assisted;
    private final IBlockState previewState;

    public KineticPlacementPlan(BlockPos target, EnumFacing.Axis axis, boolean valid, boolean assisted, IBlockState previewState) {
        this.target = target;
        this.axis = axis;
        this.valid = valid;
        this.assisted = assisted;
        this.previewState = previewState;
    }

    public BlockPos target() { return target; }
    public EnumFacing.Axis axis() { return axis; }
    public boolean valid() { return valid; }
    public boolean assisted() { return assisted; }
    public IBlockState previewState() { return previewState; }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) return true;
        if (!(obj instanceof KineticPlacementPlan)) return false;
        KineticPlacementPlan other = (KineticPlacementPlan) obj;
        return Objects.equals(target, other.target)
                && Objects.equals(axis, other.axis)
                && valid == other.valid
                && assisted == other.assisted
                && Objects.equals(previewState, other.previewState);
    }

    @Override
    public int hashCode() {
        int result = Objects.hashCode(target);
        result = 31 * result + Objects.hashCode(axis);
        result = 31 * result + Boolean.hashCode(valid);
        result = 31 * result + Boolean.hashCode(assisted);
        return 31 * result + Objects.hashCode(previewState);
    }

    @Override
    public String toString() {
        return "KineticPlacementPlan[target=" + target + ", axis=" + axis + ", valid=" + valid + ", assisted=" + assisted
                + ", previewState=" + previewState + "]";
    }
}
