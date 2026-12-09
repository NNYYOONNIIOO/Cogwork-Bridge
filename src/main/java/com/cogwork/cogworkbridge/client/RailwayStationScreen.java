package com.cogwork.cogworkbridge.client;

import com.cogwork.cogworkbridge.content.trains.track.RailwayStationPacket;
import com.cogwork.cogworkbridge.content.trains.track.RailwayTargetTile;
import com.cogwork.cogworkbridge.content.trains.track.RailwayTrainNamePacket;
import com.cogwork.cogworkbridge.util.StringChecks;
import com.cogwork.cogworkbridge.network.ModNetwork;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.resources.I18n;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import org.lwjgl.input.Keyboard;
import java.io.IOException;
import java.util.Objects;
import java.util.UUID;

/** Station and assembly panels using Create's station atlas and button layout. */
public final class RailwayStationScreen extends GuiScreen {
    private static final ResourceLocation STATION=new ResourceLocation("create","textures/gui/schedule_2.png");
    private static final ResourceLocation ASSEMBLY=new ResourceLocation("create","textures/gui/assemble.png");
    private static final ResourceLocation WIDGETS=new ResourceLocation("create","textures/gui/widgets.png");
    private static final String DEFAULT_STATION="Track Station";
    private final BlockPos pos;
    private final Boolean initialMode;
    private String draftName;
    private GuiTextField name, trainName;
    private StationButton assemblyButton;
    private UUID displayedTrain;
    private String syncedTrainName = "", initialTrainInput = "", submittedTrainName;
    private int left,top;
    private boolean assembling,suppressClose;

    public RailwayStationScreen(BlockPos pos){this(pos,null,null);}
    private RailwayStationScreen(BlockPos pos,Boolean initialMode,String draftName) {
        this.pos=pos.toImmutable();this.initialMode=initialMode;this.draftName=draftName;
    }
    private RailwayTargetTile.Station station() {
        Object candidateS;
        return mc.world!=null&&(candidateS = mc.world.getTileEntity(pos)) instanceof RailwayTargetTile.Station?((RailwayTargetTile.Station) candidateS):null;
    }
    @Override public void initGui() {
        RailwayTargetTile.Station tile=station();
        if(tile==null){mc.displayGuiScreen(null);return;}
        assembling=initialMode!=null?initialMode:tile.assembling();
        if(draftName==null)draftName=tile.name();
        int h=assembling?178:127;
        left=(width-200)/2;top=(height-h)/2;
        String previousTrainInput = trainName == null ? null : trainName.getText();
        boolean trainInputFocused = trainName != null && trainName.isFocused();
        buttonList.clear();name=null;trainName=null;assemblyButton=null;
        if(!assembling) {
            name=new GuiTextField(0,fontRenderer,left+23,top+4,154,10);
            name.setEnableBackgroundDrawing(false);name.setTextColor(0x592424);name.setMaxStringLength(25);
            try (StationNameFontScope ignored = useStationNameFont()) {
                name.setText(DEFAULT_STATION.equals(draftName)?I18n.format("gui.cogworkbridge.station.default_name"):draftName);
                centerName();
            }
            trainName = new GuiTextField(1, fontRenderer, left+26, top+43, 148, 16);
            trainName.setMaxStringLength(RailwayTrainNamePacket.MAX_LENGTH);
            if (previousTrainInput != null) {
                trainName.setText(previousTrainInput);
                trainName.setFocused(trainInputFocused);
            }
            assemblyButton = new StationButton(1,left+84,top+65,14);
            buttonList.add(assemblyButton);
            refreshTrain(tile);
        } else {
            buttonList.add(new CreateIconButton(1,left+73,top+154,1,0));
            buttonList.add(new StationButton(2,left+94,top+154,64));
        }
        buttonList.add(new CreateIconButton(0,left+167,top+h-24,0,1));
        Keyboard.enableRepeatEvents(true);
    }
    private void refreshTrain(RailwayTargetTile.Station tile) {
        if (trainName == null) return;
        UUID id = tile == null ? null : tile.presentTrainId();
        String latestName = id == null ? "" : tile.presentTrainName();
        if (!Objects.equals(displayedTrain, id)) {
            displayedTrain = id;
            trainName.setFocused(false);
            resetTrainInput(latestName);
        } else if (!latestName.equals(syncedTrainName)
                && (!trainName.isFocused() || trainName.getText().equals(initialTrainInput)
                || trainName.getText().equals(latestName))) {
            resetTrainInput(latestName);
        }
        syncedTrainName = latestName;
        trainName.setVisible(id != null);
        assemblyButton.x = left+(id == null ? 84 : 94);
        assemblyButton.iconU = id == null ? 14 : 39;
    }
    private void resetTrainInput(String value) {
        trainName.setText(value);
        trainName.setCursorPositionEnd();
        initialTrainInput = trainName.getText();
        submittedTrainName = null;
    }
    private void submitTrainName() {
        if (mc.player == null || trainName == null || displayedTrain == null) return;
        String text = trainName.getText();
        String value = text.trim();
        if (text.equals(initialTrainInput) || StringChecks.isBlank(value)
                || value.equals(syncedTrainName) || value.equals(submittedTrainName)) return;
        ModNetwork.CHANNEL.sendToServer(new RailwayTrainNamePacket(pos, displayedTrain, value));
        submittedTrainName = value;
    }
    private StationNameFontScope useStationNameFont() {
        // Honor the force option even if the shared renderer is not already in Unicode mode.
        // When the option is off, leave the game's language and font behavior unchanged.
        return mc.gameSettings.forceUnicodeFont && !fontRenderer.getUnicodeFlag()
                ? new StationNameFontScope(fontRenderer) : null;
    }
    private int centerName() {
        if (name == null) return 0;
        int textWidth = fontRenderer.getStringWidth(name.getText());
        name.x = left + Math.max(23, (200 - textWidth) / 2);
        return textWidth;
    }
    private String currentName() {
        if(name==null)return draftName;
        String value=name.getText();
        if(DEFAULT_STATION.equals(draftName)&&I18n.format("gui.cogworkbridge.station.default_name").equals(value))
            return DEFAULT_STATION;
        return value;
    }
    private void send(String value,boolean mode,boolean assemble) {
        if(mc.player!=null&&value!=null)ModNetwork.CHANNEL.sendToServer(new RailwayStationPacket(pos,value,mode,assemble));
    }
    private void switchMode(boolean next) {
        submitTrainName();
        String value=currentName();send(value,next,false);suppressClose=true;
        mc.displayGuiScreen(new RailwayStationScreen(pos,next,value));
    }
    @Override protected void actionPerformed(GuiButton button) {
        if(button.id==0){mc.displayGuiScreen(null);return;}
        if(button.id==1){switchMode(!assembling);return;}
        if(button.id==2){send(currentName(),true,true);suppressClose=true;mc.displayGuiScreen(null);}
    }
    @Override protected void keyTyped(char c,int key)throws IOException {
        if (trainName != null && trainName.getVisible() && trainName.isFocused()) {
            if (key == Keyboard.KEY_RETURN || key == Keyboard.KEY_NUMPADENTER) {
                submitTrainName();
                trainName.setFocused(false);
                return;
            }
            if (trainName.textboxKeyTyped(c, key)) return;
        }
        if(name!=null&&(key==Keyboard.KEY_RETURN||key==Keyboard.KEY_NUMPADENTER)&&name.isFocused()) {
            name.setFocused(false);return;
        }
        if (name != null) {
            try (StationNameFontScope ignored = useStationNameFont()) {
                if(name.textboxKeyTyped(c,key)){centerName();return;}
            }
        }
        super.keyTyped(c,key);
    }
    @Override protected void mouseClicked(int x,int y,int button)throws IOException {
        if (trainName != null && trainName.getVisible() && trainName.mouseClicked(x, y, button)) {
            if (name != null) name.setFocused(false);
            return;
        }
        if (name != null) {
            try (StationNameFontScope ignored = useStationNameFont()) {
                if(button==0&&y>=top&&y<top+14&&x>=left&&x<left+190) {
                    name.setFocused(true);name.setCursorPositionEnd();return;
                }
                name.mouseClicked(x,y,button);
            }
        }
        super.mouseClicked(x,y,button);
    }
    @Override public void updateScreen(){
        if (name != null) name.updateCursorCounter();
        if (trainName != null) {
            refreshTrain(station());
            trainName.updateCursorCounter();
        }
    }
    @Override public void onGuiClosed() {
        Keyboard.enableRepeatEvents(false);
        if(!suppressClose){submitTrainName();send(currentName(),assembling,false);}
        for(GuiButton button:buttonList)if(button instanceof CreateIconButton)((CreateIconButton) button).release();
    }
    @Override public void drawScreen(int x,int y,float partial) {
        drawDefaultBackground();GlStateManager.color(1F,1F,1F,1F);
        mc.getTextureManager().bindTexture(assembling?ASSEMBLY:STATION);
        if(assembling) {
            Gui.drawModalRectWithCustomSizedTexture(left,top,0,0,200,178,256,256);
            String title=I18n.format("gui.cogworkbridge.station.assembly");
            fontRenderer.drawString(title,left+100-fontRenderer.getStringWidth(title)/2,top+4,0x0e2233);
            fontRenderer.drawSplitString(I18n.format("gui.cogworkbridge.station.assembly_hint"),left+28,top+62,138,0x7a7a7a);
        } else {
            Gui.drawModalRectWithCustomSizedTexture(left,top,0,111,200,127,256,256);
            if (name != null) drawStationName();
        }
        if (trainName != null && trainName.getVisible()) {
            String label = I18n.format("gui.cogworkbridge.station.train_name");
            fontRenderer.drawString(label, left+(200-fontRenderer.getStringWidth(label))/2, top+20, 0xffdfa0);
            trainName.drawTextBox();
        }
        super.drawScreen(x,y,partial);
        for(GuiButton button:buttonList)if(button.isMouseOver()) {
            RailwayTargetTile.Station tile=station();
            String key=button.id==1?(assembling?"gui.cogworkbridge.station.cancel"
                    :tile!=null&&tile.trainPresent()?"gui.cogworkbridge.station.disassemble":"gui.cogworkbridge.station.new_train")
                    :button.id==2?"gui.cogworkbridge.station.assemble":null;
            if(key!=null)drawHoveringText(I18n.format(key),x,y);
        }
    }
    private void drawStationName() {
        try (StationNameFontScope ignored = useStationNameFont()) {
            int textWidth = centerName();
            name.drawTextBox();
            if (!name.isFocused()) {
                int editX=Math.min(left+170,name.x+textWidth+5);
                GlStateManager.color(1,1,1,1);mc.getTextureManager().bindTexture(STATION);
                Gui.drawModalRectWithCustomSizedTexture(editX,top+1,0,239,13,13,256,256);
            }
        }
    }
    @Override public boolean doesGuiPauseGame(){return false;}

    private static final class StationNameFontScope implements AutoCloseable {
        private final FontRenderer renderer;
        private final boolean previousFlag;

        private StationNameFontScope(FontRenderer renderer) {
            this.renderer = renderer;
            this.previousFlag = renderer.getUnicodeFlag();
            renderer.setUnicodeFlag(true);
        }

        @Override public void close() {
            renderer.setUnicodeFlag(previousFlag);
        }
    }

    /** Upstream's 26-pixel wide station buttons use icons from the station atlas. */
    private static final class StationButton extends GuiButton {
        private int iconU;
        StationButton(int id,int x,int y,int iconU){super(id,x,y,26,18,"");this.iconU=iconU;}
        @Override public void drawButton(Minecraft mc,int mouseX,int mouseY,float partial) {
            if(!visible)return;
            hovered=mouseX>=x&&mouseY>=y&&mouseX<x+width&&mouseY<y+height;
            GlStateManager.color(1,1,1,1);GlStateManager.enableBlend();
            mc.getTextureManager().bindTexture(WIDGETS);
            int u=!enabled?90:hovered?18:0;
            Gui.drawModalRectWithCustomSizedTexture(x,y,u,0,18,18,256,256);
            Gui.drawModalRectWithCustomSizedTexture(x+9,y,u+1,0,17,18,256,256);
            mc.getTextureManager().bindTexture(STATION);
            Gui.drawModalRectWithCustomSizedTexture(x+1,y+1,iconU,239,24,16,256,256);
        }
    }
}
