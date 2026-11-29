package com.divinis.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.divinis.client.Glints;

import net.minecraft.client.renderer.RenderType;

/** Minecraft's glint types give the blue, gold or red glint of a highly enchanted item instead (client.Glints). */
@Mixin(RenderType.class)
public abstract class RenderTypeMixin {
    @Inject(method = "glint", at = @At("HEAD"), cancellable = true)
    private static void divinis$glint(CallbackInfoReturnable<RenderType> cir) {
        pick(Glints.GLINT, cir);
    }

    @Inject(method = "glintTranslucent", at = @At("HEAD"), cancellable = true)
    private static void divinis$glintTranslucent(CallbackInfoReturnable<RenderType> cir) {
        pick(Glints.GLINT_TRANSLUCENT, cir);
    }

    @Inject(method = "entityGlint", at = @At("HEAD"), cancellable = true)
    private static void divinis$entityGlint(CallbackInfoReturnable<RenderType> cir) {
        pick(Glints.ENTITY, cir);
    }

    @Inject(method = "entityGlintDirect", at = @At("HEAD"), cancellable = true)
    private static void divinis$entityGlintDirect(CallbackInfoReturnable<RenderType> cir) {
        pick(Glints.ENTITY_DIRECT, cir);
    }

    @Inject(method = "armorEntityGlint", at = @At("HEAD"), cancellable = true)
    private static void divinis$armorEntityGlint(CallbackInfoReturnable<RenderType> cir) {
        pick(Glints.ARMOR, cir);
    }

    private static void pick(int kind, CallbackInfoReturnable<RenderType> cir) {
        RenderType ours = Glints.pick(kind);
        if (ours != null) cir.setReturnValue(ours);
    }
}
