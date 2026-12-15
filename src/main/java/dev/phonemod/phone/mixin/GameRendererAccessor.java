package dev.phonemod.phone.mixin;

import net.minecraft.client.gui.render.GuiRenderer;
//? if <26.2 {
import net.minecraft.client.gui.render.state.GuiRenderState;
//?}
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.fog.FogRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(GameRenderer.class)
public interface GameRendererAccessor {
    //? if >=26.2 {
    /*@Accessor("guiRenderer")
    GuiRenderer phone$guiRenderer();
    *///?} else {
   @Accessor("guiRenderState")
   GuiRenderState phone$guiRenderState();
    //?}

    //? if >=26.2 {
    /*@Accessor("fogRenderer")
    FogRenderer phone$fogRenderer();
    *///?} else {
   @Accessor("guiRenderer")
   GuiRenderer phone$guiRenderer();
    //?}

    //? if >=26.3 {
    /*/^* fills in the camera's part of this frame's render state (26.1: the world is drawn from it) ^/
    @org.spongepowered.asm.mixin.gen.Invoker("extractCamera")
    void phone$extractCamera(net.minecraft.client.DeltaTracker delta, float partialTick);
    *///?} else if >=26.2 {
    /*/^* fills in the camera's part of this frame's render state (26.1: the world is drawn from it) ^/
    @org.spongepowered.asm.mixin.gen.Invoker("extractCamera")
    void phone$extractCamera(net.minecraft.client.DeltaTracker delta, float partialTick, float cameraEntityPartialTicks);
    *///?} else {
   @Accessor("fogRenderer")
   FogRenderer phone$fogRenderer();
    //?}
}
