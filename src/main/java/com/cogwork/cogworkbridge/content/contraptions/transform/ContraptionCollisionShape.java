package com.cogwork.cogworkbridge.content.contraptions.transform;

import java.util.Objects;

/**
 * A block collision shape in both contraption-local and world coordinates.
 *
 * <p>The local box is used for swept entity movement; the world box is exposed
 * to the vanilla movement query. Both are produced from the same pivot and angle.</p>
 */
public final class ContraptionCollisionShape {
    private final ContraptionTransform.Box local;
    private final ContraptionTransform.Box world;

    public ContraptionCollisionShape(ContraptionTransform.Box local, ContraptionTransform.Box world) {
        this.local = local;
        this.world = world;
    }

    public ContraptionTransform.Box local() { return local; }
    public ContraptionTransform.Box world() { return world; }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) return true;
        if (!(obj instanceof ContraptionCollisionShape)) return false;
        ContraptionCollisionShape other = (ContraptionCollisionShape) obj;
        return Objects.equals(local, other.local)
                && Objects.equals(world, other.world);
    }

    @Override
    public int hashCode() {
        int result = Objects.hashCode(local);
        return 31 * result + Objects.hashCode(world);
    }

    @Override
    public String toString() {
        return "ContraptionCollisionShape[local=" + local + ", world=" + world + "]";
    }

    public static ContraptionCollisionShape of(
            ContraptionTransform.Box local, ContraptionTransform.Point pivot,
            ContraptionTransform.Axis axis, double angle) {
        ContraptionTransform.Box centered = new ContraptionTransform.Box(
                local.minX() - pivot.x(), local.minY() - pivot.y(),
                local.minZ() - pivot.z(), local.maxX() - pivot.x(),
                local.maxY() - pivot.y(), local.maxZ() - pivot.z());
        ContraptionTransform.Box rotated = centered.rotate(axis, angle);
        ContraptionTransform.Box world = new ContraptionTransform.Box(
                pivot.x() + rotated.minX(), pivot.y() + rotated.minY(),
                pivot.z() + rotated.minZ(), pivot.x() + rotated.maxX(),
                pivot.y() + rotated.maxY(), pivot.z() + rotated.maxZ());
        return new ContraptionCollisionShape(local, world);
    }
}
