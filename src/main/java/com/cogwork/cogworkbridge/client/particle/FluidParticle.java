package com.cogwork.cogworkbridge.client.particle;

import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.Particle;
import net.minecraft.world.World;
import net.minecraftforge.fluids.FluidStack;

public final class FluidParticle extends Particle {
    public FluidParticle(World world, FluidStack fluid, double x, double y, double z, double vx, double vy, double vz) {
        super(world, x, y, z, vx, vy, vz);
        motionX = vx; motionY = vy; motionZ = vz;
        particleGravity = .35F; particleScale = .5F; particleMaxAge = 20 + rand.nextInt(10);
        setParticleTexture(Minecraft.getMinecraft().getTextureMapBlocks().getAtlasSprite(fluid.getFluid().getStill(fluid).toString()));
        int color = fluid.getFluid().getColor(fluid);
        setRBGColorF((color >> 16 & 255) / 255F, (color >> 8 & 255) / 255F, (color & 255) / 255F);
        int alpha = color >>> 24;
        if (alpha != 0) setAlphaF(alpha / 255F);
    }
    @Override public int getFXLayer() { return 1; }
}
