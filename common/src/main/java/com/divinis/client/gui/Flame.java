package com.divinis.client.gui;

import dev.ftb.mods.ftblibrary.icon.Color4I;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;

/** An animated violet flame rising from the bottom of a rectangle, with embers drifting up out of it. */
final class Flame {
    private static final Color4I OUTER = Color4I.rgb(0x5a1fb0);
    private static final Color4I MID = Color4I.rgb(0x9b5cff);
    private static final Color4I CORE = Color4I.rgb(0xe9dcff);

    private Flame() {}

    /** The flame filling up to `height` (0..1) of the rectangle; `seed` keeps two flames from moving alike. */
    static void draw(GuiGraphics g, int x, int y, int w, int h, float height, float seed) {
        float t = System.currentTimeMillis() / 1000F + seed * 17F;
        int bottom = y + h;
        for (int i = 0; i < w; i += 2) {
            float u = (i + 1F) / w;
            float edge = Mth.sin(u * Mth.PI); // lower at the sides
            float n = 0.55F + 0.22F * Mth.sin(t * 3.1F + i * 0.45F + seed) + 0.15F * Mth.sin(t * 5.7F - i * 0.9F)
                    + 0.08F * Mth.sin(t * 9.3F + i * 1.7F);
            int fh = (int) (h * height * n * (0.35F + 0.65F * edge));
            if (fh <= 0) continue;
            int cw = Math.min(2, w - i);
            OUTER.withAlpha(110).draw(g, x + i, bottom - fh, cw, fh);
            int mh = (int) (fh * 0.62F);
            if (mh > 0) MID.withAlpha(150).draw(g, x + i, bottom - mh, cw, mh);
            int ch = (int) (fh * 0.28F);
            if (ch > 0) CORE.withAlpha(150).draw(g, x + i, bottom - ch, cw, ch);
        }
        // embers
        for (int k = 0; k < Math.max(4, w / 10); k++) {
            float speed = 0.35F + hash(k, 1) * 0.5F;
            float phase = (t * speed + hash(k, 2)) % 1F;
            int ex = x + (int) (hash(k, 3) * (w - 2) + Mth.sin(t * 2F + k) * 3F);
            int ey = bottom - 2 - (int) (phase * h * (0.6F + 0.4F * height));
            if (ex < x || ex > x + w - 2 || ey < y) continue;
            Color4I c = hash(k, 4) < 0.4F ? CORE : MID;
            c.withAlpha((int) (230 * (1F - phase))).draw(g, ex, ey, hash(k, 5) < 0.3F ? 2 : 1, hash(k, 5) < 0.3F ? 2 : 1);
        }
    }

    /**
     * A real fire: tongues of violet flame standing on the bottom of the rectangle, each a teardrop that sways and
     * flickers on its own, its tip licking off to the side - deep violet outside, violet within, a pale heart - and
     * embers rising from them. size (0..1) is how tall they stand: a low bed of fire to a blaze filling the rectangle.
     */
    static void tongues(GuiGraphics g, int x, int y, int w, int h, float size, float seed) {
        float t = System.currentTimeMillis() / 1000F + seed * 17F;
        int bottom = y + h;
        int count = Math.max(5, w / 16);
        // the layers: how much of the tongue each fills (height, width), its colour
        float[][] layers = {{1F, 1F}, {0.72F, 0.66F}, {0.42F, 0.34F}};
        Color4I[] colours = {OUTER.withAlpha(150), MID.withAlpha(185), CORE.withAlpha(215)};
        for (int layer = 0; layer < 3; layer++) {
            for (int i = 0; i < count; i++) {
                float u = (i + 0.5F) / count;
                float edge = 0.45F + 0.55F * Mth.sin(u * Mth.PI); // taller in the middle
                float flicker = 0.78F + 0.14F * Mth.sin(t * (4.1F + hash(i, 7) * 2F) + i * 1.9F) + 0.08F * Mth.sin(t * 9.7F + i * 3.3F);
                float th = h * size * edge * flicker * (0.75F + 0.35F * hash(i, 8)) * layers[layer][0];
                float tw = (w / (float) count) * (1.6F + 0.5F * hash(i, 9)) * layers[layer][1];
                if (th < 2) continue;
                float base = x + u * w + (hash(i, 10) - 0.5F) * w / count * 0.6F;
                float sway = t * (2.2F + hash(i, 11)) + i * 2.3F;
                for (int row = 0; row < (int) th; row++) {
                    float p = row / th; // 0 at the bottom, 1 at the tip
                    // a teardrop: round at the bottom, drawn to a point at the top
                    float half = tw * 0.5F * (p < 0.25F ? Mth.sqrt(p / 0.25F) * 0.85F + 0.15F : (float) Math.pow(1 - (p - 0.25F) / 0.75F, 1.3));
                    if (half < 0.5F) continue;
                    float cx = base + Mth.sin(sway + p * 3.2F) * p * p * tw * 0.7F; // the tip licks off to the side
                    int left = Math.round(cx - half), right = Math.round(cx + half);
                    left = Math.max(left, x);
                    right = Math.min(right, x + w);
                    if (right > left) colours[layer].draw(g, left, bottom - row - 1, right - left, 1);
                }
            }
        }
        // embers, more as it grows
        int embers = (int) (6 + 22 * size);
        for (int k = 0; k < embers; k++) {
            float speed = 0.35F + hash(k, 1) * 0.6F;
            float phase = (t * speed + hash(k, 2)) % 1F;
            int ex = x + (int) (hash(k, 3) * (w - 2) + Mth.sin(t * 2F + k) * 4F);
            int ey = bottom - 2 - (int) (phase * h * (0.3F + 0.8F * size));
            if (ex < x || ex > x + w - 2 || ey < y) continue;
            Color4I c = hash(k, 4) < 0.4F ? CORE : MID;
            boolean big = hash(k, 5) < 0.3F;
            c.withAlpha((int) (230 * (1F - phase))).draw(g, ex, ey, big ? 2 : 1, big ? 2 : 1);
        }
    }

    private static float hash(int i, int k) {
        int n = i * 374761393 + k * 668265263;
        n = (n ^ (n >>> 13)) * 1274126177;
        return ((n ^ (n >>> 16)) & 0xFFFF) / 65535F;
    }
}
