package com.example.tickboost;

import net.minecraft.client.Minecraft;
import net.minecraft.util.Timer;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.ReflectionHelper;

public class ClientTimerBoost {
    private boolean applied = false;

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent e) {
        if (applied) return;
        try {
            Minecraft mc = Minecraft.getMinecraft();
            Timer timer = ReflectionHelper.getPrivateValue(Minecraft.class, mc, "timer", "field_71428_T");
            ReflectionHelper.setPrivateValue(Timer.class, timer,
                    1000.0F / (20.0F * TickBoost.multiplier), "tickLength", "field_194149_e");
        } catch (Exception ex) {
            ex.printStackTrace();
        }
        applied = true;
    }
}
