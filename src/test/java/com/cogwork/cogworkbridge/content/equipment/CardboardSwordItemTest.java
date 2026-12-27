package com.cogwork.cogworkbridge.content.equipment;

import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.monster.EntityPolarBear;
import net.minecraft.entity.monster.EntityZombie;
import net.minecraft.entity.passive.EntityCow;
import net.minecraft.entity.passive.EntityLlama;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Bootstrap;
import net.minecraft.init.MobEffects;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.PotionEffect;
import net.minecraft.profiler.Profiler;
import net.minecraft.util.EnumHand;
import net.minecraft.world.World;
import net.minecraft.world.WorldProviderSurface;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraft.world.storage.WorldInfo;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CardboardSwordItemTest {
    // Unit tests run without Forge's event transformer.
    private static AttackEntityEvent attackEvent(EntityPlayer player, EntityLivingBase target) {
        return new AttackEntityEvent(player, target) {
            @Override public boolean isCancelable() { return true; }
        };
    }

    @Test void bonkSlowsAnimalsButNotMonsters() {
        Bootstrap.register();
        World world = new World(null, new WorldInfo(new NBTTagCompound()), new WorldProviderSurface(), new Profiler(), false) {
            protected IChunkProvider createChunkProvider() { return null; }
            protected boolean isChunkLoaded(int x, int z, boolean empty) { return false; }
        };
        world.provider.setWorld(world);
        EntityPlayer player = new EntityPlayer(world, new GameProfile(UUID.randomUUID(), "tester")) {
            public boolean isSpectator() { return false; }
            public boolean isCreative() { return false; }
        };
        player.setHeldItem(EnumHand.MAIN_HAND, new ItemStack(new CardboardSwordItem()));
        for (EntityLivingBase animal : new EntityLivingBase[]{new EntityCow(world), new EntityPolarBear(world), new EntityLlama(world)}) {
            AttackEntityEvent attack = attackEvent(player, animal);
            CardboardSwordItem.onAttack(attack);
            assertTrue(attack.isCanceled());
            PotionEffect slow = animal.getActivePotionEffect(MobEffects.SLOWNESS);
            assertNotNull(slow);
            assertEquals(60, slow.getDuration());
            assertEquals(9, slow.getAmplifier());
            assertTrue(slow.doesShowParticles());
            assertEquals(0D, animal.getEntityAttribute(SharedMonsterAttributes.MOVEMENT_SPEED).getAttributeValue());
        }
        EntityZombie zombie = new EntityZombie(world);
        CardboardSwordItem.onAttack(attackEvent(player, zombie));
        assertFalse(zombie.isPotionActive(MobEffects.SLOWNESS));
    }
}
