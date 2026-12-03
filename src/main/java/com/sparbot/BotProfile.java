package com.sparbot;

/**
 * One skill level. Every field is public so it can be edited in config/sparbot.json
 * or live with: /sparbot set <level> <field> <value>
 *
 * Times are in milliseconds, but Minecraft runs at 20 ticks/second, so the real
 * resolution is 50 ms. Values are rounded to the nearest tick.
 */
public class BotProfile {
    public String displayName = "Bot";

    // Gear: 0 wood/none, 1 stone/leather, 2 iron, 3 diamond, 4 netherite
    public int weaponTier = 3;
    public int armorTier = 3;
    public double maxHealth = 20.0;

    // Human-like timing
    public int reactionMs = 200;          // delay before the first swing once you enter range
    public double cps = 6.0;              // hard cap on swings per second
    public double cooldownDiscipline = 0.85; // 0 = spam clicks, 1 = only swings at full charge

    // Aim
    public double aimAccuracy = 0.9;      // 0..1
    public double aimJitterDeg = 3.0;     // base random aim error in degrees
    public double turnSpeedDeg = 35.0;    // max head turn per tick
    public double reach = 3.0;            // blocks
    public double hitChance = 0.9;        // chance a swing actually connects

    // Movement / tricks
    public double speedMultiplier = 1.0;
    public double strafeChance = 0.6;     // chance to strafe at each decision
    public int strafeSwitchMs = 600;      // how often it re-decides strafing
    public double jumpCritChance = 0.5;   // chance to jump and hit while falling (crit)
    public double wTapChance = 0.5;       // chance to W-tap after a hit (sprint knockback)
}
