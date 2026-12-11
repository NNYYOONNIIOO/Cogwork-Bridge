package com.cogwork.cogworkbridge.client;

import com.cogwork.cogworkbridge.Reference;
import com.cogwork.cogworkbridge.content.contraptions.bearing.BearingContraptionEntity;
import com.cogwork.cogworkbridge.content.trains.track.RailwayCarriageEntity;
import com.cogwork.cogworkbridge.content.trains.track.TrainControlInputPacket;
import com.cogwork.cogworkbridge.content.trains.track.TrainControlsBlock;
import com.cogwork.cogworkbridge.network.ModNetwork;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.I18n;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.entity.Entity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraftforge.client.event.InputUpdateEvent;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import java.util.List;
import java.util.UUID;

@Mod.EventBusSubscriber(modid=Reference.MOD_ID,value=Side.CLIENT)
public final class TrainControlClient {
    private static final TrainSpeedHud SPEED_HUD = new TrainSpeedHud();
    private static int carriage=-1,lastMask=-1,refresh,spawnGrace;
    private static BlockPos controlsPos;
    private static BearingContraptionEntity cabBody;
    private TrainControlClient() { }
    public static void start(int entityId, BlockPos pos) {
        if (pos == null) {
            // A server-side release for another carriage must not clear a newer session.
            if (entityId < 0 || carriage == entityId) reset();
            return;
        }
        SPEED_HUD.reset();
        cabBody = null;
        carriage=entityId;controlsPos=pos.toImmutable();lastMask=-1;refresh=0;spawnGrace=40;
    }
    public static boolean isControlling(int entityId,BlockPos pos){return carriage==entityId&&pos.equals(controlsPos);}
    public static int inputMask(){return Math.max(0,lastMask);}
    private static boolean pressed(KeyBinding key){
        int code=key.getKeyCode();return code<0?Mouse.isButtonDown(code+100):code!=0&&Keyboard.isKeyDown(code);
    }
    private static void stop(){
        if(carriage>=0)ModNetwork.CHANNEL.sendToServer(new TrainControlInputPacket(carriage,0,true));
        reset();
    }
    private static void reset(){carriage=-1;lastMask=-1;controlsPos=null;cabBody=null;SPEED_HUD.reset();}

    private static RailwayCarriageEntity controlledCarriage(Minecraft mc) {
        if (carriage < 0 || mc.world == null) return null;
        Entity entity = mc.world.getEntityByID(carriage);
        return entity instanceof RailwayCarriageEntity && !entity.isDead ? (RailwayCarriageEntity) entity : null;
    }

    private static void updateCabBody(Minecraft mc, RailwayCarriageEntity controlled) {
        UUID mountId = controlled.getUniqueID();
        if (cabBody != null && !cabBody.isDead && cabBody.world == mc.world
                && mountId.equals(cabBody.mountedCartId())) return;

        cabBody = null;
        // The carriage's body ID is server-side; the carried body syncs its mount UUID to clients.
        for (Entity entity : mc.world.loadedEntityList) {
            if (entity instanceof BearingContraptionEntity && !entity.isDead) {
                BearingContraptionEntity body = (BearingContraptionEntity) entity;
                if (mountId.equals(body.mountedCartId())) {
                    cabBody = body;
                    break;
                }
            }
        }
    }

    private static int directionFrame(Minecraft mc, float partialTicks) {
        Entity view = mc.getRenderViewEntity();
        BearingContraptionEntity cab = cabBody;
        int mask = inputMask();
        if (view == null || controlsPos == null || cab == null || cab.world != mc.world
                || !cab.hasContraptionData() || cab.getMobileChunk() == null) {
            return TrainSpeedHud.directionFrame(0F, 0F, mask);
        }
        IBlockState controls = cab.getMobileChunk().getBlockState(controlsPos);
        if (!(controls.getBlock() instanceof TrainControlsBlock)) return TrainSpeedHud.directionFrame(0F, 0F, mask);

        EnumFacing forward = controls.getValue(TrainControlsBlock.FACING).getOpposite();
        // Use the interpolated carriage pose, not its velocity (which is zero when stopped).
        Vec3d forwardPoint = cab.railwayBlockPointToRenderWorld(controlsPos.offset(forward), .5D, partialTicks);
        Vec3d origin = cab.railwayBlockPointToRenderWorld(controlsPos, .5D, partialTicks);
        float forwardYaw = (float) Math.toDegrees(Math.atan2(origin.x - forwardPoint.x, forwardPoint.z - origin.z));
        float viewYaw = view.prevRotationYaw
                + MathHelper.wrapDegrees(view.rotationYaw - view.prevRotationYaw) * partialTicks;
        if (mc.gameSettings.thirdPersonView == 2) viewYaw += 180F;
        return TrainSpeedHud.directionFrame(forwardYaw, viewYaw, mask);
    }

    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event){
        if(event.phase!=TickEvent.Phase.END||carriage<0)return;
        Minecraft mc=Minecraft.getMinecraft();
        if(mc.player==null||mc.world==null){reset();return;}
        if(mc.currentScreen!=null||pressed(mc.gameSettings.keyBindSneak)||mc.player.isSpectator()){stop();return;}
        RailwayCarriageEntity controlled = controlledCarriage(mc);
        if(controlled==null){if(spawnGrace-->0)return;stop();return;}
        spawnGrace=0;
        updateCabBody(mc, controlled);
        SPEED_HUD.tick(controlled.drivingSpeed());
        int mask=(pressed(mc.gameSettings.keyBindForward)?1:0)|(pressed(mc.gameSettings.keyBindBack)?2:0)
                |(pressed(mc.gameSettings.keyBindLeft)?4:0)|(pressed(mc.gameSettings.keyBindRight)?8:0)|(pressed(mc.gameSettings.keyBindJump)?16:0)
                |(pressed(mc.gameSettings.keyBindSprint)?32:0);
        if(mask!=lastMask||++refresh>=5){ModNetwork.CHANNEL.sendToServer(new TrainControlInputPacket(carriage,mask,false));lastMask=mask;refresh=0;}
    }
    @SubscribeEvent public static void preventMovement(InputUpdateEvent event){
        if(carriage<0||event.getEntityPlayer()!=Minecraft.getMinecraft().player)return;
        event.getMovementInput().moveForward=0F;event.getMovementInput().moveStrafe=0F;event.getMovementInput().jump=false;
    }

    private static boolean showDrivingHud(Minecraft mc) {
        return mc.player != null && mc.player.isEntityAlive() && !mc.player.isSpectator()
                && mc.currentScreen == null && !mc.gameSettings.hideGUI && controlledCarriage(mc) != null;
    }

    @SubscribeEvent public static void replaceVanillaMeter(RenderGameOverlayEvent.Pre event) {
        RenderGameOverlayEvent.ElementType type = event.getType();
        // Create puts the speed bar on the experience row, which can also host the mount meter.
        if ((type == RenderGameOverlayEvent.ElementType.EXPERIENCE || type == RenderGameOverlayEvent.ElementType.JUMPBAR)
                && showDrivingHud(Minecraft.getMinecraft())) event.setCanceled(true);
    }

    @SubscribeEvent public static void renderHud(RenderGameOverlayEvent.Post event){
        if(event.getType()!=RenderGameOverlayEvent.ElementType.ALL)return;
        Minecraft mc=Minecraft.getMinecraft();
        if (!showDrivingHud(mc)) return;
        float partialTicks = event.getPartialTicks();
        SPEED_HUD.render(mc, event.getResolution(), partialTicks, directionFrame(mc, partialTicks));
        String hint=I18n.format("cogworkbridge.train.controls_hint",mc.gameSettings.keyBindJump.getDisplayName(),
                mc.gameSettings.keyBindSprint.getDisplayName(),mc.gameSettings.keyBindSneak.getDisplayName());
        List<String> lines=mc.fontRenderer.listFormattedStringToWidth(hint,Math.max(1,event.getResolution().getScaledWidth()-20));
        int y=event.getResolution().getScaledHeight()-62-(lines.size()-1)*mc.fontRenderer.FONT_HEIGHT;
        for(String line:lines) {
            mc.fontRenderer.drawStringWithShadow(line,(event.getResolution().getScaledWidth()-mc.fontRenderer.getStringWidth(line))/2F,y,0xffffff);
            y+=mc.fontRenderer.FONT_HEIGHT;
        }
    }
}
