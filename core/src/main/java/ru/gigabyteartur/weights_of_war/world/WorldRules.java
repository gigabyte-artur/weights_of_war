package ru.gigabyteartur.weights_of_war.world;

import ru.gigabyteartur.weights_of_war.GameWorld;
import ru.gigabyteartur.weights_of_war.buildings.BuildingCore;
import ru.gigabyteartur.weights_of_war.units.BattleUnitCommon;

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
    private final float healthRegenPerSecond;
    private final boolean interruptOrdersOnThreat;
    private final float attackedRegenDivisor;
    private final float woundedSpeedMultiplier;

    private WorldRules(boolean towers, boolean barbarians, int[] neutralCounts, int[] waveCounts,
                       int coreHealth, int startGold, float goldPerSecond, float productionCooldown,
                       float healthRegenPerSecond, boolean interruptOrdersOnThreat,
                       float attackedRegenDivisor, float woundedSpeedMultiplier)
    {
        this.towers = towers;
        this.barbarians = barbarians;
        this.neutralCounts = neutralCounts.clone();
        this.waveCounts = waveCounts.clone();
        this.coreHealth = coreHealth;
        this.startGold = startGold;
        this.goldPerSecond = goldPerSecond;
        this.productionCooldown = productionCooldown;
        this.healthRegenPerSecond = healthRegenPerSecond;
        this.interruptOrdersOnThreat = interruptOrdersOnThreat;
        this.attackedRegenDivisor = attackedRegenDivisor;
        this.woundedSpeedMultiplier = woundedSpeedMultiplier;
    }

    public static WorldRules Standard()
    {
        return new WorldRules(true, true, new int[]{GameWorld.GOLD_MINE_COUNT, GameWorld.LIFE_WELL_COUNT,
                GameWorld.BALLISTA_COUNT, GameWorld.MEDICAL_TENT_COUNT, GameWorld.OUTPOST_COUNT,
                GameWorld.ENGINEERS_WORKSHOP_COUNT, GameWorld.CANNON_COUNT}, new int[]{BuildingCore.SWORDMEN_COUNT,
                BuildingCore.ARCHERS_COUNT, BuildingCore.SHIELDMEN_COUNT, BuildingCore.PRIESTS_COUNT,
                BuildingCore.SCOUTS_COUNT}, BuildingCore.DEFAULT_MAX_HEALTH, BuildingCore.START_GOLD,
                BuildingCore.GOLD_INCOME_PER_MINUTE / 60f, BuildingCore.PRODUCTION_COOLDOWN,
                BattleUnitCommon.HEALTH_REGEN_PER_SECOND, true, 1f, 1f);
    }

    public WorldRules WithTowers(boolean enabled)
    {
        return new WorldRules(enabled, barbarians, neutralCounts, waveCounts, coreHealth, startGold,
                goldPerSecond, productionCooldown, healthRegenPerSecond, interruptOrdersOnThreat,
                attackedRegenDivisor, woundedSpeedMultiplier);
    }

    public WorldRules WithBarbarians(boolean enabled)
    {
        return new WorldRules(towers, enabled, neutralCounts, waveCounts, coreHealth, startGold,
                goldPerSecond, productionCooldown, healthRegenPerSecond, interruptOrdersOnThreat,
                attackedRegenDivisor, woundedSpeedMultiplier);
    }

    public WorldRules WithNeutralCounts(int mines, int wells, int ballistas, int tents, int outposts, int workshops,
                                        int cannons)
    {
        return new WorldRules(towers, barbarians, new int[]{mines, wells, ballistas, tents, outposts, workshops,
                cannons},
                waveCounts, coreHealth, startGold, goldPerSecond, productionCooldown, healthRegenPerSecond,
                interruptOrdersOnThreat, attackedRegenDivisor, woundedSpeedMultiplier);
    }

    public WorldRules WithWaveCounts(int swordmen, int archers, int shieldmen, int priests, int scouts)
    {
        return new WorldRules(towers, barbarians, neutralCounts,
                new int[]{swordmen, archers, shieldmen, priests, scouts}, coreHealth, startGold,
                goldPerSecond, productionCooldown, healthRegenPerSecond, interruptOrdersOnThreat,
                attackedRegenDivisor, woundedSpeedMultiplier);
    }

    public WorldRules WithEconomy(int gold, float income, float cooldown)
    {
        return new WorldRules(towers, barbarians, neutralCounts, waveCounts, coreHealth, gold, income, cooldown,
                healthRegenPerSecond, interruptOrdersOnThreat, attackedRegenDivisor, woundedSpeedMultiplier);
    }

    // Пассивный доход ядра в игровую секунду, независимый от убийств и золотых шахт.
    // В дуэльных мирах без шахт он не даёт экономике встать, если юниты не успевают
    // подраться и золото с убийств не приходит.
    public WorldRules WithGoldIncome(float incomePerSecond)
    {
        return new WorldRules(towers, barbarians, neutralCounts, waveCounts, coreHealth, startGold,
                incomePerSecond, productionCooldown, healthRegenPerSecond, interruptOrdersOnThreat,
                attackedRegenDivisor, woundedSpeedMultiplier);
    }

    public WorldRules WithCoreHealth(int health)
    {
        return new WorldRules(towers, barbarians, neutralCounts, waveCounts, health, startGold,
                goldPerSecond, productionCooldown, healthRegenPerSecond, interruptOrdersOnThreat,
                attackedRegenDivisor, woundedSpeedMultiplier);
    }

    // Базовая скорость восстановления здоровья юнитов фракции (HP/сек) до множителя палаток.
    public WorldRules WithHealthRegen(float regenPerSecond)
    {
        return new WorldRules(towers, barbarians, neutralCounts, waveCounts, coreHealth, startGold,
                goldPerSecond, productionCooldown, regenPerSecond, interruptOrdersOnThreat,
                attackedRegenDivisor, woundedSpeedMultiplier);
    }

    // Сжигают ли приказы юнита событиями угрозы (удар по юниту, враг в радиусе атаки).
    // true — обычное поведение игры; false — приказ живёт до истечения срока 5–10 секунд
    // (стенд отступления: механика не отменяет решение сети, решение остаётся за сетью).
    public WorldRules WithOrderInterrupts(boolean enabled)
    {
        return new WorldRules(towers, barbarians, neutralCounts, waveCounts, coreHealth, startGold,
                goldPerSecond, productionCooldown, healthRegenPerSecond, enabled,
                attackedRegenDivisor, woundedSpeedMultiplier);
    }

    // Во сколько раз слабее реген, пока юнит под атакой (сигнал «под атакой» не затух).
    // 1 — реген не зависит от боя (обычный мир и прежние стенды); 3 — стенд режима 10:
    // держать бой в критическом состоянии дороже, дезэнгейджить выгоднее.
    public WorldRules WithAttackedRegenDivisor(float divisor)
    {
        return new WorldRules(towers, barbarians, neutralCounts, waveCounts, coreHealth, startGold,
                goldPerSecond, productionCooldown, healthRegenPerSecond, interruptOrdersOnThreat,
                divisor, woundedSpeedMultiplier);
    }

    // Множитель скорости юнитов ниже WOUNDED_HEALTH_FRACTION HP. 1 — без изменений;
    // 1.5 — раненый может реально разорвать контакт с тем же по скорости преследователем.
    public WorldRules WithWoundedSpeed(float multiplier)
    {
        return new WorldRules(towers, barbarians, neutralCounts, waveCounts, coreHealth, startGold,
                goldPerSecond, productionCooldown, healthRegenPerSecond, interruptOrdersOnThreat,
                attackedRegenDivisor, multiplier);
    }

    public boolean hasTowers() { return towers; }
    public boolean hasBarbarians() { return barbarians; }
    public int getNeutralCount(int index) { return neutralCounts[index]; }
    public int getWaveCount(int index) { return waveCounts[index]; }
    public int getCoreHealth() { return coreHealth; }
    public int getStartGold() { return startGold; }
    public float getGoldPerSecond() { return goldPerSecond; }
    public float getProductionCooldown() { return productionCooldown; }
    public float getHealthRegenPerSecond() { return healthRegenPerSecond; }
    public boolean isInterruptOrdersOnThreat() { return interruptOrdersOnThreat; }
    public float getAttackedRegenDivisor() { return attackedRegenDivisor; }
    public float getWoundedSpeedMultiplier() { return woundedSpeedMultiplier; }
}