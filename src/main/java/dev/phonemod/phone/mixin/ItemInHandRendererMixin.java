package dev.phonemod.phone.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.phonemod.phone.render.PhoneHand;
import net.minecraft.client.player.AbstractClientPlayer;
//? if >=26.3 {
/*import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
*///?} else {
import net.minecraft.client.renderer.ItemInHandRenderer;
//?}
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

//? if >=26.3 {
/*/^* While the phone is out, the hand that holds it shows your arm holding the phone instead of its item. ^/
@Mixin(FirstPersonHandsAndItemsRenderer.class)
*///?} else {
@Mixin(ItemInHandRenderer.class)
//?}
public abstract class ItemInHandRendererMixin {
    //? if >=26.3 {
    /*@Inject(method = "submitArmWithItem", at = @At("HEAD"), cancellable = true)
    private void phone$holdPhone(net.minecraft.client.renderer.state.level.PlayerRenderState playerState,
                                 net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState hands,
                                 float partialTick, float pitch, InteractionHand hand, float swing,
                                 ItemStack stack, float equip, PoseStack poseStack, SubmitNodeCollector collector, int light,
                                 CallbackInfo ci) {
        AbstractClientPlayer player = net.minecraft.client.Minecraft.getInstance().player;
        if (player != null && PhoneHand.render(player, hand, partialTick, poseStack, collector, light)) ci.cancel();
    }
    *///?} else if >=26.2 {
   /*@Inject(method = "submitArmWithItem", at = @At("HEAD"), cancellable = true)
   private void phone$holdPhone(
      AbstractClientPlayer player,
      float partialTick,
      float pitch,
      InteractionHand hand,
      float swing,
      ItemStack stack,
      float equip,
      PoseStack poseStack,
      SubmitNodeCollector collector,
      int light,
      CallbackInfo ci
   ) {
      if (PhoneHand.render(player, hand, partialTick, poseStack, collector, light)) {
         ci.cancel();
      }
   }
    *///?} else {
   @Inject(method = "renderArmWithItem", at = @At("HEAD"), cancellable = true)
   private void phone$holdPhone(
      AbstractClientPlayer player,
      float partialTick,
      float pitch,
      InteractionHand hand,
      float swing,
      ItemStack stack,
      float equip,
      PoseStack poseStack,
      SubmitNodeCollector collector,
      int light,
      CallbackInfo ci
   ) {
      if (PhoneHand.render(player, hand, partialTick, poseStack, collector, light)) {
         ci.cancel();
      }
   }
    //?}
}
