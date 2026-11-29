package com.divinis.client;

import java.util.HashMap;
import java.util.Map;

import com.mojang.blaze3d.vertex.PoseStack;
import com.divinis.Divinis;
import com.divinis.net.WingsPayloads;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import com.divinis.platform.Dist;
import com.divinis.platform.bus.SubscribeEvent;
import com.divinis.platform.bus.EventBusSubscriber;
import com.divinis.platform.event.client.ClientPlayerNetworkEvent;
import com.divinis.platform.event.client.ClientTickEvent;
import com.divinis.platform.event.PlayerTickEvent;
import com.divinis.platform.net.PacketDistributor;

/**
 * The flame wings on the client (skill.Wings). The key (ClientModEvents.WINGS, R) asks the server; the server says
 * whose wings are out, and each such player gets a WingAnim (kept on while they are put away, till they are gone).
 * Flying with them, one's own client moves the player (before vanilla moves them each tick):
 * - Jump held in the air: beating the wings - climbing (taking off from the ground: hold Jump), steering with the
 *   movement keys; Jump with no movement key: hanging in place, climbing slowly;
 * - nothing held: gliding - a slow sink, the speed kept, steered with the keys; looking down glides steeper and faster;
 * - Sneak: diving - wings back, falling fast, gaining speed (and fall damage again: skill.Wings);
 * - just above the ground on the way down: braked to a soft landing, the speed forward dying away (no more push).
 */
@EventBusSubscriber(modid = Divinis.MODID, value = Dist.CLIENT)
public final class WingsClient {
    private static final int READY = 10; // ticks after putting them out before they carry the player
    /** blocks above the ground where landing starts: braked, no longer carried forward (one or two beats) */
    static final double LANDING = 1.4;

    /** players (entity id) whose wings are out or still going away */
    private static final Map<Integer, WingAnim> WINGS = new HashMap<>();
    private static int ownOutFor;

    private WingsClient() {}

    public static void receive(int id, boolean out, boolean instant) {
        WingAnim anim = WINGS.get(id);
        if (anim == null) {
            if (!out) return;
            WINGS.put(id, anim = new WingAnim());
            anim.instant = instant;
        }
        anim.out = out;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && mc.player.getId() == id && out) ownOutFor = 0;
    }

    /** The player's wings, or null when they have none to show. */
    static WingAnim get(Entity entity) {
        return WINGS.isEmpty() ? null : WINGS.get(entity.getId());
    }

    /** A player whose wings are out, and the wings (not only the body) in view (mixin.EntityRendererMixin). */
    public static boolean inView(Entity entity, net.minecraft.client.renderer.culling.Frustum frustum, double camX, double camY, double camZ) {
        if (WINGS.isEmpty() || !(entity instanceof Player)) return false;
        WingAnim anim = WINGS.get(entity.getId());
        return anim != null && entity.shouldRender(camX, camY, camZ) && frustum.isVisible(entity.getBoundingBox().inflate(8, 4, 8));
    }

    static boolean groundBelow(Entity entity, double depth) {
        return !entity.level().noCollision(entity, entity.getBoundingBox().expandTowards(0, -depth, 0));
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            WINGS.clear();
            return;
        }
        while (ClientModEvents.WINGS.consumeClick()) {
            if (!mc.player.isSpectator()) PacketDistributor.sendToServer(new WingsPayloads.Toggle());
        }
        ownOutFor++;
        WINGS.entrySet().removeIf(e -> {
            Entity entity = mc.level.getEntity(e.getKey());
            return entity == null ? !e.getValue().out : e.getValue().gone();
        });
        // one's own wings in first person are not drawn: moved on here (their sounds, the landing)
        WingAnim own = WINGS.get(mc.player.getId());
        if (own != null && !mc.gameRenderer.getMainCamera().isDetached()) own.update(mc.player, mc.player.tickCount);
    }

    /** Flying: one's own movement, before the player moves this tick. */
    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Pre event) {
        if (!(event.getEntity() instanceof LocalPlayer player) || WINGS.isEmpty()) return;
        WingAnim anim = WINGS.get(player.getId());
        if (anim == null || !anim.out || ownOutFor < READY) return;
        if (player.onGround() || player.isInWater() || player.isInLava() || player.isPassenger() || player.onClimbable()
                || player.isFallFlying() || player.getAbilities().flying || player.isSpectator()) return;
        Input in = player.input;
        float yaw = player.getYRot() * Mth.DEG_TO_RAD, pitch = player.getXRot() * Mth.DEG_TO_RAD;
        double fx = -Mth.sin(yaw), fz = Mth.cos(yaw);       // facing
        double wx = fx * in.forwardImpulse + Mth.cos(yaw) * in.leftImpulse, wz = fz * in.forwardImpulse + Mth.sin(yaw) * in.leftImpulse;
        double wish = Math.sqrt(wx * wx + wz * wz);
        if (wish > 1) {
            wx /= wish;
            wz /= wish;
        }
        var v = player.getDeltaMovement();
        double vx = v.x, vy = v.y, vz = v.z;
        boolean sprint = player.isSprinting();
        double keep, cap; // horizontal speed kept against vanilla's air drag (0.91 a tick), and its limit
        if (!in.shiftKeyDown && !in.jumping && vy < -0.05 && groundBelow(player, LANDING)) {
            // landing: braked, and the speed forward dies away
            vy = Math.max(vy, -0.02); // (vanilla then takes 0.08 and 2%: ~2 blocks a second down)
            keep = 0.78;
            cap = 0.4;
        } else if (in.shiftKeyDown) {
            // diving: wings back, down and along the facing, faster and faster
            vx += fx * 0.035;
            vz += fz * 0.035;
            vy = Math.max(vy - 0.03, -1.4);
            keep = 0.97;
            cap = 1.3;
        } else if (in.jumping) {
            // beating: lifted against gravity, climbing up to ~6 blocks a second; with no key, hanging in place, rising slowly
            double rise = wish > 0 ? 0.38 : 0.12; // (vanilla then takes 0.08 and 2%)
            vy = vy > rise ? Math.max(rise, vy * 0.8) : Math.min(vy + 0.08 + 0.05, rise);
            double push = wish > 0 ? (sprint ? 0.065 : 0.05) : 0;
            vx += wx * push;
            vz += wz * push;
            keep = wish > 0 ? 0.96 : 0.85; // no key: hanging in place
            cap = sprint ? 0.7 : 0.55;
        } else {
            // gliding: most of gravity taken off, a slow sink; looking down: steeper and faster
            float dive = Math.max(0, Mth.sin(pitch));
            vy = Math.max(vy + 0.08 * 0.8, -0.04 - 0.5 * dive); // (vanilla then takes 0.08 and 2%: ~2.4 blocks a second down)
            vx += wx * 0.03 + fx * 0.03 * dive;
            vz += wz * 0.03 + fz * 0.03 * dive;
            keep = 0.985;
            cap = sprint ? 0.9 : 0.75;
        }
        double h = Math.sqrt(vx * vx + vz * vz);
        double scale = keep / 0.91;
        if (h * scale > cap) scale = cap / h;
        player.setDeltaMovement(vx * scale, vy, vz * scale);
    }

    /**
     * The body bobs with the wingbeats and leans forward in flight, round its middle (after the renderer turned the pose
     * to the body's facing: y up, facing -z).
     */
    public static void body(LivingEntity entity, PoseStack pose) {
        if (!(entity instanceof Player) || WINGS.isEmpty()) return;
        WingAnim anim = WINGS.get(entity.getId());
        if (anim == null) return;
        if (anim.bob != 0) pose.translate(0, anim.bob, 0);
        anim.leaned = anim.lean;
        if (anim.lean > 0.5F) {
            pose.translate(0, 0.9F, 0);
            pose.mulPose(com.mojang.math.Axis.XP.rotationDegrees(-anim.lean));
            pose.translate(0, -0.9F, 0);
        }
    }

    /** Leaning forward: the head still looks ahead, the arms lie back along the body, the legs together (end of HumanoidModel.setupAnim). */
    public static void pose(net.minecraft.client.model.HumanoidModel<?> model, LivingEntity entity) {
        if (!(entity instanceof Player) || WINGS.isEmpty()) return;
        WingAnim anim = WINGS.get(entity.getId());
        if (anim == null || anim.lean < 1) return;
        float w = Math.min(1, anim.lean / 70), lean = anim.lean * Mth.DEG_TO_RAD;
        model.head.xRot = Math.max(model.head.xRot - lean * 0.9F, -1.9F);
        model.hat.copyFrom(model.head);
        model.rightArm.xRot = Mth.lerp(w, model.rightArm.xRot, 0.3F);
        model.leftArm.xRot = Mth.lerp(w, model.leftArm.xRot, 0.3F);
        model.rightArm.zRot = Mth.lerp(w, model.rightArm.zRot, 0.12F);
        model.leftArm.zRot = Mth.lerp(w, model.leftArm.zRot, -0.12F);
        model.rightLeg.xRot = Mth.lerp(w, model.rightLeg.xRot, 0.1F);
        model.leftLeg.xRot = Mth.lerp(w, model.leftLeg.xRot, 0.1F);
        model.rightLeg.zRot = Mth.lerp(w, model.rightLeg.zRot, 0.04F);
        model.leftLeg.zRot = Mth.lerp(w, model.leftLeg.zRot, -0.04F);
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        WINGS.clear();
    }
}
