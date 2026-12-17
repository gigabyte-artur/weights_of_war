package ru.gigabyteartur.weights_of_war;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ru.gigabyteartur.weights_of_war.buildings.BuildingCore;
import ru.gigabyteartur.weights_of_war.buildings.BuildingTower;
import ru.gigabyteartur.weights_of_war.commands.CommandAttackTarget;
import ru.gigabyteartur.weights_of_war.testutil.TestUnit;

import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

// Тесты золотой экономики ядра: стартовое золото, списание за волну, кулдаун
// и несписывание золота при пропуске волны из-за разрушенной башни.
public class GoldEconomyTest extends HeadlessGdxTest
{
    private static final float DT = 1f / 60f;
    private final Fraction fraction = new Fraction("Red", null);

    @BeforeEach
    public void stubGraphics()
    {
        Gdx.graphics = (Graphics) Proxy.newProxyInstance(
                Graphics.class.getClassLoader(),
                new Class<?>[]{Graphics.class},
                (proxy, method, args) ->
                {
                    if (method.getName().equals("getDeltaTime"))
                    {
                        return DT;
                    }
                    Class<?> t = method.getReturnType();
                    if (t == int.class) return 0;
                    if (t == float.class) return 0f;
                    if (t == boolean.class) return false;
                    if (t == long.class) return 0L;
                    return null;
                });
    }

    @Test
    public void coreStartsWithGoldAndCanEarnMore()
    {
        BuildingCore core = new BuildingCore(0, 0);
        assertEquals(BuildingCore.START_GOLD, core.getGold());
        core.addGold(50);
        assertEquals(BuildingCore.START_GOLD + 50, core.getGold());
    }

    @Test
    public void firstUpdateProducesWaveSpendsGoldAndArmsCooldown()
    {
        BuildingCore core = new BuildingCore(0, 0);
        core.setFraction(fraction);
        GameWorld world = new GameWorld();
        world.setGameSpeed(1f);
        world.AddUnit(core);

        core.Update(world);

        assertEquals(1, core.getGenerationNumber());
        assertEquals(BuildingCore.START_GOLD - BuildingCore.WAVE_COST, core.getGold());
        assertEquals(BuildingCore.PRODUCTION_COOLDOWN, core.getProductionCooldown(), 1e-4f);
    }

    @Test
    public void updateDoesNotProduceWhenGoldBelowWaveCost() throws Exception
    {
        BuildingCore core = new BuildingCore(0, 0);
        core.setFraction(fraction);
        SetGold(core, BuildingCore.WAVE_COST - 1);
        GameWorld world = new GameWorld();
        world.setGameSpeed(1f);
        world.AddUnit(core);

        core.Update(world);

        assertEquals(0, core.getGenerationNumber());
        assertEquals(BuildingCore.WAVE_COST - 1, core.getGold());
    }

    @Test
    public void updateDoesNotProduceAgainWhileOnCooldown() throws Exception
    {
        BuildingCore core = new BuildingCore(0, 0);
        core.setFraction(fraction);
        GameWorld world = new GameWorld();
        world.setGameSpeed(1f);
        world.AddUnit(core);

        core.Update(world);      // поколение 1, золото 500, кулдаун 10.
        SetGold(core, 2000);     // золота достаточно, но кулдаун ещё идёт.
        core.Update(world);      // кулдаун > 0 → выпуска нет.

        assertEquals(1, core.getGenerationNumber());
    }

    @Test
    public void updateProducesAgainAfterCooldownElapses() throws Exception
    {
        BuildingCore core = new BuildingCore(0, 0);
        core.setFraction(fraction);
        GameWorld world = new GameWorld();
        world.setGameSpeed(1f);
        world.AddUnit(core);

        core.Update(world);      // поколение 1, кулдаун 10.
        SetGold(core, 2000);
        world.setGameSpeed(60f); // кулдаун тает по 1 игровой секунде за кадр.
        for (int i = 0; i < 12; i++)
        {
            core.Update(world);
        }

        assertEquals(2, core.getGenerationNumber());
    }

    @Test
    public void skippedWaveDoesNotSpendGold() throws Exception
    {
        BuildingCore core = new BuildingCore(0, 0);
        core.setFraction(fraction);
        BuildingTower tower = new BuildingTower(100, 100);
        tower.setFraction(fraction);
        tower.setHealth(0);      // башня разрушена → возможен пропуск.
        GameWorld world = new GameWorld();
        world.setGameSpeed(1f);
        world.AddUnit(core);
        world.AddUnit(tower);
        SetRandom(core, 0.1);    // бросок < 0.3 → пропуск.

        core.Update(world);

        assertEquals(0, core.getGenerationNumber());
        assertEquals(BuildingCore.START_GOLD, core.getGold());   // золото не списано.
        assertEquals(BuildingCore.PRODUCTION_COOLDOWN, core.getProductionCooldown(), 1e-4f);
    }

    // Подменяет золото ядра (для теста порога списания).
    private static void SetGold(BuildingCore core, int value) throws Exception
    {
        Field field = BuildingCore.class.getDeclaredField("gold");
        field.setAccessible(true);
        field.set(core, value);
    }

    // Подменяет генератор случайных чисел ядра (для теста пропуска волны).
    private static void SetRandom(BuildingCore core, double value) throws Exception
    {
        Field field = BuildingCore.class.getDeclaredField("random");
        field.setAccessible(true);
        field.set(core, new Random()
        {
            @Override
            public double nextDouble()
            {
                return value;
            }
        });
    }

    // --- Награды за уничтожение ---

    @Test
    public void creditKillGoldAddsRewardToKillerCore()
    {
        BuildingCore core = new BuildingCore(0, 0);
        core.setFraction(fraction);
        TestUnit killer = new TestUnit(0, 0);
        killer.setFraction(fraction);
        GameWorld world = new GameWorld();
        world.AddUnit(core);
        world.AddUnit(killer);

        world.CreditKillGold(killer, BuildingCore.GOLD_REWARD_UNIT);

        assertEquals(BuildingCore.START_GOLD + BuildingCore.GOLD_REWARD_UNIT, core.getGold());
    }

    @Test
    public void creditKillGoldIsNoOpWithoutOwnCore()
    {
        TestUnit killer = new TestUnit(0, 0);
        killer.setFraction(fraction);
        GameWorld world = new GameWorld();
        world.AddUnit(killer);
        // Своего ядра нет — начислять некуда; метод не должен падать.
        world.CreditKillGold(killer, BuildingCore.GOLD_REWARD_UNIT);
        assertEquals(1, world.GetUnits().size());
    }

    @Test
    public void unitKillCreditsGoldToKillerCore()
    {
        TestUnit attacker = new TestUnit(0, 0);
        attacker.setFraction(fraction);
        attacker.setDamage(1000);
        attacker.setAttackRange(500);
        attacker.setSightRange(1000);

        TestUnit enemy = new TestUnit(30, 0);
        enemy.setFraction(new Fraction("Blue", null));
        enemy.setHealth(10);

        BuildingCore attackerCore = new BuildingCore(0, 300);
        attackerCore.setFraction(fraction);

        GameWorld world = new GameWorld();
        world.setGameSpeed(1f);
        world.AddUnit(attackerCore);
        world.AddUnit(attacker);
        world.AddUnit(enemy);
        world.UpdateFogOfWar();

        new CommandAttackTarget(enemy).Execute(attacker, world);

        assertTrue(enemy.IsDead());
        // Число литеральное, а не ссылка на константу: награда — часть баланса, и её
        // правка должна требовать правки теста, а не проходить незамеченной.
        assertEquals(BuildingCore.START_GOLD + 40, attackerCore.getGold());
    }

    @Test
    public void towerDestroyalCreditsGoldToKillerCore()
    {
        TestUnit attacker = new TestUnit(0, 0);
        attacker.setFraction(fraction);
        attacker.setDamage(1000);
        attacker.setAttackRange(500);
        attacker.setSightRange(1000);

        BuildingTower tower = new BuildingTower(30, 0);
        tower.setFraction(new Fraction("Blue", null));
        tower.setHealth(10);

        BuildingCore attackerCore = new BuildingCore(0, 300);
        attackerCore.setFraction(fraction);

        GameWorld world = new GameWorld();
        world.setGameSpeed(1f);
        world.AddUnit(attackerCore);
        world.AddUnit(attacker);
        world.AddUnit(tower);
        world.UpdateFogOfWar();

        new CommandAttackTarget(tower).Execute(attacker, world);

        assertTrue(tower.IsDead());
        assertEquals(BuildingCore.START_GOLD + BuildingCore.GOLD_REWARD_TOWER, attackerCore.getGold());
    }

    @Test
    public void coreDestroyalCreditsGoldToKillerCore()
    {
        TestUnit attacker = new TestUnit(0, 0);
        attacker.setFraction(fraction);
        attacker.setDamage(1000);
        attacker.setAttackRange(500);
        attacker.setSightRange(1000);

        BuildingCore enemyCore = new BuildingCore(30, 0);
        enemyCore.setFraction(new Fraction("Blue", null));
        enemyCore.setHealth(10);

        BuildingCore attackerCore = new BuildingCore(0, 300);
        attackerCore.setFraction(fraction);

        GameWorld world = new GameWorld();
        world.setGameSpeed(1f);
        world.AddUnit(attackerCore);
        world.AddUnit(attacker);
        world.AddUnit(enemyCore);
        world.UpdateFogOfWar();

        new CommandAttackTarget(enemyCore).Execute(attacker, world);

        assertTrue(enemyCore.IsDead());
        assertEquals(BuildingCore.START_GOLD + BuildingCore.GOLD_REWARD_CORE, attackerCore.getGold());
    }
}