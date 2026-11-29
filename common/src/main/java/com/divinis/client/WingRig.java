package com.divinis.client;

import org.joml.Matrix3f;
import org.joml.Vector3f;

/**
 * The flame wings' shape: from a pose (WingAnim's channels) the bones of one wing and the one surface stretched over
 * them, in the wing's own space - x out from the spine, y up, z back - from its root on the back (WingsLayer puts it
 * on the body, mirrored for the right wing, and paints the whole wing on it in one picture). Plain maths, nothing of
 * the game.
 * - the bones make the wing's upper edge: upper arm (the shoulder turns it: lift, sweep, twist), forearm (folded back at
 *   the elbow), hand (folded back at the wrist);
 * - from them RAYS run the way the feathers lie, fanning out from the root (down by the back, straight out at the tip),
 *   in the shape of a bird's wing: short by the back (the wing narrows to a point there), deepest in the middle, the
 *   long ones out at the tip pointing out; each a line of SEGMENTS pieces. Side by side they make one mesh: the picture's
 *   left edge (u 0) at the root, its right edge at the tip, its top (v 0) along the bones, its bottom at the rays' ends;
 * - FAN spreads them from folded along the bones to open; UPRIGHT turns the fan from a wing spread to fly (running
 *   back by the body, the longest out at the tip in a point, swept a little back) to one standing up behind the back
 *   (a small lobe below the root, wide out to the side, the long ones at the top pointing up); BEND curls them under the air, TRAIL pulls them back, they
 *   droop a little under their own weight, FLUTTER runs one wave along them all (the wing moves as one);
 * - FLAME lights them from the root out (each ray burning out to its length as the front passes its place on the
 *   wing), GROW scales the whole wing (it grows out of the back).
 */
public final class WingRig {
    // the pose's channels (angles in degrees)
    public static final int LIFT = 0, SWEEP = 1, TWIST = 2, ELBOW = 3, WRIST = 4, FAN = 5, GAP = 6, BEND = 7, TRAIL = 8,
            FLUTTER = 9, FLAME = 10, GLOW = 11, GROW = 12, UPRIGHT = 13, CHANNELS = 14;

    /** how much bigger than a small wing: its bones (blocks: the lengths below), and its rays' lengths */
    public static final float SIZE = 2.9F, REACH = 3.8F;
    static final float HUMERUS = 0.28F, FOREARM = 0.40F, HAND = 0.34F;
    private static final float BONES = HUMERUS + FOREARM + HAND;

    public static final int RAYS = 25, SEGMENTS = 10;

    // per ray: its bone (0 upper arm, 1 forearm, 2 hand), where on it, along the wing (0 root .. 1 tip), its angle back
    // from the bone folded and open, its length (of REACH)
    private static final int[] BONE = new int[RAYS];
    private static final float[] AT = new float[RAYS], ALONG = new float[RAYS], CLOSED = new float[RAYS], OPEN = new float[RAYS],
            LENGTH = new float[RAYS], UPRIGHT_OPEN = new float[RAYS], UPRIGHT_LENGTH = new float[RAYS];

    static {
        for (int r = 0; r < RAYS; r++) {
            float p = r / (float) (RAYS - 1);
            float along = p * BONES * 0.999F;
            int bone = along < HUMERUS ? 0 : along < HUMERUS + FOREARM ? 1 : 2;
            BONE[r] = bone;
            AT[r] = bone == 0 ? along / HUMERUS : bone == 1 ? (along - HUMERUS) / FOREARM : (along - HUMERUS - FOREARM) / HAND;
            ALONG[r] = p;
            // spread to fly, a bird's wing: by the body the rays run back, out at the tip they lie almost along the bone,
            // swept a little back - the longest, so the wing ends in a point
            OPEN[r] = lerp((float) Math.pow(p, 1.1), 105, 8);
            // standing, the wing upright: from the bone (its inner edge, going up) a small lobe down and out below the
            // root, the middle out to the side, the long ones at the top pointing up
            UPRIGHT_OPEN[r] = lerp((float) Math.pow(p, 1.1), 135, 6);
            UPRIGHT_LENGTH[r] = 0.3F + 0.45F * (float) Math.pow(p, 0.9) + 0.6F * (float) Math.pow(smooth(clamp01((p - 0.62F) / 0.38F)), 1.6); // (the last ones longest: a point at the top)
            // folded, they lie along the bones: out along the hand, back towards the body along the arm (no jump between)
            CLOSED[r] = lerp(smooth(clamp01((p - 0.5F) / 0.3F)), 165, 8);
            LENGTH[r] = 0.22F + 0.45F * (float) Math.pow(p, 0.9) + 0.55F * (float) Math.pow(smooth(clamp01((p - 0.62F) / 0.38F)), 1.6);
        }
    }

    /** where a ray sits on the wing, 0 at the root to 1 out at the tip (the flame lights it when it gets there) */
    public static float span(int ray) {
        return Math.min(1, (ALONG[ray] * BONES * SIZE + LENGTH[ray] * REACH * 0.5F) / (BONES * SIZE + 0.5F * REACH));
    }

    /** a ray out towards the wing's tip (sparks come off their ends), r 0 .. 1 picking which */
    public static int outer(float r) {
        return Math.min(RAYS - 1, (int) (RAYS * (0.55F + 0.45F * r)));
    }

    /** any ray, r 0 .. 1 picking which (where a feather comes loose) */
    public static int any(float r) {
        return Math.min(RAYS - 1, (int) (RAYS * r));
    }

    /** One wing, worked out from a pose; the mesh's points are read from the public arrays. */
    public static final class Shape {
        /** per ray, per point (SEGMENTS + 1, from the bone to the ray's end) */
        public final float[][] px = new float[RAYS][SEGMENTS + 1], py = new float[RAYS][SEGMENTS + 1], pz = new float[RAYS][SEGMENTS + 1];
        /** per ray: how lit (0 out .. 1), and how near the flame's front (a wave of light running out) */
        public final float[] lit = new float[RAYS], front = new float[RAYS];
        /** the joints: elbow, wrist, hand tip (the root is at 0) */
        public final Vector3f elbow = new Vector3f(), wrist = new Vector3f(), tip = new Vector3f();

        private final Matrix3f f0 = new Matrix3f(), f1 = new Matrix3f(), f2 = new Matrix3f();
        private final Vector3f d = new Vector3f(), n = new Vector3f(), base = new Vector3f(), t = new Vector3f();

        /** The wing in pose p at time (seconds, for the flutter); seed sets this wing's flutter apart from the other's. */
        public Shape build(float[] p, float time, int seed) {
            float grow = clamp01(p[GROW]), scale = grow * SIZE, reach = grow * REACH;
            f0.rotationY(rad(p[SWEEP])).rotateZ(rad(p[LIFT])).rotateX(rad(p[TWIST]));
            f1.set(f0).rotateY(-rad(p[ELBOW]));
            f2.set(f1).rotateY(-rad(p[WRIST]));
            f0.transform(t.set(HUMERUS * scale, 0, 0), elbow);
            f1.transform(t.set(FOREARM * scale, 0, 0), wrist).add(elbow);
            f2.transform(t.set(HAND * scale, 0, 0), tip).add(wrist);
            float fan = clamp01(p[FAN]), flame = p[FLAME], upright = clamp01(p[UPRIGHT]);
            float trail = clamp01(p[TRAIL]) * 0.5F, flutter = p[FLUTTER];
            float bend = p[BEND] * 0.45F, droop = 0.04F * fan;
            for (int r = 0; r < RAYS; r++) {
                int bone = BONE[r];
                Matrix3f m = bone == 0 ? f0 : bone == 1 ? f1 : f2;
                float len0 = bone == 0 ? HUMERUS : bone == 1 ? FOREARM : HAND;
                if (bone == 0) t.set(0, 0, 0);
                else t.set(bone == 1 ? elbow : wrist);
                m.transform(base.set(AT[r] * len0 * scale, 0, 0)).add(t);
                float angle = rad(lerp(fan, CLOSED[r], lerp(upright, OPEN[r], UPRIGHT_OPEN[r])));
                m.transform(d.set((float) Math.cos(angle), 0, (float) Math.sin(angle)));
                m.transform(n.set(0, 1, 0));

                float u = span(r);
                float lit = smooth(clamp01((flame * 1.4F - u) / 0.4F));
                float ahead = flame * 1.4F - u - 0.2F;
                this.lit[r] = lit;
                this.front[r] = flame >= 1 ? 0 : (float) Math.exp(-ahead * ahead / 0.02F);
                float len = lerp(upright, LENGTH[r], UPRIGHT_LENGTH[r]) * reach * (float) Math.pow(lit, 0.7); // (burning out from nothing)
                // one wave along the whole wing, at a fixed speed (only how far it waves follows the pose: it never jumps)
                float phase = seed * 1.7F + ALONG[r] * 6;
                for (int i = 0; i <= SEGMENTS; i++) {
                    float k = i / (float) SEGMENTS;
                    float k2 = k * k, l = len * k;
                    float wave = (float) Math.sin(time * 7 + phase + k * 3) * flutter * 0.03F * (float) Math.pow(k, 1.5) * len;
                    float up = bend * len * k2 + wave;
                    float tb = trail * len * k2;
                    px[r][i] = base.x + d.x * l + n.x * up;
                    py[r][i] = base.y + d.y * l + n.y * up - tb * 0.25F - droop * len * k2;
                    pz[r][i] = base.z + d.z * l + n.z * up + tb;
                }
            }
            return this;
        }
    }

    static float rad(float deg) {
        return deg * (float) (Math.PI / 180);
    }

    static float lerp(float k, float a, float b) {
        return a + (b - a) * k;
    }

    static float clamp01(float x) {
        return x < 0 ? 0 : x > 1 ? 1 : x;
    }

    static float smooth(float x) {
        return x * x * (3 - 2 * x);
    }
}
