package com.divinis.client;

import static com.divinis.client.WingRig.*;

/**
 * The flame wings' poses (WingRig's channels), each a target WingAnim blends towards and lets its springs follow: folded on
 * the back, standing (idle), each moment of a wingbeat, gliding, diving. Plain maths, nothing of the game.
 */
final class WingPoses {
    private WingPoses() {}

    static final float DOWN = 0.6F; // the downstroke's share of a wingbeat

    /** Folded tight on the back, the tips down and back: the start of putting them out, the end of putting them away. */
    static void stowed(float[] p) {
        set(p, 30, -35, 80, 125, -20, 0, 0, 0, 0, 0.15F);
    }

    /** Standing: raised up behind the back, the long ones at the top pointing up, still for now (t: unused). */
    static void idle(float[] p, float t) {
        set(p, 76, -14, 84, 8, 6, 1, 0.05F, -0.05F, 0.15F, 0);
        p[UPRIGHT] = 1;
        p[GLOW] = 0.15F;
    }

    /** the downstroke's push at u (0 .. 1 of a beat): 0 outside it */
    static float down(float u) {
        u = u - (float) Math.floor(u);
        return u < DOWN ? (float) Math.sin(Math.PI * u / DOWN) : 0;
    }

    /** the upstroke's pull at u: 0 outside it */
    static float up(float u) {
        u = u - (float) Math.floor(u);
        return u < DOWN ? 0 : (float) Math.sin(Math.PI * (u - DOWN) / (1 - DOWN));
    }

    /** where the wing is in its beat at u: 1 at the top, -1 at the bottom (down over DOWN of the beat, quicker back up) */
    static float stroke(float u) {
        u = u - (float) Math.floor(u);
        return u < DOWN ? (float) Math.cos(Math.PI * u / DOWN) : -(float) Math.cos(Math.PI * (u - DOWN) / (1 - DOWN));
    }

    /**
     * A moment of a wingbeat: u the shoulder's place in the beat (the elbow and the hand come after it - a wave out to
     * the tips), amp how deep, sweep and pitch how far forward and how tilted (hovering and braking: forward, upright).
     */
    static void flap(float[] p, float u, float amp, float sweep, float pitch) {
        float uElbow = u - 0.06F, uHand = u - 0.12F;
        float s = stroke(u), dn = down(u), upE = up(uElbow), upH = up(uHand);
        p[LIFT] = 10 + 50 * amp * s;
        p[SWEEP] = sweep + 14 * amp * dn - 8 * up(u);
        p[TWIST] = pitch - 6 * dn + 22 * up(u);
        p[ELBOW] = 6 + 44 * amp * upE;
        p[WRIST] = 4 + 62 * amp * upH;
        p[FAN] = 1 - 0.3F * upH;
        p[GAP] = upH;
        p[BEND] = 0; // from the shoulder's speed (WingAnim)
        p[TRAIL] = 0.2F + 0.45F * upH;
        p[FLUTTER] = 0.3F;
        p[GLOW] = 0.25F + 0.75F * down(u - 0.05F) * amp;
        p[FLAME] = 1;
        p[GROW] = 1;
        p[UPRIGHT] = 0;
    }

    /** Gliding: spread full, still; only the tips shake in the wind, the strands drawn back into streaks. */
    static void glide(float[] p) {
        set(p, 6, -2, 4, 3, 2, 1, 0.08F, 0.15F, 0.9F, 0.9F);
        p[GLOW] = 0.35F;
    }

    /** Diving: half folded, swept back into an arrow. */
    static void dive(float[] p) {
        set(p, 18, -62, 2, 38, 26, 0.35F, 0, 0.2F, 1, 0.8F);
        p[GLOW] = 0.55F;
    }

    /**
     * The one full beat at the end of putting them out (k 0 .. 1): up high, then hard down, spread full - added to the
     * pose, weighted by w.
     */
    static void flourish(float[] p, float k, float w) {
        float rise = (float) Math.sin(Math.PI * Math.min(1, k / 0.35F));
        float strike = k < 0.35F ? 0 : (float) Math.sin(Math.PI * (k - 0.35F) / 0.65F);
        p[LIFT] += w * (40 * rise - 55 * strike);
        p[SWEEP] += w * 12 * strike;
        p[ELBOW] -= w * p[ELBOW] * Math.max(rise, strike);
        p[WRIST] -= w * p[WRIST] * Math.max(rise, strike);
        p[FAN] += w * (1 - p[FAN]) * Math.max(rise, strike);
        p[GLOW] += w * strike;
    }

    /**
     * Between folded and out (d 0 .. 1), in stages as a bird does it - put away, the same backwards: the arm lifts away
     * from the body first, then the elbow and the wrist straighten, last the long strands fan out. They grow out of the
     * back at the very start, and the flame runs out along them from the root.
     */
    static void deploy(float[] out, float[] live, float[] stowed, float d) {
        float arm = easeOut(clamp01(d / 0.5F)), elbow = easeOut(clamp01((d - 0.22F) / 0.45F)), wrist = easeOut(clamp01((d - 0.34F) / 0.45F));
        float strands = easeOut(clamp01((d - 0.52F) / 0.4F));
        for (int c : new int[] {LIFT, SWEEP, TWIST}) out[c] = lerp(arm, stowed[c], live[c]);
        out[ELBOW] = lerp(elbow, stowed[ELBOW], live[ELBOW]);
        out[WRIST] = lerp(wrist, stowed[WRIST], live[WRIST]);
        for (int c : new int[] {FAN, GAP, BEND, TRAIL, FLUTTER}) out[c] = lerp(strands, stowed[c], live[c]);
        out[GLOW] = live[GLOW] * strands;
        out[FLAME] = clamp01((d - 0.08F) / 0.72F);
        out[GROW] = easeOut(clamp01(d / 0.22F));
        out[UPRIGHT] = live[UPRIGHT];
    }

    /** quick to start, soft to stop */
    static float easeOut(float x) {
        float k = 1 - x;
        return 1 - k * k * k;
    }

    private static void set(float[] p, float lift, float sweep, float twist, float elbow, float wrist, float fan, float gap, float bend,
            float trail, float flutter) {
        p[LIFT] = lift;
        p[SWEEP] = sweep;
        p[TWIST] = twist;
        p[ELBOW] = elbow;
        p[WRIST] = wrist;
        p[FAN] = fan;
        p[GAP] = gap;
        p[BEND] = bend;
        p[TRAIL] = trail;
        p[FLUTTER] = flutter;
        p[FLAME] = 1;
        p[GROW] = 1;
        p[UPRIGHT] = 0;
    }
}
