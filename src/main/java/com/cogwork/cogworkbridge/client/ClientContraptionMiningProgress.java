package com.cogwork.cogworkbridge.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.util.math.BlockPos;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Client copy of server-authoritative carried-block breaking stages. */
public final class ClientContraptionMiningProgress {

    private static final Map<Integer, Entry> ENTRIES = new HashMap<>();
    private static WorldClient currentWorld;

    private ClientContraptionMiningProgress() {
    }

    public static void update(int playerId, int sequence, int entityId,
                              BlockPos localPos, int stage) {
        WorldClient world = Minecraft.getMinecraft().world;
        if (world != currentWorld) {
            ENTRIES.clear();
            currentWorld = world;
        }
        if (world == null) {
            return;
        }
        Entry old = ENTRIES.get(playerId);
        if (stage < 0) {
            if (old != null && old.sequence() == sequence) {
                ENTRIES.remove(playerId);
            }
            ContraptionInteractionClientEvents.serverMiningResult(
                    playerId, sequence, entityId, localPos, stage);
        } else if (stage <= 9) {
            Minecraft mc = Minecraft.getMinecraft();
            if (mc.player != null && mc.player.getEntityId() == playerId
                    && !ContraptionInteractionClientEvents.isCurrentMining(
                            sequence, entityId, localPos)) {
                return;
            }
            ENTRIES.put(playerId, new Entry(sequence, entityId,
                    localPos.toImmutable(), stage, world.getTotalWorldTime() + 60L));
        }
    }

    public static List<Entry> forEntity(int entityId) {
        WorldClient world = Minecraft.getMinecraft().world;
        if (world != currentWorld) {
            ENTRIES.clear();
            currentWorld = world;
        }
        List<Entry> result = new ArrayList<>();
        if (world == null) {
            return result;
        }
        long now = world.getTotalWorldTime();
        ENTRIES.values().removeIf(entry -> entry.expiresAt() < now);
        for (Entry entry : ENTRIES.values()) {
            if (entry.entityId() == entityId) {
                result.add(entry);
            }
        }
        return result;
    }

    public static void clear() {
        ENTRIES.clear();
        currentWorld = null;
    }

    public static void clearSession(int playerId, int sequence) {
        Entry entry = ENTRIES.get(playerId);
        if (entry != null && entry.sequence() == sequence) {
            ENTRIES.remove(playerId);
        }
    }

    public static final class Entry {
        private final int sequence;
        private final int entityId;
        private final BlockPos localPos;
        private final int stage;
        private final long expiresAt;

        public Entry(int sequence, int entityId, BlockPos localPos, int stage, long expiresAt) {
            this.sequence = sequence;
            this.entityId = entityId;
            this.localPos = localPos;
            this.stage = stage;
            this.expiresAt = expiresAt;
        }

        public int sequence() { return sequence; }
        public int entityId() { return entityId; }
        public BlockPos localPos() { return localPos; }
        public int stage() { return stage; }
        public long expiresAt() { return expiresAt; }

        @Override
        public boolean equals(Object other) {
            if (this == other) return true;
            if (!(other instanceof Entry)) return false;
            Entry that = (Entry) other;
            return sequence == that.sequence
                    && entityId == that.entityId
                    && java.util.Objects.equals(localPos, that.localPos)
                    && stage == that.stage
                    && expiresAt == that.expiresAt;
        }

        @Override
        public int hashCode() {
            int hash = Integer.hashCode(sequence);
            hash = 31 * hash + Integer.hashCode(entityId);
            hash = 31 * hash + java.util.Objects.hashCode(localPos);
            hash = 31 * hash + Integer.hashCode(stage);
            hash = 31 * hash + Long.hashCode(expiresAt);
            return hash;
        }

        @Override
        public String toString() {
            return "Entry[sequence=" + sequence
                    + ", entityId=" + entityId
                    + ", localPos=" + localPos
                    + ", stage=" + stage
                    + ", expiresAt=" + expiresAt + ']';
        }
    }
}
