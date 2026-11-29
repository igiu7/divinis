package com.divinis.client;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.divinis.Divinis;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import com.divinis.platform.Dist;
import com.divinis.platform.bus.SubscribeEvent;
import com.divinis.platform.bus.EventBusSubscriber;
import com.divinis.platform.event.client.EntityRenderersEvent;
import com.divinis.registry.ModParticles;

/**
 * The flame wings drawn on the player's back (WingAnim moves them, WingRig shapes them):
 * - each wing one painted picture (textures/effect/flame_wing.png, from tools/build_wing_fx.py: thin strips of flame
 *   woven through each other) stretched over its mesh, cut out, full bright;
 * - over it what glows on it added as light (flame_wing_glow.png): a haze of fire through the wing, the strips' hearts,
 *   pulses running along them - its 4 frames faded into each other, a little stronger on the downstroke and where the flame is just running
 *   out along the wing;
 * - a soft bloom round the burning tips (BloomFx);
 * - now and then a small feather comes loose and falls, rocking and turning as it goes (flame_feather_fall.png);
 * - sparks into the world: off the tips as they beat, glide and dive, a burst on the first full beat, at the root as
 *   they come out, the tips crumbling into falling embers as they go away, a few last specks at the back.
 */
@EventBusSubscriber(modid = Divinis.MODID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public class WingsLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    private static final RenderType WING = RenderType.entityCutoutNoCull(ResourceLocation.fromNamespaceAndPath(Divinis.MODID, "textures/effect/flame_wing.png"));
    private static final RenderType GLOW = RenderType.eyes(ResourceLocation.fromNamespaceAndPath(Divinis.MODID, "textures/effect/flame_wing_glow.png"));
    private static final RenderType FALLING = RenderType.entityCutoutNoCull(
            ResourceLocation.fromNamespaceAndPath(Divinis.MODID, "textures/effect/flame_feather_fall.png"));
    private static final int FRAMES = 4;
    private static final float FPS = 3;
    private static final int BLOOM = 0xFF5A14;
    private static final float BLOOM_STRENGTH = 0.22F;
    // the wings' roots on the body (model space, blocks: the shoulder blades, just off the back)
    private static final float ROOT_X = 0.07F, ROOT_Y = 0.06F, ROOT_Z = 0.15F;

    @SubscribeEvent
    public static void onAddLayers(EntityRenderersEvent.AddPlayerLayers event) {
        event.getRenderer().addLayer(new WingsLayer(event.getRenderer()));
    }

    private final WingRig.Shape[] shapes = {new WingRig.Shape(), new WingRig.Shape()};
    private final Vector3f at = new Vector3f();
    private final RandomSource random = RandomSource.create();

    public WingsLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
        super(parent);
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer player, float limbSwing, float limbSwingAmount,
            float partialTicks, float ageInTicks, float netHeadYaw, float headPitch) {
        WingAnim anim = WingsClient.get(player);
        if (anim == null) return;
        anim.update(player, player.tickCount + partialTicks);
        if (player.isInvisible() || player.isSpectator()) return;
        Minecraft mc = Minecraft.getInstance();
        Camera cam = mc.gameRenderer.getMainCamera();
        // drawn in the world (not in the inventory's picture of the player): only then the sparks, falling feathers and bloom
        Vec3 rel = player.getPosition(partialTicks).subtract(cam.getPosition());
        Vector3f origin = pose.last().pose().getTranslation(new Vector3f());
        boolean world = Math.abs(origin.y - rel.y) < 3 && Math.abs(origin.x - rel.x) + Math.abs(origin.z - rel.z) < 3;
        float time = anim.time / 20;
        float grow = Math.max(anim.pose[0][WingRig.GROW], anim.pose[1][WingRig.GROW]);
        VertexConsumer bloom = world && grow > 0.3F
                ? BloomFx.capture(GLOW, BLOOM, BLOOM_STRENGTH * grow * Math.min(1, 0.7F + 0.3F * anim.pose[0][WingRig.GLOW])).getBuffer(GLOW)
                : null;

        pose.pushPose();
        getParentModel().body.translateAndRotate(pose);
        float leaned = anim.leaned; // the body leans forward in flight: the wings turn back by as much, so they still spread level
        anim.leaned = 0;
        for (int side = 0; side < 2; side++) {
            float s = side == 0 ? 1 : -1; // the left wing towards the model's +x
            float[] p = anim.pose[side];
            WingRig.Shape shape = shapes[side].build(p, time, side);
            pose.pushPose();
            pose.translate(s * ROOT_X, ROOT_Y, ROOT_Z);
            if (leaned > 0.5F) pose.mulPose(com.mojang.math.Axis.XP.rotationDegrees(-leaned));
            pose.scale(s, -1, 1); // wing space (y up) to the model's (y down), mirrored for the right wing
            if (p[WingRig.GROW] > 0.01F) draw(pose, buffers, bloom, shape, p, time, side, light);
            if (world && anim.dt > 0) sparks(pose, cam, player.level(), anim, shape, p);
            if (world && anim.dt > 0) loosen(anim, shape, cam, pose.last().pose());
            pose.popPose();
        }
        if (world) feathers(buffers, cam, anim);
        if (anim.deploy > 0 && anim.deploy < 0.3F && anim.out && world) { // the flash at the root as they come out
            pose.last().pose().transformPosition(0, ROOT_Y, ROOT_Z + 0.05F, at);
            float f = Mth.sin(anim.deploy / 0.3F * Mth.PI);
            FireFx.glow(new PoseStack(), buffers, cam, new Vec3(at.x, at.y, at.z), 0.6F + 0.9F * f, f, f * 0.85F, f * 0.55F);
        }
        pose.popPose();
    }

    /** The wing: its picture over the mesh, and what glows on it added over it as light. */
    private void draw(PoseStack pose, MultiBufferSource buffers, VertexConsumer bloom, WingRig.Shape shape, float[] p, float time, int side,
            int worldLight) {
        Matrix4f m = pose.last().pose();
        VertexConsumer wing = buffers.getBuffer(WING), light = buffers.getBuffer(GLOW);
        float glow = Mth.clamp(p[WingRig.GLOW], 0, 1.5F);
        // the glow's frames, faded into each other (no jumps; both wings alike)
        float f = time * FPS;
        int frame = Mth.floor(f);
        float between = f - frame, cell = 1.0F / FRAMES;
        float g0 = Math.floorMod(frame, FRAMES) * cell, g1 = Math.floorMod(frame + 1, FRAMES) * cell;
        for (int r = 0; r < WingRig.RAYS - 1; r++) {
            float lit = Math.max(shape.lit[r], shape.lit[r + 1]);
            if (lit < 0.01F) continue;
            float power = lit * (0.8F + 0.3F * glow + 0.9F * Math.max(shape.front[r], shape.front[r + 1]));
            for (int i = 0; i < WingRig.SEGMENTS; i++) {
                quad(wing, m, shape, r, i, LightTexture.FULL_BRIGHT); // fire: as bright by night as by day
                glowQuad(light, m, shape, r, i, g0, cell, power * (1 - between));
                glowQuad(light, m, shape, r, i, g1, cell, power * between);
                if (bloom != null && i >= WingRig.SEGMENTS - 3) bloomQuad(bloom, m, shape, r, i);
            }
        }
    }

    /** One piece of the mesh (rays r and r + 1, points i and i + 1): the wing (the cut-out type draws both sides). */
    private static void quad(VertexConsumer vc, Matrix4f m, WingRig.Shape sh, int r, int i, int light) {
        for (int k = 0; k < 4; k++) {
            int ray = k == 0 || k == 3 ? r : r + 1, at = k < 2 ? i : i + 1;
            vc.addVertex(m, sh.px[ray][at], sh.py[ray][at], sh.pz[ray][at]).setColor(1F, 1F, 1F, 1F)
                    .setUv(ray / (float) (WingRig.RAYS - 1), at / (float) WingRig.SEGMENTS).setOverlay(OverlayTexture.NO_OVERLAY)
                    .setLight(light).setNormal(0, 1, 0);
        }
    }

    private static final Vector3f[] CORNER = {new Vector3f(), new Vector3f(), new Vector3f(), new Vector3f()};
    private static final Vector3f FACE = new Vector3f(), EDGE = new Vector3f();
    /** how far (blocks) the glow lies off the wing on each side: never at the same depth as the wing (no flickering bands) */
    private static final float GLOW_LIFT = 0.015F;

    /**
     * What glows on one piece of the mesh, taken from u0 (cell wide) across, at that strength: once on each side, each
     * face lifted a little off the wing towards the side it faces (the glow's type culls the back faces).
     */
    private static void glowQuad(VertexConsumer vc, Matrix4f m, WingRig.Shape sh, int r, int i, float u0, float cell, float strength) {
        if (strength < 0.01F) return;
        float c = Math.min(1, strength);
        for (int k = 0; k < 4; k++) {
            int ray = k == 0 || k == 3 ? r : r + 1, at = k < 2 ? i : i + 1;
            m.transformPosition(sh.px[ray][at], sh.py[ray][at], sh.pz[ray][at], CORNER[k]);
        }
        // the face's normal where it is drawn (camera-relative): the side the first winding shows
        CORNER[1].sub(CORNER[0], FACE).cross(CORNER[3].sub(CORNER[0], EDGE));
        float len = FACE.length();
        if (len < 1e-6F) return;
        FACE.mul(GLOW_LIFT / len);
        for (int pass = 0; pass < 2; pass++) {
            float lift = pass == 0 ? 1 : -1;
            for (int k = 0; k < 4; k++) {
                int kk = pass == 0 ? k : 3 - k;
                int ray = kk == 0 || kk == 3 ? r : r + 1, at = kk < 2 ? i : i + 1;
                Vector3f v = CORNER[kk];
                vc.addVertex(v.x + FACE.x * lift, v.y + FACE.y * lift, v.z + FACE.z * lift).setColor(c, c, c, 1)
                        .setUv(u0 + ray / (float) (WingRig.RAYS - 1) * cell, at / (float) WingRig.SEGMENTS)
                        .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(0, 1, 0);
            }
        }
    }

    /** A piece of the mesh, into the bloom's shape. */
    private static void bloomQuad(VertexConsumer bloom, Matrix4f m, WingRig.Shape sh, int r, int i) {
        bloom.addVertex(m, sh.px[r][i], sh.py[r][i], sh.pz[r][i]);
        bloom.addVertex(m, sh.px[r + 1][i], sh.py[r + 1][i], sh.pz[r + 1][i]);
        bloom.addVertex(m, sh.px[r + 1][i + 1], sh.py[r + 1][i + 1], sh.pz[r + 1][i + 1]);
        bloom.addVertex(m, sh.px[r][i + 1], sh.py[r][i + 1], sh.pz[r][i + 1]);
    }

    // ------------------------------------------------------------------ falling feathers

    /** Now and then a small feather comes loose from the wing (once they are out), where it is now, into the world. */
    private void loosen(WingAnim anim, WingRig.Shape shape, Camera cam, Matrix4f m) {
        if (anim.deploy < 0.9F || !anim.out || random.nextFloat() > anim.dt / 20 * 0.7F) return;
        for (float[] q : anim.feathers) {
            if (q[4] > 0) continue;
            int ray = WingRig.any(random.nextFloat());
            int k = 3 + random.nextInt(WingRig.SEGMENTS - 2);
            m.transformPosition(shape.px[ray][k], shape.py[ray][k], shape.pz[ray][k], at);
            Vec3 c = cam.getPosition();
            q[0] = (float) (c.x + at.x);
            q[1] = (float) (c.y + at.y);
            q[2] = (float) (c.z + at.z);
            q[3] = 0;
            q[4] = 2.5F + random.nextFloat() * 2;
            q[5] = random.nextFloat() * Mth.TWO_PI;
            q[6] = (random.nextFloat() - 0.5F) * 2;
            q[7] = 0.8F + random.nextFloat() * 0.5F;
            q[8] = (random.nextFloat() - 0.5F) * 0.4F;
            q[9] = (random.nextFloat() - 0.5F) * 0.4F;
            return;
        }
    }

    /**
     * The loose feathers, falling as feathers do: slowly down, rocking from side to side and turning, shrinking away at
     * the end (world places; moved once a frame, by the time since the last).
     */
    private void feathers(MultiBufferSource buffers, Camera cam, WingAnim anim) {
        float seconds = anim.dt / 20;
        VertexConsumer vc = null;
        Quaternionf facing = new Quaternionf();
        Vector3f corner = new Vector3f();
        Vec3 c = cam.getPosition();
        for (float[] q : anim.feathers) {
            if (q[4] <= 0) continue;
            q[3] += seconds;
            if (q[3] >= q[4]) {
                q[4] = 0;
                continue;
            }
            float rock = Mth.sin(q[3] * 2.6F + q[7] * 11);
            q[0] += (q[8] + rock * 0.35F * Mth.cos(q[5])) * seconds;
            q[1] -= (0.45F + 0.25F * Math.abs(rock)) * seconds;
            q[2] += (q[9] + rock * 0.35F * Mth.sin(q[5])) * seconds;
            q[5] += q[6] * seconds;
            float size = q[7] * Math.min(1, q[3] / 0.3F) * Math.min(1, (q[4] - q[3]) / 0.7F);
            if (size <= 0.02F) continue;
            if (vc == null) vc = buffers.getBuffer(FALLING);
            at.set((float) (q[0] - c.x), (float) (q[1] - c.y), (float) (q[2] - c.z));
            facing.set(cam.rotation()).rotateZ(q[5] + 0.6F * rock);
            float w = 0.11F * size, h = 0.22F * size;
            float[][] corners = {{-w, -h, 0, 1}, {w, -h, 1, 1}, {w, h, 1, 0}, {-w, h, 0, 0}};
            for (float[] k : corners) {
                facing.transform(corner.set(k[0], k[1], 0)).add(at);
                vc.addVertex(corner.x, corner.y, corner.z).setColor(1F, 1F, 1F, 1F).setUv(k[2], k[3]).setOverlay(OverlayTexture.NO_OVERLAY)
                        .setLight(LightTexture.FULL_BRIGHT).setNormal(0, 1, 0);
            }
        }
    }

    // ------------------------------------------------------------------ sparks

    private void sparks(PoseStack pose, Camera cam, Level level, WingAnim anim, WingRig.Shape shape, float[] p) {
        Matrix4f m = pose.last().pose();
        Vec3 c = cam.getPosition();
        float seconds = anim.dt / 20;
        // off the tips: beating (most on the downstroke), gliding, diving (a trail), standing
        float rate = (anim.weight[WingAnim.FLAP] * 20 * Mth.clamp(p[WingRig.GLOW], 0, 1.5F) + anim.weight[WingAnim.GLIDE] * 6
                + anim.weight[WingAnim.DIVE] * 30 + anim.weight[WingAnim.IDLE] * 2) * anim.deploy;
        for (int n = count(rate * seconds); n > 0; n--) {
            tip(m, shape, WingRig.outer(random.nextFloat()));
            spawn(level, ModParticles.EMBER.get(), c, 0.01F);
        }
        // going away: the tips crumble into embers that fall and go out
        if (anim.retracting) {
            for (int n = count(40 * seconds); n > 0; n--) {
                int s = random.nextInt(WingRig.RAYS);
                float lit = shape.lit[s];
                if (lit < 0.03F || lit > 0.97F && random.nextFloat() < 0.8F) continue;
                tip(m, shape, s);
                spawn(level, random.nextInt(3) == 0 ? ModParticles.EMBER.get() : ModParticles.ASH.get(), c, 0.005F);
            }
        }
        if (anim.emptied) { // the last specks at the back
            for (int n = 0; n < 4; n++) {
                m.transformPosition((random.nextFloat() - 0.3F) * 0.15F, (random.nextFloat() - 0.5F) * 0.2F, 0, at);
                spawn(level, ModParticles.ASH.get(), c, 0.004F);
            }
        }
        if (anim.ignited) {
            for (int n = 0; n < 5; n++) {
                m.transformPosition(random.nextFloat() * 0.1F, (random.nextFloat() - 0.5F) * 0.15F, 0.05F, at);
                spawn(level, ModParticles.EMBER.get(), c, 0.03F);
            }
        }
        if (anim.burst) { // the first full beat: a cloud of sparks and flames thrown off the whole wing
            m.transformPosition(0, 0, 0, at);
            float rx = at.x, ry = at.y, rz = at.z;
            for (int n = 0; n < 40; n++) {
                int s = random.nextInt(WingRig.RAYS);
                int k = WingRig.SEGMENTS - random.nextInt(4);
                m.transformPosition(shape.px[s][k], shape.py[s][k], shape.pz[s][k], at);
                float dx = at.x - rx, dy = at.y - ry, dz = at.z - rz;
                ParticleOptions type = n % 3 == 0 ? ParticleTypes.SMALL_FLAME : ModParticles.EMBER.get();
                level.addParticle(type, c.x + at.x, c.y + at.y, c.z + at.z, dx * 0.04 + jitter(0.03F), dy * 0.04 - 0.08, dz * 0.04 + jitter(0.03F));
            }
        }
    }

    /** a whole number of sparks for this many on average */
    private int count(float expected) {
        int n = (int) expected;
        return n + (random.nextFloat() < expected - n ? 1 : 0);
    }

    private void tip(Matrix4f m, WingRig.Shape shape, int s) {
        int k = WingRig.SEGMENTS - random.nextInt(2);
        m.transformPosition(shape.px[s][k], shape.py[s][k], shape.pz[s][k], at);
    }

    private void spawn(Level level, ParticleOptions type, Vec3 cam, float spread) {
        level.addParticle(type, cam.x + at.x, cam.y + at.y, cam.z + at.z, jitter(spread), jitter(spread), jitter(spread));
    }

    private double jitter(float amount) {
        return (random.nextFloat() - 0.5F) * 2 * amount;
    }
}
