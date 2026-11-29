package com.divinis.client;

import com.divinis.Divinis;
import com.divinis.enchanting.Enchanting;
import com.divinis.registry.ModStones;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import com.divinis.platform.Dist;
import com.divinis.platform.bus.SubscribeEvent;
import com.divinis.platform.bus.EventBusSubscriber;
import com.divinis.platform.event.ItemTooltipEvent;

/**
 * Tooltips of enchanting (enchanting.Enchanting): an enchanted item says what its level gives (under its name; its
 * attributes and durability already show the better numbers); an enchanting stone lists its chance for each level.
 */
@EventBusSubscriber(modid = Divinis.MODID, value = Dist.CLIENT)
public final class EnchantTooltip {
    private EnchantTooltip() {}

    @SubscribeEvent
    public static void onTooltip(ItemTooltipEvent event) {
        var stack = event.getItemStack();
        var lines = event.getToolTip();
        if (lines.isEmpty()) return;
        int level = Enchanting.level(stack);
        if (level > 0) {
            lines.add(1, Component.literal("Enchanted +" + level + ": " + Enchanting.bonus(level)).withStyle(s -> s.withColor(0xC8A6FF)));
        }
        int tier = ModStones.tier(stack.getItem());
        if (tier >= 0) {
            int at = 1;
            lines.add(at++, Component.literal("Enchants weapons, armour and tools at the").withStyle(ChatFormatting.GRAY));
            lines.add(at++, Component.literal("Arcane Enchanting Table. Chance for each level:").withStyle(ChatFormatting.GRAY));
            for (String l : Enchanting.chanceLines(tier)) lines.add(at++, Component.literal("  " + l).withStyle(s -> s.withColor(0xC8A6FF)));
            lines.add(at, Component.literal("On a failure the item falls back 2 levels").withStyle(ChatFormatting.DARK_GRAY));
        }
    }
}
