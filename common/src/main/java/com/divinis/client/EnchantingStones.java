package com.divinis.client;

import com.divinis.Divinis;
import com.divinis.registry.ModStones;

import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/**
 * The enchanting stones (registry.ModStones) see-through in the hand: held (first or third person), a stone is drawn
 * with its "_held" model (models/item/<stone>_held.json: the same stone, its body clear, translucent); anywhere else -
 * the inventory, the ground, an item frame - with its own, solid one (mixin.ItemRendererMixin).
 */
public final class EnchantingStones {
    private EnchantingStones() {}

    public static final ResourceLocation ENCHANTING = held("enchanting_stone");
    public static final ResourceLocation CLEAR = held("clear_enchanting_stone");
    public static final ResourceLocation ASTRAL = held("astral_enchanting_stone");

    private static ResourceLocation held(String stone) {
        return ResourceLocation.fromNamespaceAndPath(Divinis.MODID, "item/" + stone + "_held");
    }

    /** The model to draw the stack with: the held one for a stone in a hand, else the one it has. */
    public static BakedModel model(ItemStack stack, ItemDisplayContext context, BakedModel model) {
        if (stack.isEmpty() || !context.firstPerson() && context != ItemDisplayContext.THIRD_PERSON_LEFT_HAND
                && context != ItemDisplayContext.THIRD_PERSON_RIGHT_HAND || !ModStones.isStone(stack.getItem())) {
            return model;
        }
        ResourceLocation id = stack.is(ModStones.ENCHANTING_STONE.get()) ? ENCHANTING
                : stack.is(ModStones.CLEAR_ENCHANTING_STONE.get()) ? CLEAR : ASTRAL;
        BakedModel held = com.divinis.platform.client.ClientServices.extraModel(id);
        return held != null ? held : model;
    }
}
