package com.divinis.enchanting;

import java.util.ArrayList;
import java.util.List;

import com.divinis.Divinis;
import com.divinis.net.EnchantPayloads;
import com.divinis.registry.ArcaneEnchantingTable;
import com.divinis.registry.ModStones;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.DiggerItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.minecraft.world.item.ShieldItem;
import net.minecraft.world.item.TridentItem;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.phys.Vec3;
import com.divinis.platform.net.PacketDistributor;

/**
 * Enchanting at the Arcane Enchanting Table (registry.ArcaneEnchantingTable; the screen: client.gui.EnchantingScreen).
 * A weapon, a piece of armour or a tool goes up one level at a time, +1 to +{@value #MAX}, burning one enchanting stone
 * (registry.ModStones) each try. Whether it takes is a roll: the chance falls with the level aimed for, and the better
 * the stone the better the chance (see {@link #chance}). If it fails the item falls back two levels (never below +0).
 * <p>
 * The level is kept in the item's custom data ({@value #KEY}). Each level makes the item a little better in everything:
 * {@value #PER_LEVEL_PERCENT}% more of each of its attributes (damage, armour, toughness...; attack speed a little
 * faster), {@value #DURABILITY_PERCENT}% more durability, and for tools {@value #PER_LEVEL_PERCENT}% faster mining - all
 * worked out again from the item's own values whenever the level changes, so the tooltip shows the better numbers. The
 * name shows the level ("+3": mixin.ItemStackMixin), and from +{@value #GLINT_FROM} the item shines: blue, gold from
 * +8, red at +10 (client.Glints).
 */
public final class Enchanting {
    public static final int MAX = 10;
    public static final String KEY = "divinis_enchant";
    /** from this level an item shines: blue, gold from +8, red at +10 (client.Glints) */
    public static final int GLINT_FROM = 6;
    /**
     * the level of the item last asked whether it shines (mixin.ItemStackMixin), on this thread: the renderer asks just
     * before it draws the glint, so its colour can follow the item (client.Glints)
     */
    public static final ThreadLocal<int[]> FOIL_LEVEL = ThreadLocal.withInitial(() -> new int[1]);
    static final int PER_LEVEL_PERCENT = 4, DURABILITY_PERCENT = 5;
    private static final float PER_LEVEL = PER_LEVEL_PERCENT / 100F, DURABILITY = DURABILITY_PERCENT / 100F;
    private static final double ATTACK_SPEED_PER_LEVEL = 0.025;
    private static final ResourceLocation MINING = ResourceLocation.fromNamespaceAndPath(Divinis.MODID, "enchant_mining");
    private static final double REACH = 6; // blocks from the table

    // per stone tier (ModStones.tier): the chance for +1, and how much of it is left for each level beyond
    private static final float[] FIRST = {0.85F, 0.95F, 1.0F};
    private static final float[] KEEP = {0.78F, 0.83F, 0.88F};

    private Enchanting() {}

    /** The item's enchant level, 0 when it has none. */
    public static int level(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data == null ? 0 : data.getUnsafe().getInt(KEY); // (read only: no copy, it is asked for on every name shown)
    }

    /** Weapons, armour and tools: what can be enchanted here. */
    public static boolean canEnchant(ItemStack stack) {
        if (stack.isEmpty() || !stack.isDamageableItem() || stack.getCount() != 1) return false;
        Item item = stack.getItem();
        return item instanceof ArmorItem || item instanceof DiggerItem || item instanceof ProjectileWeaponItem || item instanceof ShieldItem
                || item instanceof TridentItem || !base(stack).modifiers().isEmpty();
    }

    /** The chance (0..1) that a stone of this tier takes an item up to the given level. */
    public static float chance(int tier, int target) {
        if (target < 1 || target > MAX || tier < 0) return 0;
        tier = Math.min(tier, FIRST.length - 1);
        return FIRST[tier] * (float) Math.pow(KEEP[tier], target - 1);
    }

    /** The level an item falls back to when enchanting it fails. */
    public static int failed(int level) {
        return Math.max(0, level - 2);
    }

    /** The item's own attributes, as it comes (not as enchanting made them). */
    private static ItemAttributeModifiers base(ItemStack stack) {
        ItemAttributeModifiers own = stack.getItem().components().getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
        return own.modifiers().isEmpty() ? stack.getItem().getDefaultAttributeModifiers() : own;
    }

    /** Sets the item's level and works its attributes and durability out again from its own. */
    public static void setLevel(ItemStack stack, int level) {
        level = Math.max(0, Math.min(MAX, level));
        CompoundTag tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        if (level == 0) tag.remove(KEY);
        else tag.putInt(KEY, level);
        if (tag.isEmpty()) stack.remove(DataComponents.CUSTOM_DATA);
        else stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));

        Item item = stack.getItem();
        if (level == 0) { // back to the item's own (a removal would take away what its prototype has)
            ItemAttributeModifiers own = item.components().get(DataComponents.ATTRIBUTE_MODIFIERS);
            if (own != null) stack.set(DataComponents.ATTRIBUTE_MODIFIERS, own);
            else stack.remove(DataComponents.ATTRIBUTE_MODIFIERS);
            Integer durability = item.components().get(DataComponents.MAX_DAMAGE);
            if (durability != null) stack.set(DataComponents.MAX_DAMAGE, durability);
            return;
        }
        ItemAttributeModifiers.Builder out = ItemAttributeModifiers.builder();
        for (ItemAttributeModifiers.Entry e : base(stack).modifiers()) {
            AttributeModifier m = e.modifier();
            double amount = m.amount();
            if (e.attribute().is(Attributes.ATTACK_SPEED)) amount += ATTACK_SPEED_PER_LEVEL * level; // (negative: faster is less)
            else if (amount > 0) amount *= 1 + PER_LEVEL * level;
            out.add(e.attribute(), new AttributeModifier(m.id(), amount, m.operation()), e.slot());
        }
        if (item instanceof DiggerItem) {
            out.add(Attributes.BLOCK_BREAK_SPEED, new AttributeModifier(MINING, PER_LEVEL * level, AttributeModifier.Operation.ADD_MULTIPLIED_BASE),
                    EquipmentSlotGroup.MAINHAND);
        }
        stack.set(DataComponents.ATTRIBUTE_MODIFIERS, out.build());
        Integer durability = item.components().get(DataComponents.MAX_DAMAGE);
        if (durability != null) stack.set(DataComponents.MAX_DAMAGE, Math.round(durability * (1 + DURABILITY * level)));
    }

    /** What a level gives, for the tooltip: "+12% stats, +15% durability". */
    public static String bonus(int level) {
        return "+" + PER_LEVEL_PERCENT * level + "% stats, +" + DURABILITY_PERCENT * level + "% durability";
    }

    /** The player's try (net.EnchantPayloads.Enchant): the item and the stone from their inventory slots. */
    public static void enchant(ServerPlayer player, BlockPos pos, int itemSlot, int stoneSlot) {
        ServerLevel level = player.serverLevel();
        if (!level.getBlockState(pos).is(ArcaneEnchantingTable.BLOCK.get()) || player.distanceToSqr(Vec3.atCenterOf(pos)) > REACH * REACH) return;
        var inv = player.getInventory();
        if (itemSlot < 0 || itemSlot >= inv.getContainerSize() || stoneSlot < 0 || stoneSlot >= inv.getContainerSize() || itemSlot == stoneSlot) return;
        ItemStack item = inv.getItem(itemSlot), stone = inv.getItem(stoneSlot);
        int tier = ModStones.tier(stone.getItem());
        if (!canEnchant(item) || tier < 0) return;
        int from = level(item);
        if (from >= MAX) return;
        boolean success = player.getRandom().nextFloat() < chance(tier, from + 1);
        int to = success ? from + 1 : failed(from);
        stone.shrink(1);
        setLevel(item, to);
        inv.setChanged();

        // the table flares up: violet fire and sparks round the book
        Vec3 c = Vec3.atCenterOf(pos).add(0, 0.6, 0);
        level.sendParticles(ParticleTypes.WITCH, c.x, c.y, c.z, 30, 0.45, 0.35, 0.45, 0.05);
        level.sendParticles(ParticleTypes.PORTAL, c.x, c.y + 0.3, c.z, 50, 0.5, 0.4, 0.5, 0.6);
        level.sendParticles(new DustParticleOptions(new org.joml.Vector3f(0.62F, 0.3F, 1F), 1.4F), c.x, c.y, c.z, 24, 0.5, 0.3, 0.5, 0.02);
        level.playSound(null, pos, SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.BLOCKS, 1F, 0.8F + player.getRandom().nextFloat() * 0.2F);
        PacketDistributor.sendToPlayer(player, new EnchantPayloads.Result(success, from, to, itemSlot));
    }

    /** The stone's chances for each level, for its tooltip: "+1 85%  +2 66%" two to a line. */
    public static List<String> chanceLines(int tier) {
        List<String> lines = new ArrayList<>();
        for (int l = 1; l <= MAX; l += 2) {
            lines.add(String.format("+%d: %d%%    +%d: %d%%", l, Math.round(chance(tier, l) * 100), l + 1, Math.round(chance(tier, l + 1) * 100)));
        }
        return lines;
    }
}
