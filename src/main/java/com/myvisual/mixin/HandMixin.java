package com.myvisual.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.myvisual.MyVisual;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemInHandRenderer.class)
public class HandMixin {
    @Inject(method = "renderArmWithItem", at = @At("HEAD"))
    private void leaf$before(AbstractClientPlayer player, float partialTick, float pitch,
            InteractionHand hand, float swing, ItemStack item, float equip,
            PoseStack pose, SubmitNodeCollector collector, int light, CallbackInfo ci) {
        boolean right = (player.getMainArm() == HumanoidArm.RIGHT)
                == (hand == InteractionHand.MAIN_HAND);
        pose.pushPose();
        MyVisual.handTransform(pose, right ? 1 : -1, swing);
    }

    @Inject(method = "renderArmWithItem", at = @At("RETURN"))
    private void leaf$after(AbstractClientPlayer player, float partialTick, float pitch,
            InteractionHand hand, float swing, ItemStack item, float equip,
            PoseStack pose, SubmitNodeCollector collector, int light, CallbackInfo ci) {
        pose.popPose();
    }
}
