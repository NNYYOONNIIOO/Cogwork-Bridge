package com.cogwork.cogworkbridge.content.contraptions.bearing;

import java.util.ArrayDeque;
import java.util.Deque;
import net.minecraft.nbt.NBTTagCompound;

/** Plays ordered carriage poses at tick cadence, independent of packet arrival cadence. */
final class RailwayPoseBuffer {
    private static final int MAX_PENDING = 5;
    private final Deque<Pose> pending = new ArrayDeque<>();
    private Pose newest;
    private Pose resetTo;
    private Pose previous;
    private Pose current;
    private boolean primed;

    void receive(Pose pose) {
        if (pose.samePose(newest)) return;
        if (newest == null || pose.generation != newest.generation || pending.size() >= MAX_PENDING) {
            // Never sweep through a portal, a recovery reposition or an expired backlog.
            resetTo = pose;
            pending.clear();
            primed = false;
        } else {
            pending.addLast(pose);
        }
        newest = pose;
    }

    /** Advances at most one movement sample; true means both endpoints were reset. */
    boolean tick() {
        if (resetTo != null) {
            previous = current = resetTo;
            resetTo = null;
            return true;
        }
        previous = current;
        if (pending.isEmpty()) {
            primed = false;
        } else if (primed || pending.size() > 1) {
            current = pending.removeFirst();
            primed = true;
        } else {
            // Keep a one-tick lead under normal delivery. The last sample still plays
            // on the next tick even if the train has stopped sending updates.
            primed = true;
        }
        return false;
    }

    Pose previous() { return previous; }
    Pose current() { return current; }

    static final class Pose {
        final int generation;
        final float x, y, z, angle;

        Pose(int generation, float x, float y, float z, float angle) {
            this.generation = generation;
            this.x = x;
            this.y = y;
            this.z = z;
            this.angle = angle;
        }

        boolean samePose(Pose other) {
            return other != null && generation == other.generation && x == other.x && y == other.y
                    && z == other.z && angle == other.angle;
        }

        static Pose read(NBTTagCompound tag) {
            return new Pose(tag.getInteger("G"), tag.getFloat("X"), tag.getFloat("Y"),
                    tag.getFloat("Z"), tag.getFloat("A"));
        }

        NBTTagCompound write() {
            NBTTagCompound tag = new NBTTagCompound();
            tag.setInteger("G", generation);
            tag.setFloat("X", x);
            tag.setFloat("Y", y);
            tag.setFloat("Z", z);
            tag.setFloat("A", angle);
            return tag;
        }
    }
}
