package com.example.tickguard;

import net.minecraft.command.CommandBase;
import net.minecraft.command.ICommandSender;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.text.TextComponentString;

public class TickGuardCommand extends CommandBase {
    @Override public String getName() { return "tickguard"; }
    @Override public String getUsage(ICommandSender s) { return "/tickguard"; }
    @Override public int getRequiredPermissionLevel() { return 0; }
    @Override public boolean checkPermission(MinecraftServer server, ICommandSender sender) { return true; }

    @Override
    public void execute(MinecraftServer server, ICommandSender sender, String[] args) {
        double ms = Governor.avgMs;
        double tps = ms <= 50 ? 20.0 : 1000.0 / ms;
        sender.sendMessage(new TextComponentString(String.format(
                "TickGuard: level %d | avg tick %.1f ms | ~%.1f TPS", Governor.level, ms, tps)));
    }
}
