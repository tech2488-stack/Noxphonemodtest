package dev.phonemod.phone.mixin;

import dev.phonemod.phone.render.Flashlight;
import net.minecraft.client.renderer.LevelRenderer;
//? if <26.2 {
import net.minecraft.client.renderer.LevelRenderer.BrightnessGetter;
//?}
import net.minecraft.core.BlockPos;
//? if >=26.2 {
/*import net.minecraft.world.level.BlockAndLightGetter;
*///?} else {
import net.minecraft.world.level.BlockAndTintGetter;
//?}
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

//? if >=26.2 {
/*/^* The phone's flashlight brightens the blocks it points at (vanilla's terrain lighting). ^/
@Mixin(net.minecraft.util.LightCoordsUtil.class)
*///?} else {
@Mixin(LevelRenderer.class)
//?}
public abstract class LevelRendererLightMixin {
    //? if >=26.2 {
    /*@Inject(method = "getLightCoords(Lnet/minecraft/util/LightCoordsUtil$BrightnessGetter;Lnet/minecraft/world/level/BlockAndLightGetter;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;)I",
        at = @At("RETURN"), cancellable = true, require = 0)
    private static void phone$flashlight(net.minecraft.util.LightCoordsUtil.BrightnessGetter getter, BlockAndLightGetter level, BlockState state, BlockPos pos,
                                         CallbackInfoReturnable<Integer> cir) {
        int extra = Flashlight.levelAt(pos);
        if (extra > 0) cir.setReturnValue(Flashlight.brighten(cir.getReturnValueI(), extra));
    }
    *///?} else {
   @Inject(
      method = "getLightColor(Lnet/minecraft/client/renderer/LevelRenderer$BrightnessGetter;Lnet/minecraft/world/level/BlockAndTintGetter;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;)I",
      at = @At("RETURN"),
      cancellable = true,
      require = 0
   )
   private static void phone$flashlight(BrightnessGetter getter, BlockAndTintGetter level, BlockState state, BlockPos pos, CallbackInfoReturnable<Integer> cir) {
      int extra = Flashlight.levelAt(pos);
      if (extra > 0) {
         cir.setReturnValue(Flashlight.brighten(cir.getReturnValueI(), extra));
      }
   }
    //?}
}
