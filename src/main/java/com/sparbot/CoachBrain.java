package com.sparbot;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.Hand;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import java.util.Random;

/**
 * Drives the local (bot account) player as a sparring partner.
 * It ONLY ever attacks the single player name set via setTarget (the person who asked for training).
 */
public final class CoachBrain {
    public static volatile boolean active = false;
    public static volatile String level = "pro";
    public static volatile String targetName = "";

    private static final Random RNG = new Random();
    private static int sinceAttack = 100;
    private static int reactionLeft = 0;
    private static boolean wasInRange = false;
    private static int strafeDir = 1;
    private static boolean strafing = false;
    private static int strafeTimer = 0;
    private static int wTapTicks = 0;
    private static int critWait = -1;
    private static float errYaw = 0f, errPitch = 0f;
    private static int errTimer = 0;

    private CoachBrain() {}

    /** Ticks left of the 3-second warning before the player starts moving by itself. */
    public static volatile int countdown = 0;
    public static final int WARNING_TICKS = 60;

    public static void start(String name, String lv) {
        targetName = name == null ? "" : name.trim();
        if (lv != null && ConfigManager.has(lv)) level = lv.toLowerCase();
        if (targetName.isEmpty()) return;
        active = false;
        countdown = WARNING_TICKS;
    }

    public static void stop() {
        active = false;
        countdown = 0;
        releaseKeys(MinecraftClient.getInstance());
    }

    public static boolean isRunningOrPending() {
        return active || countdown > 0;
    }

    public static int secondsLeft() {
        return (countdown + 19) / 20;
    }

    private static int ticks(double ms) {
        return Math.max(0, (int) Math.round(ms / 50.0));
    }

    private static float approach(float cur, float want, float max) {
        float d = MathHelper.clamp(MathHelper.wrapDegrees(want - cur), -max, max);
        return cur + d;
    }

    private static void releaseKeys(MinecraftClient mc) {
        if (mc == null || mc.options == null) return;
        mc.options.forwardKey.setPressed(false);
        mc.options.backKey.setPressed(false);
        mc.options.leftKey.setPressed(false);
        mc.options.rightKey.setPressed(false);
        mc.options.jumpKey.setPressed(false);
        mc.options.sprintKey.setPressed(false);
    }

    public static void tick(MinecraftClient mc) {
        if (countdown > 0) {
            if (mc.player == null || mc.world == null) {
                countdown = 0; // not in a world: cancel instead of waiting
                return;
            }
            countdown--;
            if (countdown == 0) active = true;
            return;
        }
        if (!active || mc.player == null || mc.world == null || mc.interactionManager == null) {
            return;
        }
        ClientPlayerEntity me = mc.player;
        BotProfile p = ConfigManager.get(level);
        sinceAttack++;

        AbstractClientPlayerEntity target = null;
        for (AbstractClientPlayerEntity pl : mc.world.getPlayers()) {
            if (pl != me && pl.getName().getString().equalsIgnoreCase(targetName) && pl.isAlive()) {
                target = pl;
                break;
            }
        }
        if (target == null) {
            releaseKeys(mc);
            return;
        }

        // ---- aim ----
        Vec3d to = new Vec3d(target.getX() - me.getX(),
                target.getBodyY(0.6) - me.getEyeY(),
                target.getZ() - me.getZ());
        double hd = Math.sqrt(to.x * to.x + to.z * to.z);
        if (--errTimer <= 0) {
            errTimer = Math.max(2, ticks(p.reactionMs));
            double sd = p.aimJitterDeg * (1.5 - MathHelper.clamp(p.aimAccuracy, 0.0, 1.0));
            errYaw = (float) (RNG.nextGaussian() * sd);
            errPitch = (float) (RNG.nextGaussian() * sd * 0.5);
        }
        float exactYaw = (float) (MathHelper.atan2(to.z, to.x) * 180.0 / Math.PI) - 90.0f;
        float exactPitch = (float) (-(MathHelper.atan2(to.y, hd) * 180.0 / Math.PI));
        float yaw = approach(me.getYaw(), exactYaw + errYaw, (float) p.turnSpeedDeg);
        float pitch = MathHelper.clamp(approach(me.getPitch(), exactPitch + errPitch, (float) p.turnSpeedDeg), -90f, 90f);
        me.setYaw(yaw);
        me.setPitch(pitch);
        float aimDiff = Math.abs(MathHelper.wrapDegrees(exactYaw - yaw));

        // ---- range / reaction ----
        double dist = me.distanceTo(target) - 0.6;
        boolean inRange = dist <= p.reach;
        if (inRange && !wasInRange) reactionLeft = ticks(p.reactionMs);
        wasInRange = inRange;
        if (reactionLeft > 0) reactionLeft--;

        // ---- movement via real key presses ----
        double ideal = p.reach - 0.5;
        boolean fwd = dist > ideal + 0.3;
        boolean back = dist < ideal - 0.9;
        if (wTapTicks > 0) {
            fwd = false;
            wTapTicks--;
        }
        if (--strafeTimer <= 0) {
            strafeTimer = Math.max(2, ticks(p.strafeSwitchMs)) + RNG.nextInt(5);
            strafeDir = RNG.nextBoolean() ? 1 : -1;
            strafing = RNG.nextDouble() < p.strafeChance;
        }
        boolean doStrafe = strafing && dist <= p.reach + 1.5;
        mc.options.forwardKey.setPressed(fwd);
        mc.options.backKey.setPressed(back);
        mc.options.leftKey.setPressed(doStrafe && strafeDir < 0);
        mc.options.rightKey.setPressed(doStrafe && strafeDir > 0);
        mc.options.sprintKey.setPressed(fwd);

        // ---- attack ----
        double minInterval = 20.0 / Math.max(0.5, p.cps);
        float charge = me.getAttackCooldownProgress(0.5f);
        boolean ready = inRange && reactionLeft == 0 && aimDiff < 20.0f
                && sinceAttack >= minInterval && charge >= p.cooldownDiscipline;

        boolean attackNow = ready;
        mc.options.jumpKey.setPressed(false);
        if (critWait >= 0) {
            critWait++;
            boolean falling = !me.isOnGround() && me.getVelocity().y < -0.02;
            if (!inRange || critWait > 16) {
                critWait = -1;
            } else {
                attackNow = ready && falling;
            }
        } else if (ready && me.isOnGround() && RNG.nextDouble() < p.jumpCritChance) {
            mc.options.jumpKey.setPressed(true);
            critWait = 0;
            attackNow = false;
        }

        if (attackNow) {
            critWait = -1;
            sinceAttack = 0;
            mc.interactionManager.attackEntity(me, target);
            me.swingHand(Hand.MAIN_HAND);
            if (RNG.nextDouble() < p.wTapChance) wTapTicks = 2;
        }
    }
}
