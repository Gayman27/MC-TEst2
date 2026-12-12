package com.example.tickguard;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.IEntityOwnable;
import net.minecraft.entity.IMerchant;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.item.EntityXPOrb;
import net.minecraft.entity.monster.IMob;
import net.minecraft.entity.passive.EntityAnimal;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.management.PlayerList;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.GameRules;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.event.entity.EntityJoinWorldEvent;
import net.minecraftforge.event.entity.living.LivingSpawnEvent;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.eventhandler.Event;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class Governor {
    public static volatile int level = 0;
    public static volatile double avgMs = 0;

    private static final String FROZEN = "tickguard_frozen";

    private long startNs, tickCount;
    private int calm;
    private int origView = -1;
    private String origRandom = null;
    private final Map<Integer, Integer> mobCounts = new ConcurrentHashMap<>();

    private static class Cand {
        final EntityLiving m; final double d;
        Cand(EntityLiving m, double d) { this.m = m; this.d = d; }
    }

    // ---------- tick monitoring ----------

    @SubscribeEvent
    public void onServerTick(TickEvent.ServerTickEvent e) {
        if (!Config.enabled) return;
        if (e.phase == TickEvent.Phase.START) { startNs = System.nanoTime(); return; }
        double ms = (System.nanoTime() - startNs) / 1.0e6;
        double alpha = 2.0 / (Config.window + 1);
        avgMs = avgMs == 0 ? ms : avgMs + (ms - avgMs) * alpha;
        if (++tickCount % Config.checkInterval != 0) return;
        MinecraftServer server = FMLCommonHandler.instance().getMinecraftServerInstance();
        if (server == null) return;
        evaluate(server);
        if (level > 0) enforce();
    }

    private int levelFor(double ms, double factor) {
        if (ms >= Config.criticalMs * factor) return 3;
        if (ms >= Config.heavyMs * factor) return 2;
        if (ms >= Config.warnMs * factor) return 1;
        return 0;
    }

    private void evaluate(MinecraftServer server) {
        int up = levelFor(avgMs, 1.0);
        int down = levelFor(avgMs, 0.85); // hysteresis so we don't flap
        int old = level;
        if (up > level) { level = up; calm = 0; }
        else if (down < level) { if (++calm >= Config.recoverChecks) { level--; calm = 0; } }
        else calm = 0;
        if (level != old) onLevelChange(server, old);
    }

    private void onLevelChange(MinecraftServer server, int old) {
        if (Config.logChanges)
            TickGuard.log.info("TickGuard level {} -> {} (avg tick {} ms)", old, level, String.format("%.1f", avgMs));
        applyViewDistance(server);
        applyRandomTick();
        if (level == 0) restoreAll();
    }

    // ---------- global throttles ----------

    private void applyViewDistance(MinecraftServer server) {
        PlayerList pl = server.getPlayerList();
        if (pl == null) return;
        if (origView < 0) origView = pl.getViewDistance();
        int target = origView;
        if (level >= 3) target = Math.min(origView, Config.minViewDistance);
        else if (level == 2) target = Math.min(origView, Math.max(Config.minViewDistance, 8));
        if (pl.getViewDistance() != target) pl.setViewDistance(target);
        if (level == 0) origView = -1;
    }

    private void applyRandomTick() {
        for (WorldServer w : DimensionManager.getWorlds()) {
            GameRules gr = w.getGameRules();
            if (origRandom == null) origRandom = gr.getString("randomTickSpeed");
            String target = origRandom;
            if (level >= 2) {
                try { target = String.valueOf(Math.min(Integer.parseInt(origRandom), 1)); }
                catch (NumberFormatException ignored) { }
            }
            if (!target.equals(gr.getString("randomTickSpeed"))) gr.setOrCreateGameRule("randomTickSpeed", target);
        }
        if (level == 0) origRandom = null;
    }

    // ---------- per-entity load shedding ----------

    private static boolean isProtected(EntityLiving m) {
        return m.hasCustomName() || m.getLeashed() || m.isRiding() || m.isBeingRidden() || !m.isNonBoss()
                || m instanceof IMerchant
                || (m instanceof IEntityOwnable && ((IEntityOwnable) m).getOwnerId() != null);
    }

    private static boolean cullable(EntityLiving m) {
        return m instanceof IMob || (Config.cullAnimals && m instanceof EntityAnimal);
    }

    private static double nearestSq(Entity e, List<EntityPlayer> players) {
        double best = Double.MAX_VALUE;
        for (EntityPlayer p : players) best = Math.min(best, e.getDistanceSq(p));
        return best;
    }

    private static void thaw(EntityLiving m) {
        m.setNoAI(false);
        m.getEntityData().removeTag(FROZEN);
    }

    private void enforce() {
        double freezeSq = (double) Config.freezeDistance * Config.freezeDistance;
        double thawSq = freezeSq * 0.56; // thaw at ~75% of freeze distance
        for (WorldServer w : DimensionManager.getWorlds()) {
            List<Entity> snapshot = new ArrayList<>(w.loadedEntityList);
            List<EntityPlayer> players = new ArrayList<>(w.playerEntities);
            List<EntityItem> items = new ArrayList<>();
            List<EntityXPOrb> orbs = new ArrayList<>();
            Map<Long, List<Cand>> perChunk = new HashMap<>();
            int mobs = 0;

            for (Entity e : snapshot) {
                if (e.isDead) continue;
                if (e instanceof EntityItem) items.add((EntityItem) e);
                else if (e instanceof EntityXPOrb) orbs.add((EntityXPOrb) e);
                else if (e instanceof EntityLiving) {
                    EntityLiving m = (EntityLiving) e;
                    mobs++;
                    if (level < 2 || isProtected(m)) continue;
                    double d = nearestSq(m, players);
                    boolean frozen = m.getEntityData().getBoolean(FROZEN);
                    if (!frozen && !m.isAIDisabled() && d > freezeSq) {
                        m.setNoAI(true);
                        m.getEntityData().setBoolean(FROZEN, true);
                    } else if (frozen && d < thawSq) {
                        thaw(m);
                    }
                    if (cullable(m)) {
                        perChunk.computeIfAbsent(ChunkPos.asLong(m.chunkCoordX, m.chunkCoordZ),
                                k -> new ArrayList<>()).add(new Cand(m, d));
                    }
                }
            }
            mobCounts.put(w.provider.getDimension(), mobs);

            // crowded chunks: remove the mobs farthest from players first
            int chunkCap = Math.max(4, Config.mobChunkCap >> (level - 2 < 0 ? 0 : level - 2));
            for (List<Cand> list : perChunk.values()) {
                if (list.size() <= chunkCap) continue;
                list.sort((a, b) -> Double.compare(b.d, a.d));
                for (int i = 0; i < list.size() - chunkCap; i++) list.get(i).m.setDead();
            }

            // items: remove oldest beyond cap
            int itemCap = Math.max(20, Config.itemCap >> (level - 1));
            if (Config.cullItems && items.size() > itemCap) {
                items.sort((a, b) -> Integer.compare(b.ticksExisted, a.ticksExisted));
                for (int i = 0; i < items.size() - itemCap; i++) items.get(i).setDead();
            }

            // xp orbs: merge extras into the newest orb so no XP is lost
            int xpCap = Math.max(10, Config.xpCap >> (level - 1));
            if (orbs.size() > xpCap) {
                orbs.sort((a, b) -> Integer.compare(b.ticksExisted, a.ticksExisted));
                EntityXPOrb keeper = orbs.get(orbs.size() - 1);
                for (int i = 0; i < orbs.size() - xpCap; i++) {
                    keeper.xpValue += orbs.get(i).xpValue;
                    orbs.get(i).setDead();
                }
            }
        }
    }

    private void restoreAll() {
        for (WorldServer w : DimensionManager.getWorlds()) {
            for (Entity e : new ArrayList<>(w.loadedEntityList)) {
                if (e instanceof EntityLiving && e.getEntityData().getBoolean(FROZEN)) thaw((EntityLiving) e);
            }
        }
    }

    // ---------- events ----------

    @SubscribeEvent
    public void onJoin(EntityJoinWorldEvent e) {
        // mobs saved while frozen get their AI back when load is normal
        if (e.getWorld().isRemote || level > 0) return;
        Entity en = e.getEntity();
        if (en instanceof EntityLiving && en.getEntityData().getBoolean(FROZEN)) thaw((EntityLiving) en);
    }

    @SubscribeEvent
    public void onCheckSpawn(LivingSpawnEvent.CheckSpawn e) {
        if (!Config.enabled || level == 0 || e.getWorld().isRemote) return;
        if (e.getSpawner() != null) return; // leave mob spawner blocks alone
        EntityLivingBase el = e.getEntityLiving();
        Integer count = mobCounts.get(e.getWorld().provider.getDimension());
        boolean overCap = count != null && count >= Config.worldMobCap;
        if (level >= 3 || (level >= 2 && el instanceof IMob) || overCap) e.setResult(Event.Result.DENY);
    }
}
