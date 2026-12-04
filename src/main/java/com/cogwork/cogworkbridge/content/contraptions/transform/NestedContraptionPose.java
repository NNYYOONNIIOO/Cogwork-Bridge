package com.cogwork.cogworkbridge.content.contraptions.transform;

import java.util.Objects;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;

/**
 * A serializable local pose for a stabilized child contraption. The local
 * bearing position is expressed in the parent's unrotated structure grid.
 */
public final class NestedContraptionPose {
    private final BlockPos bearingLocal;
    private final EnumFacing facing;
    private final float angle;
    private final float speed;
    private final boolean stalled;

    public BlockPos bearingLocal() { return bearingLocal; }
    public EnumFacing facing() { return facing; }
    public float angle() { return angle; }
    public float speed() { return speed; }
    public boolean stalled() { return stalled; }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) return true;
        if (!(obj instanceof NestedContraptionPose)) return false;
        NestedContraptionPose other = (NestedContraptionPose) obj;
        return Objects.equals(bearingLocal, other.bearingLocal)
                && Objects.equals(facing, other.facing)
                && Float.compare(angle, other.angle) == 0
                && Float.compare(speed, other.speed) == 0
                && stalled == other.stalled;
    }

    @Override
    public int hashCode() {
        int result = Objects.hashCode(bearingLocal);
        result = 31 * result + Objects.hashCode(facing);
        result = 31 * result + Float.hashCode(angle);
        result = 31 * result + Float.hashCode(speed);
        return 31 * result + Boolean.hashCode(stalled);
    }

    @Override
    public String toString() {
        return "NestedContraptionPose[bearingLocal=" + bearingLocal + ", facing=" + facing + ", angle=" + angle
                + ", speed=" + speed + ", stalled=" + stalled + "]";
    }

    public NestedContraptionPose(BlockPos bearingLocal, EnumFacing facing, float angle, float speed, boolean stalled) {
        bearingLocal = bearingLocal.toImmutable();
        this.bearingLocal = bearingLocal;
        this.facing = facing;
        this.angle = angle;
        this.speed = speed;
        this.stalled = stalled;
    }

    public BlockPos anchorLocal() {
        return bearingLocal.offset(facing);
    }

    public ContraptionTransform.Axis axis() {
        return ContraptionTransform.from(facing.getAxis());
    }

    public ContraptionTransform.Point localPivot() {
        BlockPos anchor = anchorLocal();
        return new ContraptionTransform.Point(
                anchor.getX() + 0.5D,
                anchor.getY() + 0.5D,
                anchor.getZ() + 0.5D);
    }

    public ContraptionTransform.Point localToParent(ContraptionTransform.Point point) {
        return point.subtract(localPivot())
                .rotate(axis(), angle)
                .add(localPivot().x(), localPivot().y(), localPivot().z());
    }

    public ContraptionTransform.Point parentToLocal(ContraptionTransform.Point point) {
        return point.subtract(localPivot())
                .rotate(axis(), -angle)
                .add(localPivot().x(), localPivot().y(), localPivot().z());
    }

    public AxisAlignedBB transformBox(AxisAlignedBB box) {
        ContraptionTransform.Box source = new ContraptionTransform.Box(
                box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ);
        ContraptionTransform.Box result =
                ContraptionTransform.rotateAroundBlockCenter(
                        source, localPivot(), axis(), angle);
        return new AxisAlignedBB(
                result.minX(), result.minY(), result.minZ(),
                result.maxX(), result.maxY(), result.maxZ());
    }
}
