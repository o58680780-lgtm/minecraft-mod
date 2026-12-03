package com.sparbot;

import java.util.UUID;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.mob.ZombieEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

/**
 * A humanoid sparring dummy that fights the player who spawned it.
 * All behaviour is driven by a BotProfile (see ConfigManager), read live every tick.
 */
public class BotEntity extends ZombieEntity {
    private static final Item[] SWORDS = {
            Items.WOODEN_SWORD, Items.STONE_SWORD, Items.IRON_SWORD, Items.DIAMOND_SWORD, Items.NETHERITE_SWORD};
    private static final Item[] HELMETS = {
            null, Items.LEATHER_HELMET, Items.IRON_HELMET, Items.DIAMOND_HELMET, Items.NETHERITE_HELMET};
    private static final Item[] CHESTS = {
            null, Items.LEATHER_CHESTPLATE, Items.IRON_CHESTPLATE, Items.DIAMOND_CHESTPLATE, Items.NETHERITE_CHESTPLATE};
    private static final Item[] LEGS = {
            null, Items.LEATHER_LEGGINGS, Items.IRON_LEGGINGS, Items.DIAMOND_LEGGINGS, Items.NETHERITE_LEGGINGS};
    private static final Item[] BOOTS = {
            null, Items.LEATHER_BOOTS, Items.IRON_BOOTS, Items.DIAMOND_BOOTS, Items.NETHERITE_BOOTS};

    private String level = "pro";
    private UUID ownerId;

    private int sinceAttack = 100;
    private int reactionLeft = 0;
    private boolean wasInRange = false;
    private int strafeDir = 1;
    private boolean strafing = false;
    private int strafeTimer = 0;
    private int wTapTicks = 0;
    private int sprintBonusIn = 0;
    private int critWait = -1;
    private float errYaw = 0f;
    private float errPitch = 0f;
    private int errTimer = 0;

    public BotEntity(EntityType<? extends ZombieEntity> type, World world) {
        super(type, world);
        this.setPersistent();
    }

    // The vanilla zombie goals are removed: all behaviour lives in brain().
    @Override
    public void initGoals() {
    }

    public void setOwner(UUID id) {
        this.ownerId = id;
    }

    public String getLevel() {
        return level;
    }

    public void setLevel(String name) {
        this.level = name.toLowerCase();
        BotProfile p = ConfigManager.get(this.level);
        this.setCustomName(Text.literal(p.displayName));
        this.setCustomNameVisible(true);
        EntityAttributeInstance hp = this.getAttributeInstance(EntityAttributes.MAX_HEALTH);
        if (hp != null) hp.setBaseValue(p.maxHealth);
        this.setHealth((float) p.maxHealth);
        equip(p);
    }

    private void equip(BotProfile p) {
        int w = MathHelper.clamp(p.weaponTier, 0, 4);
        int a = MathHelper.clamp(p.armorTier, 0, 4);
        this.equipStack(EquipmentSlot.MAINHAND, new ItemStack(SWORDS[w]));
        this.equipStack(EquipmentSlot.HEAD, stackOf(HELMETS[a]));
        this.equipStack(EquipmentSlot.CHEST, stackOf(CHESTS[a]));
        this.equipStack(EquipmentSlot.LEGS, stackOf(LEGS[a]));
        this.equipStack(EquipmentSlot.FEET, stackOf(BOOTS[a]));
    }

    private static ItemStack stackOf(Item item) {
        return item == null ? ItemStack.EMPTY : new ItemStack(item);
    }

    private static int msToTicks(double ms) {
        return Math.max(0, (int) Math.round(ms / 50.0));
    }

    private static float approach(float cur, float want, float max) {
        float d = MathHelper.wrapDegrees(want - cur);
        d = MathHelper.clamp(d, -max, max);
        return cur + d;
    }

    private PlayerEntity findTarget(ServerWorld w) {
        if (ownerId != null) {
            PlayerEntity o = w.getPlayerByUuid(ownerId);
            if (o != null && o.isAlive() && !o.isSpectator() && this.squaredDistanceTo(o) < 64.0 * 64.0) {
                return o;
            }
        }
        PlayerEntity near = w.getClosestPlayer(this, 32.0);
        if (near != null && !near.isSpectator()) return near;
        return null;
    }

    @Override
    public void tickMovement() {
        if (this.getWorld() instanceof ServerWorld sw && this.isAlive()) {
            brain(sw);
        }
        super.tickMovement();
    }

    private void brain(ServerWorld sw) {
        BotProfile p = ConfigManager.get(level);
        sinceAttack++;
        if (sprintBonusIn > 0) sprintBonusIn--;
        if (this.age % 40 == 0 && this.getHealth() < this.getMaxHealth()) this.heal(1.0f);

        PlayerEntity target = findTarget(sw);
        if (target == null) {
            this.setSprinting(false);
            return;
        }

        // ---- aim ----
        Vec3d to = new Vec3d(
                target.getX() - this.getX(),
                target.getBodyY(0.6) - this.getEyeY(),
                target.getZ() - this.getZ());
        double hd = Math.sqrt(to.x * to.x + to.z * to.z);

        if (--errTimer <= 0) {
            errTimer = Math.max(2, msToTicks(p.reactionMs));
            double sd = p.aimJitterDeg * (1.5 - MathHelper.clamp(p.aimAccuracy, 0.0, 1.0));
            errYaw = (float) (this.random.nextGaussian() * sd);
            errPitch = (float) (this.random.nextGaussian() * sd * 0.5);
        }
        float exactYaw = (float) (MathHelper.atan2(to.z, to.x) * 180.0 / Math.PI) - 90.0f;
        float exactPitch = (float) (-(MathHelper.atan2(to.y, hd) * 180.0 / Math.PI));
        float newYaw = approach(this.getYaw(), exactYaw + errYaw, (float) p.turnSpeedDeg);
        float newPitch = MathHelper.clamp(
                approach(this.getPitch(), exactPitch + errPitch, (float) p.turnSpeedDeg), -90f, 90f);
        this.setYaw(newYaw);
        this.setHeadYaw(newYaw);
        this.setBodyYaw(newYaw);
        this.setPitch(newPitch);
        float aimDiff = Math.abs(MathHelper.wrapDegrees(exactYaw - newYaw));

        // ---- range / reaction ----
        double dist = Math.sqrt(this.squaredDistanceTo(target)) - 0.6;
        boolean inRange = dist <= p.reach;
        if (inRange && !wasInRange) reactionLeft = msToTicks(p.reactionMs);
        wasInRange = inRange;
        if (reactionLeft > 0) reactionLeft--;

        // ---- movement ----
        double dx = hd > 1.0E-4 ? to.x / hd : 0;
        double dz = hd > 1.0E-4 ? to.z / hd : 0;
        double ideal = p.reach - 0.5;
        double fwd;
        if (dist > ideal + 0.3) fwd = 1.0;
        else if (dist < ideal - 0.9) fwd = -0.7;
        else fwd = 0.3;

        if (wTapTicks > 0) {
            fwd = 0;
            wTapTicks--;
            if (wTapTicks == 0) sprintBonusIn = 0;
        }
        this.setSprinting(fwd > 0.5);

        if (--strafeTimer <= 0) {
            strafeTimer = Math.max(2, msToTicks(p.strafeSwitchMs)) + this.random.nextInt(5);
            strafeDir = this.random.nextBoolean() ? 1 : -1;
            strafing = this.random.nextDouble() < p.strafeChance;
        }
        double side = (strafing && dist <= p.reach + 1.5) ? strafeDir : 0;

        double speed = (this.isSprinting() ? 0.28 : 0.216) * p.speedMultiplier;
        double mx = dx * fwd * speed + (-dz) * side * speed * 0.8;
        double mz = dz * fwd * speed + dx * side * speed * 0.8;
        double len = Math.sqrt(mx * mx + mz * mz);
        if (len > speed) {
            mx = mx / len * speed;
            mz = mz / len * speed;
        }

        Vec3d v = this.getVelocity();
        boolean canControl = this.hurtTime < 6; // let knockback play out for a few ticks
        if (canControl) {
            if (this.isOnGround()) {
                this.setVelocity(mx, v.y, mz);
                if (this.horizontalCollision && (mx != 0 || mz != 0)) {
                    this.setVelocity(mx, 0.42, mz);
                }
            } else {
                this.setVelocity(v.x + mx * 0.09, v.y, v.z + mz * 0.09);
            }
        }
        if (this.isTouchingWater()) {
            Vec3d cv = this.getVelocity();
            this.setVelocity(cv.x, cv.y + 0.04, cv.z);
        }

        // ---- attack ----
        double minInterval = 20.0 / Math.max(0.5, p.cps);
        float charge = Math.min(1.0f, sinceAttack / 12.5f);
        boolean ready = inRange
                && reactionLeft == 0
                && aimDiff < 20.0f
                && sinceAttack >= minInterval
                && charge >= p.cooldownDiscipline;

        boolean attackNow = ready;
        if (critWait >= 0) {
            critWait++;
            boolean falling = !this.isOnGround() && this.getVelocity().y < -0.02;
            if (!inRange || critWait > 16) {
                critWait = -1;
                attackNow = ready;
            } else {
                attackNow = ready && falling;
            }
        } else if (ready && this.isOnGround() && this.random.nextDouble() < p.jumpCritChance) {
            Vec3d cv = this.getVelocity();
            this.setVelocity(cv.x, 0.42, cv.z);
            critWait = 0;
            attackNow = false;
        }

        if (attackNow) {
            critWait = -1;
            attack(sw, target, p, charge);
        }
    }

    private void attack(ServerWorld sw, PlayerEntity target, BotProfile p, float charge) {
        sinceAttack = 0;
        this.swingHand(Hand.MAIN_HAND);
        if (this.random.nextDouble() > p.hitChance) return; // missed swing

        boolean crit = !this.isOnGround() && this.getVelocity().y < 0 && charge > 0.9f;
        float dmg = (float) (4 + MathHelper.clamp(p.weaponTier, 0, 4));
        dmg *= 0.2f + charge * charge * 0.8f;
        if (crit) dmg *= 1.5f;

        boolean hit = target.damage(sw, sw.getDamageSources().mobAttack(this), dmg);
        if (!hit) return;

        if (crit) {
            sw.spawnParticles(ParticleTypes.CRIT, target.getX(), target.getBodyY(0.5), target.getZ(),
                    8, 0.3, 0.3, 0.3, 0.1);
        }
        if (this.isSprinting() && sprintBonusIn <= 0 && charge > 0.9f) {
            float yawRad = this.getYaw() * 0.017453292f;
            target.takeKnockback(0.5, MathHelper.sin(yawRad), -MathHelper.cos(yawRad));
            boolean tap = this.random.nextDouble() < p.wTapChance;
            if (tap) {
                wTapTicks = 2;
                sprintBonusIn = 2;
            } else {
                sprintBonusIn = 12;
            }
        }
    }
}
