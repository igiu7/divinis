package com.divinis.registry;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import com.divinis.platform.registry.DeferredItem;

/**
 * The enchanting stones, three tiers: the Enchanting Stone, the Clear Enchanting Stone and the Astral Enchanting Stone
 * (it shines as an enchanted item does). 2D items (tools/build_enchanting_stones.py), solid in the inventory and
 * see-through when held (client.EnchantingStones). Burnt at the Arcane Enchanting Table, one a try
 * (enchanting.Enchanting: their chances are in their tooltips, client.EnchantTooltip); they join ModBlocks' item
 * register (and so the Divinis tab).
 */
public final class ModStones {
    private ModStones() {}

    public static final DeferredItem<Item> ENCHANTING_STONE = stone("enchanting_stone", Rarity.UNCOMMON, ItemRarity.UNCOMMON, false);
    public static final DeferredItem<Item> CLEAR_ENCHANTING_STONE = stone("clear_enchanting_stone", Rarity.RARE, ItemRarity.RARE, false);
    public static final DeferredItem<Item> ASTRAL_ENCHANTING_STONE = stone("astral_enchanting_stone", Rarity.EPIC, ItemRarity.EPIC, true);

    private static DeferredItem<Item> stone(String name, Rarity rarity, ItemRarity tier, boolean shining) {
        DeferredItem<Item> item = ModBlocks.ITEMS.register(name, () -> new Item(new Item.Properties().rarity(rarity)) {
            @Override
            public boolean isFoil(ItemStack stack) {
                return shining || super.isFoil(stack);
            }
        });
        ItemRarity.assign(item, tier);
        return item;
    }

    /** Whether the item is one of the stones. */
    public static boolean isStone(Item item) {
        return tier(item) >= 0;
    }

    /** The stone's tier (0 Enchanting, 1 Clear, 2 Astral: the better, the better its chances), -1 for any other item. */
    public static int tier(Item item) {
        return item == ENCHANTING_STONE.get() ? 0 : item == CLEAR_ENCHANTING_STONE.get() ? 1 : item == ASTRAL_ENCHANTING_STONE.get() ? 2 : -1;
    }

    /** Loads the class, so the stones are in the register before it is registered. */
    public static void init() {}
}
