package com.example.tickboost;

import net.minecraft.world.GameRules;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.config.Configuration;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.Mod.EventHandler;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;

@Mod(modid = TickBoost.MODID, name = "Tick Boost", version = "1.0.0",
        acceptedMinecraftVersions = "[1.12.2]")
public class TickBoost {
    public static final String MODID = "tickboost";

    public static float multiplier = 1.5F;      // +50%
    public static int baseRandomTickSpeed = 3;  // vanilla default
    public static boolean boostRandomTicks = true;
    public static boolean boostClientTimer = false;

    @EventHandler
    public void preInit(FMLPreInitializationEvent e) {
        Configuration cfg = new Configuration(e.getSuggestedConfigurationFile());
        multiplier = (float) cfg.get("general", "multiplier", 1.5,
                "Tick speed multiplier. 1.5 = 50% faster.", 0.1, 10.0).getDouble();
        boostRandomTicks = cfg.getBoolean("boostRandomTicks", "general", true,
                "Scale the randomTickSpeed gamerule (crop growth, leaf decay, fire, etc). Works on servers and singleplayer.");
        boostClientTimer = cfg.getBoolean("boostClientTimer", "general", false,
                "Also speed up the client game timer (animations/movement). Can desync from the server on multiplayer - leave off there.");
        if (cfg.hasChanged()) cfg.save();
    }

    @EventHandler
    public void init(FMLInitializationEvent e) {
        MinecraftForge.EVENT_BUS.register(this);
        if (boostClientTimer && e.getSide() == Side.CLIENT) {
            MinecraftForge.EVENT_BUS.register(new ClientTimerBoost());
        }
    }

    @SubscribeEvent
    public void onWorldLoad(WorldEvent.Load e) {
        if (e.getWorld().isRemote || !boostRandomTicks) return;
        GameRules rules = e.getWorld().getGameRules();
        int value = Math.max(1, Math.round(baseRandomTickSpeed * multiplier));
        rules.setOrCreateGameRule("randomTickSpeed", String.valueOf(value));
    }
}
