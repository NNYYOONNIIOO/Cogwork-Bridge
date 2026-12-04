package com.cogwork.cogworkbridge.client;

import com.cogwork.cogworkbridge.content.contraptions.bearing.BearingContraptionEntity;
import com.cogwork.cogworkbridge.content.contraptions.bearing.BearingContraption;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

/**
 * Client-only target information for one contraption block.
 */
public final class ContraptionMiningSession {
    private final int sequence;
    private final int entityId;
    private final BlockPos localPos;
    private final EnumFacing side;
    private final float interactionAngle;
    private final Vec3d worldHit;
    private final net.minecraft.item.ItemStack tool;
    private final BearingContraption.Snapshot snapshot;

    public ContraptionMiningSession(
            int sequence,
            int entityId,
            BlockPos localPos,
            EnumFacing side,
            float interactionAngle,
            Vec3d worldHit,
            net.minecraft.item.ItemStack tool,
            BearingContraption.Snapshot snapshot) {
        this.sequence = sequence;
        this.entityId = entityId;
        this.localPos = localPos;
        this.side = side;
        this.interactionAngle = interactionAngle;
        this.worldHit = worldHit;
        this.tool = tool;
        this.snapshot = snapshot;
    }

    public int sequence() { return sequence; }
    public int entityId() { return entityId; }
    public BlockPos localPos() { return localPos; }
    public EnumFacing side() { return side; }
    public float interactionAngle() { return interactionAngle; }
    public Vec3d worldHit() { return worldHit; }
    public net.minecraft.item.ItemStack tool() { return tool; }
    public BearingContraption.Snapshot snapshot() { return snapshot; }

    @Override
    public boolean equals(Object other) {
        if (this == other) return true;
        if (!(other instanceof ContraptionMiningSession)) return false;
        ContraptionMiningSession that = (ContraptionMiningSession) other;
        return sequence == that.sequence
                && entityId == that.entityId
                && java.util.Objects.equals(localPos, that.localPos)
                && java.util.Objects.equals(side, that.side)
                && Float.compare(interactionAngle, that.interactionAngle) == 0
                && java.util.Objects.equals(worldHit, that.worldHit)
                && java.util.Objects.equals(tool, that.tool)
                && java.util.Objects.equals(snapshot, that.snapshot);
    }

    @Override
    public int hashCode() {
        int hash = Integer.hashCode(sequence);
        hash = 31 * hash + Integer.hashCode(entityId);
        hash = 31 * hash + java.util.Objects.hashCode(localPos);
        hash = 31 * hash + java.util.Objects.hashCode(side);
        hash = 31 * hash + Float.hashCode(interactionAngle);
        hash = 31 * hash + java.util.Objects.hashCode(worldHit);
        hash = 31 * hash + java.util.Objects.hashCode(tool);
        hash = 31 * hash + java.util.Objects.hashCode(snapshot);
        return hash;
    }

    @Override
    public String toString() {
        return "ContraptionMiningSession[sequence=" + sequence
                + ", entityId=" + entityId
                + ", localPos=" + localPos
                + ", side=" + side
                + ", interactionAngle=" + interactionAngle
                + ", worldHit=" + worldHit
                + ", tool=" + tool
                + ", snapshot=" + snapshot + ']';
    }

    private static int nextSequence;

    public static ContraptionMiningSession from(
            ContraptionInteractionClientEvents.ContraptionHit hit) {
        Minecraft minecraft = Minecraft.getMinecraft();
        EntityPlayerSP player = minecraft.player;
        return new ContraptionMiningSession(
                ++nextSequence,
                hit.entity().getEntityId(),
                hit.hit().localPos().toImmutable(),
                hit.hit().side(),
                (float) hit.entity().getPartialAngle(
                        minecraft.getRenderPartialTicks()),
                hit.hit().worldHit(),
                player.getHeldItemMainhand().copy(),
                hit.hit().snapshot());
    }

    public boolean matches(ContraptionInteractionClientEvents.ContraptionHit hit) {
        if (hit == null) {
            return false;
        }
        return entityId == hit.entity().getEntityId()
                && localPos.equals(hit.hit().localPos())
                && snapshot.state().getBlock()
                == hit.hit().snapshot().state().getBlock();
    }

    public boolean toolChanged(EntityPlayerSP player) {
        if (player == null) {
            return false;
        }
        return net.minecraftforge.client.ForgeHooksClient
                .shouldCauseBlockBreakReset(tool, player.getHeldItemMainhand());
    }

    public BearingContraptionEntity findEntity(EntityPlayerSP player) {
        if (player == null || player.world == null) {
            return null;
        }
        net.minecraft.entity.Entity entity = player.world.getEntityByID(entityId);
        if (!(entity instanceof BearingContraptionEntity)
                || !((BearingContraptionEntity) entity).hasContraptionData()) {
            return null;
        }
        BearingContraptionEntity contraption = (BearingContraptionEntity) entity;
        return contraption;
    }

    public ContraptionMiningSession moved(BearingContraptionEntity target,
                                          ContraptionInteractionClientEvents.ContraptionHit hit) {
        return new ContraptionMiningSession(
                sequence, entityId, localPos, hit.hit().side(),
                (float) target.getPartialAngle(
                        Minecraft.getMinecraft().getRenderPartialTicks()),
                hit.hit().worldHit(), tool, hit.hit().snapshot());
    }

}
