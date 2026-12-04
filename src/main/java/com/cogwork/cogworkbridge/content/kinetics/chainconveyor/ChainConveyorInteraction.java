package com.cogwork.cogworkbridge.content.kinetics.chainconveyor;

import net.minecraft.item.Item;
import java.util.Objects;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import java.util.ArrayList;

/** Ray intersection with the suspended chains, including the two separate strands. */
public final class ChainConveyorInteraction {
    private ChainConveyorInteraction() { }
    public static final class Hit {
        private final ChainConveyorTileEntity wheel;
        private final net.minecraft.util.math.BlockPos end;
        private final float progress;
        private final Vec3d point;

        public Hit(ChainConveyorTileEntity wheel, net.minecraft.util.math.BlockPos end, float progress, Vec3d point) {
            this.wheel = wheel;
            this.end = end;
            this.progress = progress;
            this.point = point;
        }

        public ChainConveyorTileEntity wheel() { return wheel; }
        public net.minecraft.util.math.BlockPos end() { return end; }
        public float progress() { return progress; }
        public Vec3d point() { return point; }

        @Override
        public boolean equals(Object obj) {
            if (this == obj) return true;
            if (!(obj instanceof Hit)) return false;
            Hit other = (Hit) obj;
            return Objects.equals(wheel, other.wheel)
                    && Objects.equals(end, other.end)
                    && Float.compare(progress, other.progress) == 0
                    && Objects.equals(point, other.point);
        }

        @Override
        public int hashCode() {
            int result = Objects.hashCode(wheel);
            result = 31 * result + Objects.hashCode(end);
            result = 31 * result + Float.hashCode(progress);
            return 31 * result + Objects.hashCode(point);
        }

        @Override
        public String toString() {
            return "Hit[wheel=" + wheel + ", end=" + end + ", progress=" + progress + ", point=" + point + "]";
        }
    }
    public static final class ParcelHit {
        private final ChainConveyorTileEntity wheel;
        private final ChainConveyorTileEntity.Parcel parcel;

        public ParcelHit(ChainConveyorTileEntity wheel, ChainConveyorTileEntity.Parcel parcel) {
            this.wheel = wheel;
            this.parcel = parcel;
        }

        public ChainConveyorTileEntity wheel() { return wheel; }
        public ChainConveyorTileEntity.Parcel parcel() { return parcel; }

        @Override
        public boolean equals(Object obj) {
            if (this == obj) return true;
            if (!(obj instanceof ParcelHit)) return false;
            ParcelHit other = (ParcelHit) obj;
            return Objects.equals(wheel, other.wheel)
                    && Objects.equals(parcel, other.parcel);
        }

        @Override
        public int hashCode() {
            int result = Objects.hashCode(wheel);
            return 31 * result + Objects.hashCode(parcel);
        }

        @Override
        public String toString() {
            return "ParcelHit[wheel=" + wheel + ", parcel=" + parcel + "]";
        }
    }
    /** A wheel extends outside its hosting block; vanilla block ray tracing misses the rim. */
    public static ChainConveyorTileEntity traceWheel(EntityPlayer player, double reach) {
        Vec3d eye = player.getPositionEyes(1F), end = eye.add(player.getLook(1F).normalize().scale(reach));
        RayTraceResult obstruction = player.world.rayTraceBlocks(eye, end, false, true, false);
        double best = obstruction != null && obstruction.hitVec != null ? eye.squareDistanceTo(obstruction.hitVec) + 0.01D : reach * reach;
        ChainConveyorTileEntity nearest = null;
        for (TileEntity tile : new ArrayList<>(player.world.loadedTileEntityList)) {
            if (!(tile instanceof ChainConveyorTileEntity) || tile.isInvalid()) continue;
            ChainConveyorTileEntity wheel = (ChainConveyorTileEntity) tile;
            if (player.getDistanceSq(wheel.getPos()) > (reach + 3D) * (reach + 3D)) continue;
            RayTraceResult hit = ChainConveyorBlock.OUTLINE.offset(wheel.getPos()).calculateIntercept(eye, end);
            if (hit == null || eye.squareDistanceTo(hit.hitVec) > best) continue;
            best = eye.squareDistanceTo(hit.hitVec);
            nearest = wheel;
        }
        return nearest;
    }
    public static ParcelHit traceParcel(EntityPlayer player, double reach) {
        Vec3d eye = player.getPositionEyes(1F), end = eye.add(player.getLook(1F).normalize().scale(reach));
        RayTraceResult obstruction = player.world.rayTraceBlocks(eye, end, false, true, false);
        double best = obstruction != null && obstruction.hitVec != null ? eye.squareDistanceTo(obstruction.hitVec) : reach * reach;
        ParcelHit nearest = null;
        for (TileEntity tile : new ArrayList<>(player.world.loadedTileEntityList)) {
            if (!(tile instanceof ChainConveyorTileEntity) || tile.isInvalid()) continue;
            ChainConveyorTileEntity wheel = (ChainConveyorTileEntity) tile;
            for (ChainConveyorTileEntity.Parcel box : wheel.parcels()) {
                Item itemCandidate = box.item.getItem();
                if (!(itemCandidate instanceof com.cogwork.cogworkbridge.content.logistics.packagebox.PackageItem)) continue;
                com.cogwork.cogworkbridge.content.logistics.packagebox.PackageItem item = (com.cogwork.cogworkbridge.content.logistics.packagebox.PackageItem) itemCandidate;
                Vec3d p = wheel.packagePosition(box, 1F);
                double half = item.packageWidth() / 32D, height = item.packageHeight() / 16D;
                AxisAlignedBB aabb = new net.minecraft.util.math.AxisAlignedBB(p.x-half, p.y-.55D-height/2, p.z-half,
                        p.x+half, p.y-.55D+height/2, p.z+half);
                RayTraceResult hit = aabb.calculateIntercept(eye, end);
                if (hit == null || eye.squareDistanceTo(hit.hitVec) > best) continue;
                best = eye.squareDistanceTo(hit.hitVec); nearest = new ParcelHit(wheel, box);
            }
        }
        return nearest;
    }
    public static Hit trace(EntityPlayer player, double reach) {
        Vec3d eye = player.getPositionEyes(1F), ray = player.getLook(1F).normalize().scale(reach);
        RayTraceResult obstruction = player.world.rayTraceBlocks(eye, eye.add(ray), false, true, false);
        double max = obstruction != null && obstruction.hitVec != null ? eye.distanceTo(obstruction.hitVec) : reach;
        Hit nearest = null; double best = max + .05D;
        for (TileEntity tile : new ArrayList<>(player.world.loadedTileEntityList)) {
            if (!(tile instanceof ChainConveyorTileEntity) || tile.isInvalid()) continue;
            ChainConveyorTileEntity wheel = (ChainConveyorTileEntity) tile;
            for (BlockPos target : wheel.connections()) {
                ChainConveyorTileEntity.Geometry g = wheel.geometry(target); Vec3d strand = g.end().subtract(g.start());
                Vec3d w = eye.subtract(g.start()); double a = ray.dotProduct(ray), b = ray.dotProduct(strand), c = strand.dotProduct(strand);
                double d = ray.dotProduct(w), e = strand.dotProduct(w), denominator = a*c-b*b;
                if (c < 1.0e-8 || denominator < 1.0e-8) continue;
                double s = Math.max(0, Math.min(1, (b*e-c*d)/denominator));
                double t = Math.max(0, Math.min(1, (b*s+e)/c));
                s = Math.max(0, Math.min(1, (b*t-d)/a));
                Vec3d p = eye.add(ray.scale(s)), q = g.start().add(strand.scale(t));
                double distance = s * reach;
                if (p.squareDistanceTo(q) > .22D * .22D || distance > best) continue;
                best = distance; nearest = new Hit(wheel, target, (float)(t*g.length()), q);
            }
        }
        return nearest;
    }
}
