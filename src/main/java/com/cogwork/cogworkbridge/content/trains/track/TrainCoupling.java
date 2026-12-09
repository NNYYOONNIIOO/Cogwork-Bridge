package com.cogwork.cogworkbridge.content.trains.track;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;

import javax.annotation.Nullable;
import java.util.UUID;

/** A visual link to the following carriage, in the original assembly's local block coordinates. */
public final class TrainCoupling {
    public static final double HEAD_MARGIN = 3D / 16D;
    public static final double ANCHOR_HEIGHT = 7D / 32D;
    private static final int MAX_SPACING = 127; // Maximum length of a station assembly track.

    public final UUID nextCarriage;
    private final EnumFacing direction;
    private final int bogeySpacing;
    private final int spacing;

    private TrainCoupling(UUID nextCarriage, EnumFacing direction, int bogeySpacing, int spacing) {
        this.nextCarriage = nextCarriage;
        this.direction = direction;
        this.bogeySpacing = bogeySpacing;
        this.spacing = spacing;
    }

    @Nullable static TrainCoupling between(UUID next, BlockPos leading, int bogeySpacing, BlockPos nextLeading) {
        BlockPos delta = nextLeading.subtract(leading);
        int x = delta.getX(), z = delta.getZ();
        if (delta.getY() != 0 || (x == 0) == (z == 0)) return null;
        int spacing = Math.abs(x) + Math.abs(z) - bogeySpacing;
        if (!validSpacing(bogeySpacing, spacing)) return null;
        EnumFacing direction = x == 0 ? (z > 0 ? EnumFacing.SOUTH : EnumFacing.NORTH)
                : (x > 0 ? EnumFacing.EAST : EnumFacing.WEST);
        return new TrainCoupling(next, direction, bogeySpacing, spacing);
    }

    public BlockPos trailingBogey() {
        return BlockPos.ORIGIN.offset(direction, bogeySpacing);
    }

    public BlockPos startAnchor() {
        return BlockPos.ORIGIN.offset(direction, bogeySpacing + 1);
    }

    public BlockPos endAnchor() {
        return BlockPos.ORIGIN.offset(direction.getOpposite());
    }

    public int cableSegments() {
        // Keep the number of links constant on bends; the renderer stretches them to the actual gap.
        return (int) Math.round((spacing - 2D - 2D * HEAD_MARGIN) * 4D);
    }

    private static boolean validSpacing(int bogeySpacing, int spacing) {
        return bogeySpacing >= 0 && bogeySpacing <= MAX_SPACING && spacing >= 3 && spacing <= MAX_SPACING;
    }

    NBTTagCompound write() {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setUniqueId("Next", nextCarriage);
        tag.setByte("Direction", (byte) direction.getHorizontalIndex());
        tag.setInteger("BogeySpacing", bogeySpacing);
        tag.setInteger("Spacing", spacing);
        return tag;
    }

    @Nullable static TrainCoupling read(NBTTagCompound tag) {
        int direction = tag.getByte("Direction"), bogeySpacing = tag.getInteger("BogeySpacing");
        int spacing = tag.getInteger("Spacing");
        if (!tag.hasUniqueId("Next") || direction < 0 || direction > 3 || !validSpacing(bogeySpacing, spacing)) return null;
        return new TrainCoupling(tag.getUniqueId("Next"), EnumFacing.byHorizontalIndex(direction), bogeySpacing, spacing);
    }
}
