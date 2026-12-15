package dev.phonemod.phone.mixin;

import dev.phonemod.phone.media.ViewCapture;
import dev.phonemod.phone.render.PhoneScreenTexture;
import dev.phonemod.phone.render.SelfieCam;
//? if <26.2 {
import net.minecraft.client.Camera;
//?}
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
//? if <26.2 {
import org.joml.Matrix4f;
//?}
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//? if <26.2 {
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
//?}

@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
    //? if >=26.4 {
    /*/^* the frame's timing, kept for drawing the phone (26.3: render() no longer gets it) ^/
    private static DeltaTracker phone$delta;

    @Inject(method = "extract(Lnet/minecraft/client/DeltaTracker;Z)V", at = @At("HEAD"))
    private void phone$keepDelta(DeltaTracker delta, boolean renderLevel, CallbackInfo ci) {
        phone$delta = delta;
        PhoneScreenTexture.delta = delta;
    }

    /^* before the world is drawn: draw the phone's screen and copy it into the phone's texture ^/
    @Inject(method = "render()V",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GameRenderer;renderLevel()V"))
    private void phone$drawScreen(CallbackInfo ci) {
        if (phone$delta != null) PhoneScreenTexture.update((GameRenderer) (Object) this, phone$delta);
    }

    /^* after the world, before hands: grab the view for the camera/FaceTime, without the phone in it ^/
    @Inject(method = "renderItemInHand(Lnet/minecraft/client/renderer/state/level/CameraRenderState;Lnet/minecraft/client/renderer/state/level/PlayerRenderState;Lcom/mojang/renderpearl/api/textures/GpuTextureView;)V", at = @At("HEAD"), cancellable = true, require = 0)
    private void phone$capture(net.minecraft.client.renderer.state.level.CameraRenderState camera, net.minecraft.client.renderer.state.level.PlayerRenderState player,
                               com.mojang.renderpearl.api.textures.GpuTextureView lightmap, CallbackInfo ci) {
        // the front camera's own picture of the world has no first-person hands in it
        if (SelfieCam.inPass()) { ci.cancel(); return; }
        ViewCapture.frame();
    }

    *///?} else if >=26.3 {
    /*/^* the frame's timing, kept for drawing the phone (26.3: render() no longer gets it) ^/
    private static DeltaTracker phone$delta;

    @Inject(method = "extract(Lnet/minecraft/client/DeltaTracker;Z)V", at = @At("HEAD"))
    private void phone$keepDelta(DeltaTracker delta, boolean renderLevel, CallbackInfo ci) {
        phone$delta = delta;
    }

    /^* before the world is drawn: draw the phone's screen and copy it into the phone's texture ^/
    @Inject(method = "render()V",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GameRenderer;renderLevel()V"))
    private void phone$drawScreen(CallbackInfo ci) {
        if (phone$delta != null) PhoneScreenTexture.update((GameRenderer) (Object) this, phone$delta);
    }

    /^* after the world, before hands: grab the view for the camera/FaceTime, without the phone in it ^/
    @Inject(method = "renderItemInHand(Lnet/minecraft/client/renderer/state/level/CameraRenderState;Lnet/minecraft/client/renderer/state/level/PlayerRenderState;Lcom/mojang/renderpearl/api/textures/GpuTextureView;)V", at = @At("HEAD"), cancellable = true, require = 0)
    private void phone$capture(net.minecraft.client.renderer.state.level.CameraRenderState camera, net.minecraft.client.renderer.state.level.PlayerRenderState player,
                               com.mojang.renderpearl.api.textures.GpuTextureView lightmap, CallbackInfo ci) {
        // the front camera's own picture of the world has no first-person hands in it
        if (SelfieCam.inPass()) { ci.cancel(); return; }
        ViewCapture.frame();
    }

    *///?} else if >=26.2 {
    /*/^* before the world is drawn: draw the phone's screen and copy it into the phone's texture ^/
    @Inject(method = "render(Lnet/minecraft/client/DeltaTracker;Z)V",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GameRenderer;renderLevel(Lnet/minecraft/client/DeltaTracker;)V"))
    private void phone$drawScreen(DeltaTracker delta, boolean renderLevel, CallbackInfo ci) {
        PhoneScreenTexture.update((GameRenderer) (Object) this, delta);
    }

    /^* after the world, before hands: grab the view for the camera/FaceTime, without the phone in it ^/
    @Inject(method = "renderItemInHand(Lnet/minecraft/client/renderer/state/level/CameraRenderState;FLorg/joml/Matrix4fc;)V", at = @At("HEAD"), cancellable = true, require = 0)
    private void phone$capture(net.minecraft.client.renderer.state.level.CameraRenderState camera, float partialTick,
                               org.joml.Matrix4fc projection, CallbackInfo ci) {
        // the front camera's own picture of the world has no first-person hands in it
        if (SelfieCam.inPass()) { ci.cancel(); return; }
        ViewCapture.frame();
    }

    *///?} else {
   @Inject(
      method = "render(Lnet/minecraft/client/DeltaTracker;Z)V",
      at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GameRenderer;renderLevel(Lnet/minecraft/client/DeltaTracker;)V")
   )
   private void phone$drawScreen(DeltaTracker delta, boolean renderLevel, CallbackInfo ci) {
      PhoneScreenTexture.update((GameRenderer)(Object)this, delta);
   }

   @Inject(method = "renderItemInHand(FZLorg/joml/Matrix4f;)V", at = @At("HEAD"), cancellable = true, require = 0)
   private void phone$capture(float partialTick, boolean sleeping, Matrix4f projection, CallbackInfo ci) {
      if (SelfieCam.inPass()) {
         ci.cancel();
      } else {
         ViewCapture.frame();
      }
   }

   @Inject(method = "getFov(Lnet/minecraft/client/Camera;FZ)F", at = @At("HEAD"), cancellable = true, require = 0)
   private void phone$selfieFov(Camera camera, float partialTick, boolean useFovSetting, CallbackInfoReturnable<Float> cir) {
      if (SelfieCam.inPass()) {
         cir.setReturnValue(SelfieCam.passFov);
      }
   }
    //?}
}
