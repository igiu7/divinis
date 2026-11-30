package com.divinis.client.gui;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntPredicate;

import com.divinis.enchanting.Enchanting;
import com.divinis.net.EnchantPayloads;
import com.divinis.registry.ArcaneEnchantingTable;
import com.divinis.registry.ModStones;

import dev.ftb.mods.ftblibrary.icon.Color4I;
import dev.ftb.mods.ftblibrary.icon.Icon;
import dev.ftb.mods.ftblibrary.icon.ItemIcon;
import dev.ftb.mods.ftblibrary.ui.BaseScreen;
import dev.ftb.mods.ftblibrary.ui.Button;
import dev.ftb.mods.ftblibrary.ui.GuiHelper;
import dev.ftb.mods.ftblibrary.ui.Panel;
import dev.ftb.mods.ftblibrary.ui.PanelScrollBar;
import dev.ftb.mods.ftblibrary.ui.Theme;
import dev.ftb.mods.ftblibrary.ui.input.MouseButton;
import dev.ftb.mods.ftblibrary.util.TooltipList;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import com.divinis.platform.net.PacketDistributor;

/**
 * The Arcane Enchanting Table's screen (enchanting.Enchanting), in the frame of the modules: on the left the item slot
 * and the stone slot - each opens a list of what fits from the inventory, as the skill book does - and what a try will
 * do; on the right the altar, the item over a violet flame, the chance written over the Enchant button.
 * <p>
 * Enchanting plays out on the altar: the stone flies from its slot into the item, the flame climbs, a ring of runes
 * spins up round the item and it shakes, a flash - then the outcome: a burst of light and the new level, or the item
 * falling back, in red. The server rolls at once; the outcome is held back until the flash.
 */
public final class EnchantingScreen extends ModuleScreen {
    private static final int CARD_W = 172;
    private static final long FLY = 900, CLIMAX = 1750, FLASH = 220, SHOWN = 2600;

    private static EnchantingScreen open;

    private final BlockPos pos;
    private int itemSlot = -1, stoneSlot = -1;
    // the try playing out: when it started, the stone that flew, and (once the server answered) how it went
    private long startedAt;
    private ItemStack flying = ItemStack.EMPTY, before = ItemStack.EMPTY;
    private EnchantPayloads.Result result;
    private long revealedAt;
    private boolean revealed;

    public EnchantingScreen(BlockPos pos) {
        this.pos = pos;
        preferredWidth = 560;
        preferredHeight = 300;
    }

    /** The server's answer to a try. */
    public static void receive(EnchantPayloads.Result result) {
        if (open != null) open.result = result;
    }

    @Override
    public boolean onInit() {
        open = this;
        return super.onInit();
    }

    @Override
    public void onClosed() {
        super.onClosed();
        if (open == this) open = null;
    }

    @Override
    protected String moduleId() {
        return "enchanting";
    }

    @Override
    protected String title() {
        return "Arcane Enchanting";
    }

    @Override
    protected String subtitle() {
        return "Bind a stone's power into steel";
    }

    @Override
    protected Icon icon() {
        return ItemIcon.getItemIcon(ArcaneEnchantingTable.ITEM.get());
    }

    @Override
    protected String hint() {
        return "Up to +" + Enchanting.MAX + ". Each try burns one stone; a failure takes the item back 2 levels.";
    }

    // ------------------------------------------------------------------ what is picked

    private static ItemStack slot(int slot) {
        var player = Minecraft.getInstance().player;
        return player == null || slot < 0 || slot >= player.getInventory().getContainerSize() ? ItemStack.EMPTY : player.getInventory().getItem(slot);
    }

    /**
     * The picked item, while it is still there (and can be enchanted) - during a try, as it was before it: the server
     * changes it at once, and its name and level must not give the outcome away before the altar shows it.
     */
    private ItemStack item() {
        if (startedAt != 0 && !revealed && !before.isEmpty()) return before;
        ItemStack s = slot(itemSlot);
        return Enchanting.canEnchant(s) ? s : ItemStack.EMPTY;
    }

    /** From the click until the outcome has played out: no chance shown meanwhile. */
    private boolean outcomePlaying() {
        return startedAt != 0 && (!revealed || System.currentTimeMillis() - revealedAt < SHOWN);
    }

    private ItemStack stone() {
        ItemStack s = slot(stoneSlot);
        return ModStones.isStone(s.getItem()) ? s : ItemStack.EMPTY;
    }

    private boolean busy() {
        return startedAt != 0 && (!revealed || System.currentTimeMillis() - revealedAt < 600);
    }

    private boolean canEnchant() {
        return !busy() && !item().isEmpty() && !stone().isEmpty() && Enchanting.level(item()) < Enchanting.MAX;
    }

    private float chance() {
        ItemStack i = item(), s = stone();
        return i.isEmpty() || s.isEmpty() ? 0 : Enchanting.chance(ModStones.tier(s.getItem()), Enchanting.level(i) + 1);
    }

    private static Color4I chanceColor(float c) {
        return c >= 0.7F ? Ui.GREEN : c >= 0.35F ? Ui.GOLD : Ui.RED;
    }

    // ------------------------------------------------------------------ widgets

    private int stageX() {
        return bodyX() + CARD_W + 8;
    }

    private int stageW() {
        return bodyW() - CARD_W - 8;
    }

    @Override
    protected void addBody() {
        int x = bodyX() + 6, w = CARD_W - 12;
        FlameButton itemButton = new FlameButton(this, "ITEM", () -> item().isEmpty() ? "Choose an item" : item().getHoverName().getString(),
                () -> item().isEmpty() ? ItemIcon.getItemIcon(Items.IRON_SWORD) : ItemIcon.getItemIcon(item()), 0F, () -> {
                    if (!busy()) new Picker(this, "Weapons, armour and tools", "No weapons, armour or tools in your inventory",
                            i -> Enchanting.canEnchant(slot(i)), true).open();
                }).tooltip(list -> {
                    if (item().isEmpty()) list.add(Component.literal("The item to enchant").withStyle(ChatFormatting.BOLD));
                    else list.add(item().getHoverName());
                    list.add(Component.literal("Click to choose from what you carry").withStyle(ChatFormatting.YELLOW));
                });
        itemButton.setPosAndSize(x, bodyY() + 18, w, FlameButton.H);
        add(itemButton);
        FlameButton stoneButton = new FlameButton(this, "STONE", () -> stone().isEmpty() ? "Choose a stone"
                : stone().getHoverName().getString() + " x" + stone().getCount(),
                () -> stone().isEmpty() ? ItemIcon.getItemIcon(ModStones.ENCHANTING_STONE.get()) : ItemIcon.getItemIcon(stone()), 2F, () -> {
                    if (!busy()) new Picker(this, "Enchanting stones", "No enchanting stones in your inventory",
                            i -> ModStones.isStone(slot(i).getItem()), false).open();
                }).tooltip(list -> {
                    list.add(Component.literal(stone().isEmpty() ? "The enchanting stone" : stone().getHoverName().getString())
                            .withStyle(ChatFormatting.BOLD));
                    list.add(Component.literal("The better the stone, the better the chance").withStyle(ChatFormatting.GRAY));
                    list.add(Component.literal("Click to choose from what you carry").withStyle(ChatFormatting.YELLOW));
                });
        stoneButton.setPosAndSize(x, bodyY() + 18 + FlameButton.H + 22, w, FlameButton.H);
        add(stoneButton);

        EnchantButton enchant = new EnchantButton(this);
        enchant.tooltip = list -> {
                    if (item().isEmpty() || stone().isEmpty()) {
                        list.add(Component.literal("Put an item and a stone in first").withStyle(ChatFormatting.GRAY));
                        return;
                    }
                    int l = Enchanting.level(item());
                    list.add(Component.literal("Burns one " + stone().getHoverName().getString()).withStyle(ChatFormatting.GRAY));
                    list.add(Component.literal("Works: +" + l + " -> +" + (l + 1)).withStyle(ChatFormatting.GREEN));
                    list.add(Component.literal("Fails: +" + l + " -> +" + Enchanting.failed(l)).withStyle(ChatFormatting.RED));
                };
        enchant.setPosAndSize(stageX() + (stageW() - 150) / 2, bodyY() + bodyH() - 30, 150, 24);
        add(enchant);
    }

    private void enchant() {
        if (!canEnchant()) return;
        before = item().copy();
        startedAt = System.currentTimeMillis();
        flying = stone().copyWithCount(1);
        result = null;
        revealed = false;
        PacketDistributor.sendToServer(new EnchantPayloads.Enchant(pos, itemSlot, stoneSlot));
    }

    private static void sound(SoundEvent sound, float pitch, float volume) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch, volume));
    }

    // ------------------------------------------------------------------ drawing

    @Override
    protected void drawBody(GuiGraphics g, Theme theme, int x, int y, int w, int h) {
        GuiHelper.setupDrawing();
        long now = System.currentTimeMillis();
        // when the try reaches its height and the server has answered: the outcome
        if (startedAt != 0 && !revealed && result != null && now - startedAt >= CLIMAX) {
            revealed = true;
            revealedAt = now;
            if (result.success()) sound(SoundEvents.PLAYER_LEVELUP, 1.25F, 0.8F);
            else sound(SoundEvents.FIRE_EXTINGUISH, 0.7F, 0.9F);
        }

        // ---- the left card
        int cx = x + bodyX(), cy = y + bodyY();
        inset(g, cx, cy, CARD_W, bodyH());
        section(g, theme, "THE ITEM", cx + 6, cy + 6, CARD_W - 12);
        section(g, theme, "THE STONE", cx + 6, cy + 6 + FlameButton.H + 22, CARD_W - 12);
        int ty = cy + 18 + (FlameButton.H + 22) * 2 - 6;
        section(g, theme, "THE TRY", cx + 6, ty, CARD_W - 12);
        ty += 14;
        ItemStack item = item();
        if (item.isEmpty()) {
            Ui.text(g, theme, "Pick an item to enchant", cx + 8, ty, MUTED, false);
        } else {
            int l = Enchanting.level(item);
            Ui.text(g, theme, "Now:", cx + 8, ty, MUTED, false);
            Ui.text(g, theme, l == 0 ? "not enchanted" : "+" + l + "  (" + Enchanting.bonus(l) + ")", cx + 36, ty, VIOLET_LIGHT, false);
            if (l < Enchanting.MAX) {
                Ui.text(g, theme, "Works:", cx + 8, ty + 12, MUTED, false);
                Ui.text(g, theme, "+" + (l + 1), cx + 44, ty + 12, Ui.GREEN, false);
                Ui.text(g, theme, "Fails:", cx + 8, ty + 24, MUTED, false);
                Ui.text(g, theme, "+" + Enchanting.failed(l), cx + 44, ty + 24, Ui.RED, false);
            } else {
                Ui.text(g, theme, "At its highest: +" + Enchanting.MAX, cx + 8, ty + 12, Ui.GOLD, false);
            }
        }

        // ---- the stage: the altar
        int sx = x + stageX(), sy = cy, sw = stageW(), sh = bodyH();
        inset(g, sx, sy, sw, sh);
        float t = startedAt == 0 ? -1 : (now - startedAt) / 1000F;
        boolean playing = startedAt != 0 && !revealed;
        float climb = playing ? Mth.clamp((now - startedAt) / (float) CLIMAX, 0, 1) : 0;
        float shown = revealed ? Mth.clamp((now - revealedAt) / (float) SHOWN, 0, 1) : 1;
        float afterglow = revealed ? 1 - shown : 0;

        // the flame along the bottom, climbing as the try goes on
        // the fire under the altar: a low bed of flame at rest, a blaze while enchanting, dying down after
        float blaze = 0.18F + 0.04F * Anim.pulse(2400, 0F) + 0.8F * Anim.easeOut(climb) + 0.6F * afterglow * afterglow;
        Flame.tongues(g, sx + 2, sy + 2, sw - 4, sh - 4, Math.min(1F, blaze), 5F);

        int mx = sx + sw / 2, my = sy + sh / 2 - 18;
        // a ring of runes round the item, turning, faster and brighter as the try builds
        float spin = (now % 100000L) / 1000F * (0.4F + 6F * climb * climb);
        int ring = 34 + (int) (4 * Anim.pulse(3000, 0F));
        int runes = 12;
        for (int i = 0; i < runes; i++) {
            float a = spin + i * Mth.TWO_PI / runes;
            int rx = mx + (int) (Mth.cos(a) * ring), ry = my + (int) (Mth.sin(a) * ring * 0.55F);
            int al = (int) (90 + 140 * climb + 80 * afterglow);
            VIOLET_LIGHT.withAlpha(Math.min(255, al)).draw(g, rx - 1, ry - 1, 3, 3);
            VIOLET.withAlpha(Math.min(255, al / 2)).draw(g, rx - 2, ry, 5, 1);
        }
        for (int i = 0; i < 48; i++) { // the circle itself, faint
            float a = i * Mth.TWO_PI / 48;
            VIOLET.withAlpha((int) (40 + 60 * climb)).draw(g, mx + (int) (Mth.cos(a) * (ring + 8)), my + (int) (Mth.sin(a) * (ring + 8) * 0.55F), 1, 1);
        }

        // the item, floating, shaking as the try builds
        ItemStack shownItem = item.isEmpty() ? slot(itemSlot) : item;
        if (!shownItem.isEmpty()) {
            float bob = Mth.sin(now / 520F) * 2F;
            float shake = playing ? climb * climb * 2.5F : 0;
            float dx = shake * Mth.sin(now / 23F), dy = bob + shake * Mth.cos(now / 29F);
            int size = 32;
            round(g, mx - 22, my - 22, 44, 44, Color4I.rgba(0, 0, 0, 120));
            roundOutline(g, mx - 22, my - 22, 44, 44, VIOLET.withAlpha((int) (120 + 100 * climb)));
            g.pose().pushPose();
            g.pose().translate(dx, dy, 0);
            ItemIcon.getItemIcon(shownItem).draw(g, mx - size / 2, my - size / 2, size, size);
            g.pose().popPose();
        } else {
            roundOutline(g, mx - 22, my - 22, 44, 44, VIOLET.withAlpha(70));
            theme.drawString(g, "?", mx, my - 4, MUTED, Theme.CENTERED);
        }

        // the stone flying from its slot into the item, leaving a trail
        if (playing && !flying.isEmpty() && now - startedAt < FLY) {
            float k = Anim.easeOut((now - startedAt) / (float) FLY);
            int fx0 = x + bodyX() + 6 + 17, fy0 = y + bodyY() + 18 + FlameButton.H + 22 + FlameButton.H / 2;
            for (int i = 0; i < 10; i++) {
                float kk = Math.max(0, k - i * 0.03F);
                float px = Mth.lerp(kk, fx0, mx), py = Mth.lerp(kk, fy0, my) - Mth.sin(kk * Mth.PI) * 46;
                VIOLET_LIGHT.withAlpha(180 - i * 17).draw(g, (int) px - 1, (int) py - 1, 3, 3);
            }
            float px = Mth.lerp(k, fx0, mx), py = Mth.lerp(k, fy0, my) - Mth.sin(k * Mth.PI) * 46;
            int s = (int) (16 * (1 - 0.6F * k));
            ItemIcon.getItemIcon(flying).draw(g, (int) px - s / 2, (int) py - s / 2, s, s);
        }

        // the flash, and the outcome
        if (revealed) {
            long since = now - revealedAt;
            if (since < FLASH) {
                float f = 1 - since / (float) FLASH;
                Color4I.rgb(0xf0e4ff).withAlpha((int) (200 * f)).draw(g, sx + 1, sy + 1, sw - 2, sh - 2);
            }
            boolean ok = result.success();
            Color4I c = ok ? Color4I.rgb(0x7dffa8) : Ui.RED;
            if (ok) { // rays of light from the item
                for (int r = 0; r < 16; r++) {
                    float a = r * Mth.TWO_PI / 16 + now / 1800F;
                    for (int d = 26; d < 26 + 40 * Anim.easeOut(Math.min(1, since / 500F)); d += 3) {
                        int al = (int) (160 * (1 - shown) * (1 - (d - 26) / 40F));
                        if (al > 4) Color4I.rgb(0xe9dcff).withAlpha(al).draw(g, mx + (int) (Mth.cos(a) * d), my + (int) (Mth.sin(a) * d * 0.7F), 2, 2);
                    }
                }
            }
            float pop = Anim.easeOut(Math.min(1, since / 300F));
            String head = ok ? "ENCHANTED" : "THE ENCHANT FAILED";
            String sub = ok ? "+" + result.from() + "  ->  +" + result.to() : "+" + result.from() + "  ->  +" + result.to();
            int hy = my + 32 + (int) ((1 - pop) * 6);
            int alpha = (int) (255 * Math.min(1, (1 - shown) * 3));
            if (alpha > 8) {
                theme.drawString(g, Component.literal(head).withStyle(ChatFormatting.BOLD), mx, hy, c.withAlpha(alpha), Theme.CENTERED | Theme.SHADOW);
                theme.drawString(g, sub, mx, hy + 11, TEXT.withAlpha(alpha), Theme.CENTERED | Theme.SHADOW);
            }
        }

        // over the Enchant button: the chance
        int by = sy + sh - 30 - 13;
        if (outcomePlaying()) {
            // (nothing over the button until the outcome has played out)
        } else if (!item.isEmpty() && !stone().isEmpty() && Enchanting.level(item) < Enchanting.MAX) {
            float ch = chance();
            String text = "Chance: " + Math.round(ch * 100) + "%";
            theme.drawString(g, Component.literal(text).withStyle(ChatFormatting.BOLD), mx, by, chanceColor(ch), Theme.CENTERED | Theme.SHADOW);
        } else {
            theme.drawString(g, item.isEmpty() ? "Put an item on the altar" : stone().isEmpty() ? "Choose a stone to burn" : "", mx, by, MUTED,
                    Theme.CENTERED);
        }
    }

    // ------------------------------------------------------------------ the Enchant button

    /**
     * Enchant: a dark plate with a violet glow pulsing round it, ENCHANT in bold white with a dark violet outline (it
     * reads over the fire), a rune either side; under the mouse a flame flares up inside and a shine sweeps across.
     * While a try plays out, or when there is nothing to enchant, it dims and says why.
     */
    private final class EnchantButton extends Button {
        java.util.function.Consumer<TooltipList> tooltip = list -> {};
        private final Anim hover = new Anim();

        EnchantButton(Panel panel) {
            super(panel, Component.literal("Enchant"), Icon.empty());
        }

        private String label() {
            if (busy()) return "ENCHANTING...";
            if (!item().isEmpty() && Enchanting.level(item()) >= Enchanting.MAX) return "AT ITS HIGHEST";
            return "ENCHANT";
        }

        @Override
        public void draw(GuiGraphics g, Theme theme, int x, int y, int w, int h) {
            GuiHelper.setupDrawing();
            boolean on = canEnchant();
            float k = hover.toward(on && isMouseOver(), 10F), p = Anim.pulse(1800, 0F);
            Color4I glow = on ? VIOLET : MUTED;
            for (int i = 1; i <= 4; i++) roundOutline(g, x - i, y - i, w + i * 2, h + i * 2, glow.withAlpha((int) ((on ? 16 + 20 * p + 34 * k : 6) * (5 - i) / 4F)));
            round(g, x, y, w, h, Color4I.rgba(10, 4, 20, 235));
            if (on) Flame.tongues(g, x + 1, y + 1, w - 2, h - 2, 0.35F + 0.65F * k, 9F);
            if (on) { // a shine sweeping across
                float sweep = (System.currentTimeMillis() % 2600L) / 1100F;
                if (sweep < 1F) {
                    int sx = x + (int) ((w + 24) * sweep) - 12;
                    for (int i = 0; i < 10; i++) {
                        int px = sx + i;
                        if (px > x + 1 && px < x + w - 1) Color4I.WHITE.withAlpha((int) (34 * Mth.sin(i / 10F * Mth.PI))).draw(g, px, y + 1, 1, h - 2);
                    }
                }
            }
            roundOutline(g, x, y, w, h, on ? VIOLET_LIGHT.withAlpha((int) (170 + 50 * p + 35 * k)) : MUTED.withAlpha(90));
            Color4I.WHITE.withAlpha(on ? (int) (40 + 50 * k) : 12).draw(g, x + 3, y + 1, w - 6, 1);

            // the word: outlined in dark violet so it reads over the flame, lifting a little under the mouse
            Component word = Component.literal(label()).withStyle(ChatFormatting.BOLD);
            int tw = theme.getStringWidth(word), tx = x + (w - tw) / 2, ty = y + (h - 8) / 2 - (int) (1.5F * k);
            Color4I outline = Color4I.rgb(0x1a0833);
            for (int[] d : new int[][] {{-1, 0}, {1, 0}, {0, -1}, {0, 1}, {1, 1}}) theme.drawString(g, word, tx + d[0], ty + d[1], outline, 0);
            theme.drawString(g, word, tx, ty, on ? Color4I.WHITE : MUTED, 0);
            // a rune either side of it
            if (on) {
                Color4I rune = VIOLET_LIGHT.lerp(Color4I.WHITE, k).withAlpha((int) (170 + 85 * p));
                for (int side = -1; side <= 1; side += 2) {
                    int rx = side < 0 ? tx - 12 : tx + tw + 7, ry = y + h / 2;
                    rune.draw(g, rx + 2, ry - 3, 1, 7);
                    rune.draw(g, rx, ry - 1, 5, 1);
                    rune.draw(g, rx + 1, ry + 2, 1, 1);
                    rune.draw(g, rx + 3, ry + 2, 1, 1);
                }
            }
        }

        @Override
        public void onClicked(MouseButton button) {
            if (!canEnchant()) return;
            playClickSound();
            enchant();
        }

        @Override
        public void addMouseOverText(TooltipList list) {
            tooltip.accept(list);
        }
    }

    // ------------------------------------------------------------------ the lists of the inventory

    /** What fits a slot from the player's inventory (items or stones), one row each, as the skill books are listed. */
    private final class Picker extends GlassModal {
        private static final int W = 260, ROW = 28, MOST = 6, FLAME_H = 30;
        /** the rows shown at once: up to MOST, fewer when the screen is too low for them (the rest scroll) */
        private final int visible;
        private final List<Integer> slots = new ArrayList<>();
        private final String empty;
        private final boolean items;

        Picker(BaseScreen gui, String title, String empty, IntPredicate fits, boolean items) {
            super(gui, title, VIOLET, W, 0);
            this.empty = empty;
            this.items = items;
            var player = Minecraft.getInstance().player;
            if (player != null) {
                for (int i = 0; i < player.getInventory().getContainerSize(); i++) if (fits.test(i)) slots.add(i);
            }
            int room = getWindow().getGuiScaledHeight() - 16 - listY() - 8 - FLAME_H;
            visible = Mth.clamp(room / ROW, 2, MOST);
            setSize(W, listY() + listH() + 8 + FLAME_H);
        }

        private static int listY() {
            return TITLE_H + 8;
        }

        private int listH() {
            return Math.min(visible, Math.max(1, slots.size())) * ROW;
        }

        @Override
        public void addWidgets() {
            if (!slots.isEmpty()) {
                Panel list = new Panel(this) {
                    @Override
                    public void addWidgets() {
                        for (int i = 0; i < slots.size(); i++) {
                            Row row = new Row(this, slots.get(i));
                            row.setPosAndSize(0, i * ROW, width, ROW - 3);
                            add(row);
                        }
                    }

                    @Override
                    public void alignWidgets() {
                    }

                    @Override
                    public void drawBackground(GuiGraphics g, Theme theme, int x, int y, int w, int h) {
                    }
                };
                list.setOnlyRenderWidgetsInside(true);
                list.setOnlyInteractWithWidgetsInside(true);
                list.setScrollStep(ROW);
                list.setPosAndSize(10, listY(), W - 26, listH());
                add(list);
                if (slots.size() > visible) {
                    PanelScrollBar bar = scrollBar(this, list);
                    bar.setPosAndSize(W - 13, listY(), 3, listH());
                    add(bar);
                }
            }
            Pill cancel = new Pill(this, "Close", VIOLET_LIGHT, this::close);
            cancel.setPosAndSize((W - 90) / 2, height - FLAME_H + 7, 90, 16);
            add(cancel);
        }

        @Override
        public void drawBackground(GuiGraphics g, Theme theme, int x, int y, int w, int h) {
            super.drawBackground(g, theme, x, y, w, h);
            Flame.draw(g, x + 2, y + h - FLAME_H - 6, w - 4, FLAME_H + 4, 0.5F + 0.1F * Anim.pulse(2600, 1F), 3F);
            if (slots.isEmpty()) {
                inset(g, x + 10, y + listY(), w - 20, ROW - 3);
                theme.drawString(g, empty, x + w / 2, y + listY() + 9, MUTED, Theme.CENTERED);
            }
        }

        /** The mouse wheel scrolls the list (anywhere over the dialog). */
        @Override
        public boolean mouseScrolled(double scroll) {
            for (var w : getWidgets()) {
                if (w instanceof Panel list && !(w instanceof PanelScrollBar) && slots.size() > visible) {
                    list.setScrollY(Mth.clamp(list.getScrollY() - scroll * ROW, 0, Math.max(0, slots.size() * ROW - list.height)));
                    return true;
                }
            }
            return super.mouseScrolled(scroll);
        }

        /** One item (or stone) of the inventory: its icon, name, and what it would do. */
        private final class Row extends Button {
            final int slot;
            private final Anim hover = new Anim();

            Row(Panel panel, int slot) {
                super(panel, Component.empty(), Icon.empty());
                this.slot = slot;
            }

            private boolean chosen() {
                return slot == (items ? itemSlot : stoneSlot);
            }

            private boolean full() {
                return items && Enchanting.level(slot(slot)) >= Enchanting.MAX;
            }

            @Override
            public void draw(GuiGraphics g, Theme theme, int x, int y, int w, int h) {
                GuiHelper.setupDrawing();
                ItemStack stack = slot(slot);
                boolean in = chosen();
                float k = hover.toward(isMouseOver() && !in && !full(), 12F);
                round(g, x, y, w, h, in ? VIOLET.withAlpha(45) : Color4I.WHITE.withAlpha((int) (8 + 14 * k)));
                roundOutline(g, x, y, w, h, in ? VIOLET_LIGHT.withAlpha(190) : VIOLET.withAlpha((int) (45 + 170 * k)));
                if (k > 0.01F) VIOLET.withAlpha((int) (220 * k)).draw(g, x + 1, y + 3, 2, h - 6);
                int ix = x + 4 + (int) (3 * k), iy = y + (h - 20) / 2;
                round(g, ix, iy, 20, 20, Color4I.rgba(0, 0, 0, 150));
                roundOutline(g, ix, iy, 20, 20, VIOLET.withAlpha((int) (120 + 100 * k)));
                ItemIcon.getItemIcon(stack).draw(g, ix + 2, iy + 2, 16, 16);
                int tx = ix + 26;
                Ui.text(g, theme, Ui.fit(theme, stack.getHoverName().getString(), w - (tx - x) - 60), tx, y + 4, TEXT, true);
                String what;
                if (items) {
                    int l = Enchanting.level(stack);
                    what = l >= Enchanting.MAX ? "At its highest" : l == 0 ? "Not enchanted" : "Enchanted +" + l;
                } else {
                    ItemStack target = item();
                    String odds = target.isEmpty() || Enchanting.level(target) >= Enchanting.MAX ? ""
                            : " - " + Math.round(Enchanting.chance(ModStones.tier(stack.getItem()), Enchanting.level(target) + 1) * 100) + "% for +"
                                    + (Enchanting.level(target) + 1);
                    what = "x" + stack.getCount() + odds;
                }
                Ui.text(g, theme, Ui.fit(theme, what, w - (tx - x) - 6), tx, y + 14, MUTED, false);
                if (in) {
                    String tag = "CHOSEN";
                    int tw = theme.getStringWidth(tag) + 8;
                    round(g, x + w - tw - 5, y + (h - 12) / 2, tw, 12, VIOLET.withAlpha(110));
                    Ui.text(g, theme, tag, x + w - tw - 1, y + (h - 12) / 2 + 2, TEXT, false);
                }
            }

            @Override
            public void onClicked(MouseButton button) {
                if (chosen() || full()) return;
                playClickSound();
                if (items) itemSlot = slot;
                else stoneSlot = slot;
                close();
            }

            @Override
            public void addMouseOverText(TooltipList list) {
                ItemStack stack = slot(slot);
                list.add(stack.getHoverName());
                list.add(Component.literal(full() ? "Already at +" + Enchanting.MAX : chosen() ? "On the altar" : "Click: put it on the altar")
                        .withStyle(ChatFormatting.YELLOW));
            }
        }
    }
}
