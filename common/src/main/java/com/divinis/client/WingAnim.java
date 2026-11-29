package com.divinis.client;

import static com.divinis.client.WingRig.*;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/**
 * One player's flame wings in motion (client.WingsClient keeps one for each player whose wings are out or going away).
 * What they do comes from how the player moves - the same for one's own wings and for everyone else's:
 * - on the ground: IDLE (spread full, raised high behind the back, still);
 * - in the air, rising or hanging in place: FLAP - the beat's speed, depth and lean go with it (taking off and
 *   climbing: quick, deep; flying on: calmer; hovering: quick, shallow, forward; just above the ground on the way
 *   down: one or two braking beats, forward and upright);
 * - sinking: GLIDE; sneaking in the air: DIVE.
 * The states blend into each other over BLEND, and the wings follow the blended pose on springs, each joint softer
 * than the last (the shoulder leads, the tips come after and overshoot a little): nothing ever jumps or moves stiffly.
 * Putting them out or away (deploy, 0 .. 1) goes through WingPoses.deploy's stages and turns back smoothly from
 * wherever it is when the key is pressed again. Worked out on each frame from the render time, so smooth at any frame
 * rate (and on each tick for one's own wings in first person, for their sounds).
 */
public final class WingAnim {
    static final int IDLE = 0, FLAP = 1, GLIDE = 2, DIVE = 3, STATES = 4;
    private static final float BLEND = 6;        // ticks from one state into the next (0.3 s)
    private static final float OUT_TICKS = 22;   // putting them out (~1.1 s)
    private static final float AWAY_TICKS = 16;  // putting them away (0.8 s)
    private static final float FLOURISH_TICKS = 14;
    private static final float STEP = 1 / 240.0F; // the springs' step, seconds

    // the springs, per channel: how quick (Hz) and how damped (1: no overshoot) - the joints out to the tips ever softer
    private static final float[] HZ = new float[CHANNELS], DAMP = new float[CHANNELS];

    static {
        spring(5.5F, 0.55F, LIFT, SWEEP, TWIST);
        spring(4.4F, 0.5F, ELBOW);
        spring(3.7F, 0.5F, WRIST);
        spring(3.4F, 0.6F, FAN, GAP, BEND, TRAIL);
        spring(5, 1, FLUTTER, FLAME, GLOW, GROW);
        spring(4, 1, UPRIGHT);
    }

    private static void spring(float hz, float damp, int... channels) {
        for (int c : channels) {
            HZ[c] = hz;
            DAMP[c] = damp;
        }
    }

    /** the wings out (the server says so) */
    boolean out;
    /** already out when first seen (they came into view): no putting out to play */
    boolean instant;
    /** 0 folded away .. 1 out */
    float deploy;
    /** the pose now, per wing (0 left, 1 right), and its speed - what WingsLayer draws */
    final float[][] pose = new float[2][CHANNELS];
    private final float[][] speed = new float[2][CHANNELS];
    /** the body bobbing with the beats (blocks up) */
    float bob;
    /**
     * the body leaning forward in flight, like on an elytra (degrees: gliding and flying fast near level, diving past it,
     * hovering only a little); and how much of it the renderer really turned the body this frame (the wings turn back
     * by that much, so they still spread level: WingsLayer)
     */
    float lean, leaned;
    private float bobSpeed;
    /** this frame's time (ticks) and the step since the last (ticks; 0 when nothing moved) */
    float time = Float.NaN, dt;

    final float[] weight = {1, 0, 0, 0};
    int state = IDLE;
    private int wanted = IDLE;
    private float wantedFor;
    // the beat: where in it (beats), how fast (beats a tick), how deep, how far forward, how upright
    float phase;
    private float rate = 1 / 12.0F, amp = 0.75F, flapSweep, flapPitch = 6;
    private float airTime, bank;
    private boolean landing;
    /** the one beat at the end of putting them out (0 .. 1, or < 0: none) */
    float flourish = -1;
    private boolean flourished;

    /**
     * the small feathers come loose and falling (WingsLayer moves and draws them): each its place in the world, age and
     * life (seconds; life 0: none), turn, turning speed, size, drift
     */
    static final int FEATHERS = 10;
    final float[][] feathers = new float[FEATHERS][10];

    // what happened this step, for WingsLayer's sparks
    boolean burst, retracting, emptied, ignited;

    private final float[] target = new float[CHANNELS], live = new float[CHANNELS], scratch = new float[CHANNELS], stowed = new float[CHANNELS];
    private final RandomSource random = RandomSource.create();

    WingAnim() {
        WingPoses.stowed(stowed);
        for (int side = 0; side < 2; side++) System.arraycopy(stowed, 0, pose[side], 0, CHANNELS);
        for (int side = 0; side < 2; side++) pose[side][GROW] = 0;
    }

    /** Nothing to draw any more (put away and still). */
    boolean gone() {
        return !out && deploy <= 0 && pose[0][GROW] < 0.01F;
    }

    /** Moves the wings on to `now` (the player's tickCount + partial tick). */
    void update(Player player, float now) {
        burst = retracting = emptied = ignited = false;
        if (Float.isNaN(time) || now < time - 2 || now - time > 40) { // first seen, respawned, or not seen for long
            time = now;
            dt = 0;
            if (!out || deploy > 0 || instant) snap(player); // (else just put out: played from folded)
            instant = false;
            return;
        }
        if (now <= time) { // drawn again this frame, or a frame behind (the inventory draws the player a tick ahead)
            dt = 0;
            return;
        }
        dt = Math.min(now - time, 5);
        time = now;

        // ---- putting them out and away
        float before = deploy;
        deploy = Mth.clamp(deploy + (out ? dt / OUT_TICKS : -dt / AWAY_TICKS), 0, 1);
        if (out && before == 0 && deploy > 0) {
            ignited = true;
            sound(player, SoundEvents.FIRECHARGE_USE, 0.35F, 1.5F);
        }
        if (!out && before == 1 && deploy < 1) sound(player, SoundEvents.FIRE_EXTINGUISH, 0.25F, 1.7F);
        retracting = !out && deploy > 0;
        if (!out && before > 0 && deploy == 0) emptied = true;
        if (!out) flourished = false;
        if (out && deploy >= 1 && !flourished) {
            flourished = true;
            flourish = 0;
        }
        if (flourish >= 0) {
            float k = flourish + dt / FLOURISH_TICKS;
            if (flourish < 0.55F && k >= 0.55F) {
                burst = true;
                sound(player, SoundEvents.ENDER_DRAGON_FLAP, 0.5F, 1.5F);
            }
            flourish = k >= 1 || !out ? -1 : k;
        }

        // ---- what the player is doing
        double vy = player.getY() - player.yo, hs = Math.sqrt(Mth.square(player.getX() - player.xo) + Mth.square(player.getZ() - player.zo));
        boolean air = !player.onGround() && !player.isInWater() && !player.isInLava() && !player.isPassenger() && !player.onClimbable();
        if (air) {
            airTime += dt;
        } else {
            if (airTime > 12 && deploy > 0.5F) land(player);
            airTime = 0;
        }
        landing = air && vy < -0.02 && airTime > 8 && !player.isShiftKeyDown() && WingsClient.groundBelow(player, WingsClient.LANDING + 0.3);
        int want;
        if (!air) want = IDLE;
        else if (player.isFallFlying()) want = GLIDE;
        else if (player.isShiftKeyDown()) want = DIVE;
        else if (vy > 0.02 || (vy > -0.05 && hs < 0.12) || landing) want = FLAP;
        else want = GLIDE;
        if (want != wanted) {
            wanted = want;
            wantedFor = 0;
        }
        wantedFor += dt;
        if (want != state && (wantedFor >= 3 || want == IDLE || state == IDLE)) state = want;
        float sum = 0;
        for (int i = 0; i < STATES; i++) {
            weight[i] = Mth.clamp(weight[i] + (i == state ? dt : -dt) / BLEND, 0, 1);
            sum += weight[i];
        }
        for (int i = 0; i < STATES; i++) weight[i] /= sum;

        // ---- the beat
        float toRate, toAmp, toSweep, toPitch;
        if (landing) {
            toRate = 1 / 8.0F; toAmp = 0.7F; toSweep = 30; toPitch = 30;
        } else if (hs < 0.12 && vy < 0.12) {
            toRate = 1 / 10.0F; toAmp = 0.55F; toSweep = 22; toPitch = 18;
        } else if (vy > 0.12) {
            toRate = 1 / 12.0F; toAmp = 1; toSweep = 4; toPitch = 8;
        } else {
            toRate = 1 / 16.0F; toAmp = 0.75F; toSweep = 0; toPitch = 6;
        }
        float k = 1 - (float) Math.exp(-dt / 4);
        rate += (toRate - rate) * k;
        amp += (toAmp - amp) * k;
        flapSweep += (toSweep - flapSweep) * k;
        flapPitch += (toPitch - flapPitch) * k;
        if (weight[FLAP] > 0.01F) {
            float was = phase;
            phase += rate * dt;
            if (Mth.floor(was) != Mth.floor(phase) && weight[FLAP] > 0.5F && deploy > 0.9F) { // a downstroke begins
                sound(player, SoundEvents.ENDER_DRAGON_FLAP, 0.12F + 0.18F * amp, 1.75F + random.nextFloat() * 0.2F - amp * 0.3F);
            }
        } else {
            phase = 0;
        }

        // ---- leaning forward in flight
        float speed = (float) Math.min(1, hs / 0.42);
        float pitch = player.getXRot();
        float flapLean = landing ? 8 : hs < 0.12 ? 6 : 18 + 50 * speed;
        float toLean = air ? deploy * (weight[FLAP] * flapLean + weight[GLIDE] * Mth.clamp(40 + 42 * speed + pitch * 0.25F, 20, 90)
                + weight[DIVE] * Mth.clamp(88 + pitch * 0.2F, 70, 105)) : 0;
        lean += (toLean - lean) * (1 - (float) Math.exp(-dt / 5));

        // ---- leaning into turns: the inner wing lower
        float turn = Mth.wrapDegrees(player.yBodyRot - player.yBodyRotO); // degrees a tick, + to the right
        float toBank = air ? Mth.clamp(turn * 2.5F, -22, 22) : 0;
        bank += (toBank - bank) * (1 - (float) Math.exp(-dt / 3));

        // ---- the pose each wing goes for, and the springs after it
        float seconds = dt / 20;
        for (int side = 0; side < 2; side++) {
            aim(side);
            step(side, seconds);
        }
        float toBob = weight[FLAP] * amp * deploy * (0.07F * WingPoses.down(phase) - 0.03F * WingPoses.up(phase));
        int n = Math.min(60, Mth.ceil(seconds / STEP));
        float h = seconds / Math.max(n, 1), w = 6 * Mth.TWO_PI;
        for (int i = 0; i < n; i++) {
            bobSpeed += (w * w * (toBob - bob) - 2 * 0.6F * w * bobSpeed) * h;
            bob += bobSpeed * h;
        }
    }

    /** The blended pose for one wing (side 0 left, 1 right) into target. */
    private void aim(int side) {
        java.util.Arrays.fill(live, 0);
        add(scratchIdle(), weight[IDLE]);
        if (weight[FLAP] > 0) {
            WingPoses.flap(scratch, phase, amp, flapSweep, flapPitch);
            add(scratch, weight[FLAP]);
        }
        if (weight[GLIDE] > 0) {
            WingPoses.glide(scratch);
            add(scratch, weight[GLIDE]);
        }
        if (weight[DIVE] > 0) {
            WingPoses.dive(scratch);
            add(scratch, weight[DIVE]);
        }
        live[LIFT] += (side == 0 ? bank : -bank) * (1 - weight[IDLE]);
        if (flourish >= 0) WingPoses.flourish(live, flourish, 1);
        WingPoses.deploy(target, live, stowed, deploy);
        // the strands give under the air: curled up as the wing comes down, down as it goes up
        target[BEND] += Mth.clamp(-speed[side][LIFT] / 350, -1, 1) * deploy;
    }

    private float[] scratchIdle() {
        WingPoses.idle(scratch, time);
        return scratch;
    }

    private void add(float[] p, float w) {
        for (int c = 0; c < CHANNELS; c++) live[c] += p[c] * w;
    }

    private void step(int side, float seconds) {
        float[] x = pose[side], v = speed[side];
        int n = Math.min(60, Mth.ceil(seconds / STEP));
        float h = seconds / Math.max(n, 1);
        for (int i = 0; i < n; i++) {
            for (int c = 0; c < CHANNELS; c++) {
                float w = HZ[c] * Mth.TWO_PI;
                v[c] += (w * w * (target[c] - x[c]) - 2 * DAMP[c] * w * v[c]) * h;
                x[c] += v[c] * h;
            }
        }
    }

    /** Straight to the pose they should be in (first seen: someone already flying past with their wings out). */
    private void snap(Player player) {
        deploy = out ? 1 : 0;
        flourished = out;
        state = player.onGround() ? IDLE : GLIDE;
        java.util.Arrays.fill(weight, 0);
        weight[state] = 1;
        for (int side = 0; side < 2; side++) {
            aim(side);
            System.arraycopy(target, 0, pose[side], 0, CHANNELS);
            java.util.Arrays.fill(speed[side], 0);
        }
    }

    /** Down on the ground: a cloud of sparks thrown out round the feet. */
    private void land(Player player) {
        Level level = player.level();
        for (int i = 0; i < 26; i++) {
            float a = i / 26.0F * Mth.TWO_PI + random.nextFloat() * 0.3F;
            float v = 0.12F + random.nextFloat() * 0.1F;
            ParticleOptions type = i % 3 == 0 ? ParticleTypes.SMALL_FLAME : com.divinis.registry.ModParticles.EMBER.get();
            level.addParticle(type, player.getX() + Mth.cos(a) * 0.3, player.getY() + 0.05, player.getZ() + Mth.sin(a) * 0.3,
                    Mth.cos(a) * v, 0.02 + random.nextFloat() * 0.04, Mth.sin(a) * v);
        }
        sound(player, SoundEvents.ENDER_DRAGON_FLAP, 0.3F, 1.9F);
    }

    private void sound(Player player, SoundEvent sound, float volume, float pitch) {
        if (player instanceof LocalPlayer || player.distanceToSqr(net.minecraft.client.Minecraft.getInstance().gameRenderer.getMainCamera().getPosition()) < 32 * 32) {
            player.level().playLocalSound(player.getX(), player.getY() + 1.2, player.getZ(), sound, SoundSource.PLAYERS, volume, pitch, false);
        }
    }
}
