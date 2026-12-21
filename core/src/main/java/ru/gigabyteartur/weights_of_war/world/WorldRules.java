package ru.gigabyteartur.weights_of_war.world;

import ru.gigabyteartur.weights_of_war.GameWorld;
import ru.gigabyteartur.weights_of_war.buildings.BuildingCore;

public final class WorldRules
{
    private final boolean towers;
    private final boolean barbarians;
    private final int[] neutralCounts;
    private final int[] waveCounts;
    private final int coreHealth;
    private final int startGold;
    private final float goldPerSecond;
    private final float productionCooldown;

    private WorldRules(boolean towers, boolean barbarians, int[] neutralCounts, int[] waveCounts,
                       int coreHealth, int startGold, float goldPerSecond, float productionCooldown)
    {
        this.towers = towers;
        this.barbarians = barbarians;
        this.neutralCounts = neutralCounts.clone();
        this.waveCounts = waveCounts.clone();
        this.coreHealth = coreHealth;
        this.startGold = startGold;
        this.goldPerSecond = goldPerSecond;
        this.productionCooldown = productionCooldown;
    }

    public static WorldRules Standard()
    {
        return new WorldRules(true, true, new int[]{GameWorld.GOLD_MINE_COUNT, GameWorld.LIFE_WELL_COUNT,
                GameWorld.BALLISTA_COUNT, GameWorld.MEDICAL_TENT_COUNT, GameWorld.OUTPOST_COUNT,
                GameWorld.ENGINEERS_WORKSHOP_COUNT}, new int[]{BuildingCore.SWORDMEN_COUNT,
                BuildingCore.ARCHERS_COUNT, BuildingCore.SHIELDMEN_COUNT, BuildingCore.PRIESTS_COUNT,
                BuildingCore.SCOUTS_COUNT}, BuildingCore.DEFAULT_MAX_HEALTH, BuildingCore.START_GOLD,
                0f, BuildingCore.PRODUCTION_COOLDOWN);
    }

    public WorldRules WithTowers(boolean enabled)
    {
        return new WorldRules(enabled, barbarians, neutralCounts, waveCounts, coreHealth, startGold,
                goldPerSecond, productionCooldown);
    }

    public WorldRules WithBarbarians(boolean enabled)
    {
        return new WorldRules(towers, enabled, neutralCounts, waveCounts, coreHealth, startGold,
                goldPerSecond, productionCooldown);
    }

    public WorldRules WithNeutralCounts(int mines, int wells, int ballistas, int tents, int outposts, int workshops)
    {
        return new WorldRules(towers, barbarians, new int[]{mines, wells, ballistas, tents, outposts, workshops},
                waveCounts, coreHealth, startGold, goldPerSecond, productionCooldown);
    }

    public WorldRules WithWaveCounts(int swordmen, int archers, int shieldmen, int priests, int scouts)
    {
        return new WorldRules(towers, barbarians, neutralCounts,
                new int[]{swordmen, archers, shieldmen, priests, scouts}, coreHealth, startGold,
                goldPerSecond, productionCooldown);
    }

    public WorldRules WithEconomy(int gold, float income, float cooldown)
    {
        return new WorldRules(towers, barbarians, neutralCounts, waveCounts, coreHealth, gold, income, cooldown);
    }

    public WorldRules WithCoreHealth(int health)
    {
        return new WorldRules(towers, barbarians, neutralCounts, waveCounts, health, startGold,
                goldPerSecond, productionCooldown);
    }

    public boolean hasTowers() { return towers; }
    public boolean hasBarbarians() { return barbarians; }
    public int getNeutralCount(int index) { return neutralCounts[index]; }
    public int getWaveCount(int index) { return waveCounts[index]; }
    public int getCoreHealth() { return coreHealth; }
    public int getStartGold() { return startGold; }
    public float getGoldPerSecond() { return goldPerSecond; }
    public float getProductionCooldown() { return productionCooldown; }
}
