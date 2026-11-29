package com.divinis.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/**
 * An enchanted item's name shows its level: "Blacksteel Longsword +3"; from +6 it shines, and the glint drawn next takes
 * its colour from its level (enchanting.Enchanting, client.Glints).
 */
@Mixin(ItemStack.class)
public abstract class ItemStackMixin {
    @Inject(method = "getHoverName", at = @At("RETURN"), cancellable = true)
    private void divinis$enchantLevel(CallbackInfoReturnable<Component> cir) {
        int level = com.divinis.enchanting.Enchanting.level((ItemStack) (Object) this);
        if (level > 0) {
            cir.setReturnValue(cir.getReturnValue().copy().append(Component.literal(" +" + level).withStyle(s -> s.withColor(0xC8A6FF))));
        }
    }

    @Inject(method = "hasFoil", at = @At("RETURN"), cancellable = true)
    private void divinis$enchantGlint(CallbackInfoReturnable<Boolean> cir) {
        int level = com.divinis.enchanting.Enchanting.level((ItemStack) (Object) this);
        boolean shines = level >= com.divinis.enchanting.Enchanting.GLINT_FROM;
        com.divinis.enchanting.Enchanting.FOIL_LEVEL.get()[0] = shines ? level : 0;
        if (shines) cir.setReturnValue(true);
    }
}
