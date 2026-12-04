package com.cogwork.cogworkbridge.content.processing.crafter;

import net.minecraft.util.EnumFacing;
import net.minecraft.util.IStringSerializable;

public enum MechanicalCrafterDirection implements IStringSerializable {
    LEFT("left"), UP("up"), RIGHT("right"), DOWN("down");

    private final String name;

    MechanicalCrafterDirection(String name) {
        this.name = name;
    }

    @Override
    public String getName() {
        return name;
    }

    public EnumFacing relativeTo(EnumFacing facing) {
        if (facing == EnumFacing.UP) {
            switch (this) {
                case UP:
                    return EnumFacing.SOUTH;
                case DOWN:
                    return EnumFacing.NORTH;
                case LEFT:
                    return EnumFacing.WEST;
                case RIGHT:
                    return EnumFacing.EAST;
                default:
                    throw new AssertionError("Unexpected switch value");
            }
        }
        if (facing == EnumFacing.DOWN) {
            switch (this) {
                case UP:
                    return EnumFacing.NORTH;
                case DOWN:
                    return EnumFacing.SOUTH;
                case LEFT:
                    return EnumFacing.WEST;
                case RIGHT:
                    return EnumFacing.EAST;
                default:
                    throw new AssertionError("Unexpected switch value");
            }
        }
        switch (this) {
            case UP:
                return EnumFacing.UP;
            case DOWN:
                return EnumFacing.DOWN;
            case LEFT:
                return facing.rotateYCCW();
            case RIGHT:
                return facing.rotateY();
            default:
                throw new AssertionError("Unexpected switch value");
        }
    }

    public static MechanicalCrafterDirection relativeTo(EnumFacing facing, EnumFacing side) {
        for (MechanicalCrafterDirection direction : values()) {
            if (direction.relativeTo(facing) == side) return direction;
        }
        return DOWN;
    }
}
