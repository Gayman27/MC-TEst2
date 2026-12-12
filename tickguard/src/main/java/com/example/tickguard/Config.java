package com.example.tickguard;

import net.minecraftforge.common.config.Configuration;
import java.io.File;

public class Config {
    public static boolean enabled = true;
    public static boolean logChanges = true;
    public static int window = 60;            // ticks in the moving average
    public static int checkInterval = 20;     // ticks between evaluations
    public static int recoverChecks = 10;     // calm checks before stepping down a level
    public static double warnMs = 42, heavyMs = 48, criticalMs = 55;
    public static int itemCap = 300, xpCap = 100;
    public static int mobChunkCap = 24, worldMobCap = 400;
    public static int freezeDistance = 48, minViewDistance = 6;
    public static boolean cullItems = true, cullAnimals = false;

    public static void load(File f) {
        Configuration c = new Configuration(f);
        String g = "general";
        enabled = c.getBoolean("enabled", g, true, "Master switch.");
        logChanges = c.getBoolean("logChanges", g, true, "Log level changes to the server log.");
        window = c.getInt("averageWindowTicks", g, 60, 10, 600, "Moving-average window for tick time.");
        checkInterval = c.getInt("checkIntervalTicks", g, 20, 5, 200, "Ticks between load checks / enforcement.");
        recoverChecks = c.getInt("recoverChecks", g, 10, 1, 100, "Consecutive calm checks before relaxing one level.");
        warnMs = c.get(g, "level1Ms", 42.0, "Avg tick ms to enter level 1 (item/xp caps, spawn limit). 50ms = 20 TPS.").getDouble();
        heavyMs = c.get(g, "level2Ms", 48.0, "Avg tick ms to enter level 2 (freeze far mobs, cull crowds, randomTickSpeed 1, no hostile spawns).").getDouble();
        criticalMs = c.get(g, "level3Ms", 55.0, "Avg tick ms to enter level 3 (min view distance, no natural spawns, tighter caps).").getDouble();
        itemCap = c.getInt("itemCap", g, 300, 20, 5000, "Max item entities per dimension at level 1 (halves each level).");
        xpCap = c.getInt("xpOrbCap", g, 100, 10, 2000, "Max XP orbs per dimension at level 1 (excess is merged, XP is kept).");
        mobChunkCap = c.getInt("mobsPerChunk", g, 24, 4, 200, "Max cullable mobs per chunk at level 2 (halves at level 3).");
        worldMobCap = c.getInt("worldMobCap", g, 400, 50, 5000, "Deny natural spawns when a dimension has this many mobs.");
        freezeDistance = c.getInt("freezeDistance", g, 48, 16, 256, "Mobs farther than this from every player get AI disabled at level 2+.");
        minViewDistance = c.getInt("minViewDistance", g, 6, 3, 16, "View distance used at level 3.");
        cullItems = c.getBoolean("cullItems", g, true, "Remove oldest items when over cap.");
        cullAnimals = c.getBoolean("cullAnimals", g, false, "Also cull crowded passive animals (hostiles are always cullable).");
        if (c.hasChanged()) c.save();
    }
}
