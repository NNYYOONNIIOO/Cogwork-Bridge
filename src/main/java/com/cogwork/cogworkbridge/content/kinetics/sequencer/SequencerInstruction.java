package com.cogwork.cogworkbridge.content.kinetics.sequencer;

import java.util.Objects;
import net.minecraft.nbt.NBTTagCompound;

/** A single, bounded instruction in a gearshift program. */
public final class SequencerInstruction {
    private final Type type;
    private final int value;
    private final int speed;

    public Type type() { return type; }
    public int value() { return value; }
    public int speed() { return speed; }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) return true;
        if (!(obj instanceof SequencerInstruction)) return false;
        SequencerInstruction other = (SequencerInstruction) obj;
        return Objects.equals(type, other.type)
                && value == other.value
                && speed == other.speed;
    }

    @Override
    public int hashCode() {
        int result = Objects.hashCode(type);
        result = 31 * result + value;
        return 31 * result + speed;
    }

    @Override
    public String toString() {
        return "SequencerInstruction[type=" + type + ", value=" + value + ", speed=" + speed + "]";
    }

    public static final int MAX_STEPS = 5;

    public enum Type {
        TURN_ANGLE(360, 90), TURN_DISTANCE(128, 5), DELAY(600, 10), AWAIT(0, 0), END(0, 0);

        public final int maxValue;
        public final int defaultValue;

        Type(int maxValue, int defaultValue) {
            this.maxValue = maxValue;
            this.defaultValue = defaultValue;
        }

        public boolean moves() {
            return this == TURN_ANGLE || this == TURN_DISTANCE;
        }
    }

    public SequencerInstruction(Type type, int value, int speed) {
        type = type == null ? Type.END : type;
        value = type.maxValue == 0 ? 0 : Math.max(1, Math.min(type.maxValue, value));
        if (speed != -2 && speed != -1 && speed != 1 && speed != 2) {
            speed = 1;
        }
        this.type = type;
        this.value = value;
        this.speed = speed;
    }

    public static SequencerInstruction of(Type type) {
        return new SequencerInstruction(type, type.defaultValue, 1);
    }

    public NBTTagCompound write() {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString("Type", type.name());
        tag.setInteger("Value", value);
        tag.setInteger("Speed", speed);
        return tag;
    }

    public static SequencerInstruction read(NBTTagCompound tag) {
        Type type;
        try {
            type = Type.valueOf(tag.getString("Type"));
        } catch (IllegalArgumentException ignored) {
            type = Type.END;
        }
        return new SequencerInstruction(type, tag.getInteger("Value"), tag.getInteger("Speed"));
    }
}
