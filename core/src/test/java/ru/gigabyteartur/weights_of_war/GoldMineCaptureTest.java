package ru.gigabyteartur.weights_of_war;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ru.gigabyteartur.weights_of_war.buildings.BattleBuildingCommon;
import ru.gigabyteartur.weights_of_war.buildings.BuildingCore;
import ru.gigabyteartur.weights_of_war.buildings.BuildingGoldMine;
import ru.gigabyteartur.weights_of_war.commands.CommandAttackTarget;
import ru.gigabyteartur.weights_of_war.testutil.TestUnit;
import ru.gigabyteartur.weights_of_war.units.BattleUnitCommon;
import ru.gigabyteartur.weights_of_war.units.UnitSwordman;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

// Захват золотой шахты через бой: ноль здоровья меняет владельца, здание не исчезает,
// золотой награды нет, но есть приспособленность, и нейтральная шахта видна ИИ как
// вражеское здание без правок поиска целей.
public class GoldMineCaptureTest extends HeadlessGdxTest
{
    private static final float DT = 1f / 60f;
    private final Fraction red = new Fraction("Red", null);
    private final Fraction blue = new Fraction("Blue", null);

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

    // Урон 1000/сек при gameSpeed 1 и кадре 1/60 — 16 единиц за вызов Execute.
    @Test
    public void drivingMineToZeroCapturesItInsteadOfDestroying()
    {
        TestUnit attacker = attackerAt(0, 0, red);
        BuildingGoldMine mine = mineAt(30, 0);
        mine.setInitialHealth(10);
        BuildingCore attackerCore = coreAt(0, 300, red);
        GameWorld world = worldOf(attackerCore, attacker, mine);

        new CommandAttackTarget(mine).Execute(attacker, world);

        assertEquals(red, mine.getFraction(), "шахта перешла к фракции атакующего");
        assertEquals(BuildingGoldMine.DEFAULT_MAX_HEALTH, mine.getHealth(), "здание встаёт с полным здоровьем");
        assertFalse(mine.IsDead());
        assertTrue(world.GetUnits().contains(mine), "шахта не удаляется из мира");
    }

    // Захват золота не приносит: платит только сама шахта, и только после захвата.
    @Test
    public void captureGivesNoGoldRewardButGrantsFitness()
    {
        TestUnit attacker = attackerAt(0, 0, red);
        BuildingGoldMine mine = mineAt(30, 0);
        mine.setInitialHealth(10);
        BuildingCore attackerCore = coreAt(0, 300, red);
        GameWorld world = worldOf(attackerCore, attacker, mine);

        new CommandAttackTarget(mine).Execute(attacker, world);

        assertEquals(BuildingCore.START_GOLD, attackerCore.getGold());
        // Фит = разовый бонус за захват + фит за нанесённый урон (16 = (int)(1000 * 1/60)).
        assertEquals(BattleUnitCommon.CAPTURE_FIT_BONUS + 16, attacker.getFit());
    }

    // После захвата шахта перестаёт быть врагом своим: приказ на неё срывается сам.
    @Test
    public void capturedMineStopsBeingEnemyOfCapturer()
    {
        TestUnit attacker = attackerAt(0, 0, red);
        BuildingGoldMine mine = mineAt(30, 0);
        mine.setInitialHealth(10);
        GameWorld world = worldOf(coreAt(0, 300, red), attacker, mine);
        CommandAttackTarget order = new CommandAttackTarget(mine);

        order.Execute(attacker, world);

        assertFalse(attacker.IsEnemy(mine));
        assertTrue(order.Execute(attacker, world), "приказ завершается: цель больше не враг");
    }

    // Чужая фракция отбивает шахту тем же способом и получает её доход.
    // Отбитие случается после того, как защита захвата истекла.
    @Test
    public void enemyCanRecaptureMineAndIncomeFollowsOwner()
    {
        BuildingGoldMine mine = mineAt(30, 0);
        BuildingCore redCore = coreAt(0, 300, red);
        BuildingCore blueCore = coreAt(0, 600, blue);
        TestUnit redAttacker = attackerAt(0, 0, red);
        TestUnit blueAttacker = attackerAt(60, 0, blue);
        GameWorld world = worldOf(redCore, blueCore, mine, redAttacker, blueAttacker);

        mine.Capture(red);
        // Защита захвата истекает до ответного удара: мир без ядра, чтобы доход
        // шахты за время ожидания никому не начислялся.
        expireCaptureProtection(mine);
        mine.setInitialHealth(10);
        new CommandAttackTarget(mine).Execute(blueAttacker, world);

        assertEquals(blue, mine.getFraction());
        assertEquals(BuildingGoldMine.DEFAULT_MAX_HEALTH, mine.getHealth());

        world.setGameSpeed(6f);
        for (int tick = 0; tick < 10; tick++)
        {
            mine.Update(world);
        }

        assertEquals(BuildingCore.START_GOLD + BuildingGoldMine.GOLD_PER_SECOND, blueCore.getGold());
        assertEquals(BuildingCore.START_GOLD, redCore.getGold(), "прежний владелец больше не получает золото");
    }

    // Свежезахваченная шахта неуязвима 30 игровых секунд: удар врага не наносит
    // урона и не даёт приспособленности — у нового владельца есть время на оборону.
    @Test
    public void capturedMineIsInvulnerableForThirtyGameSeconds()
    {
        BuildingGoldMine mine = mineAt(30, 0);
        mine.Capture(red);
        TestUnit blueAttacker = attackerAt(60, 0, blue);
        GameWorld world = worldOf(coreAt(0, 300, blue), blueAttacker, mine);

        new CommandAttackTarget(mine).Execute(blueAttacker, world);

        assertEquals(BuildingGoldMine.DEFAULT_MAX_HEALTH, mine.getHealth(), "удар поглощён защитой");
        assertEquals(0, blueAttacker.getFit(), "за урон по неуязвимой шахте приспособленности нет");
    }

    // Через 30 игровых секунд защита истекает и шахта снова принимает удар.
    @Test
    public void mineTakesDamageAgainAfterProtectionExpires()
    {
        BuildingGoldMine mine = mineAt(30, 0);
        mine.Capture(red);
        expireCaptureProtection(mine);

        TestUnit blueAttacker = attackerAt(60, 0, blue);
        GameWorld world = worldOf(coreAt(0, 300, blue), blueAttacker, mine);
        new CommandAttackTarget(mine).Execute(blueAttacker, world);

        assertEquals(BuildingGoldMine.DEFAULT_MAX_HEALTH - 16, mine.getHealth(),
                "удар прошёл: 16 = (int)(1000 * 1/60)");
    }

    // Прогоняет таймер защиты захвата до нуля: 60 кадров скорости 60 — это
    // одна игровая секунда за кадр, с запасом покрывает CAPTURE_PROTECTION_TIME.
    // Мир без ядра: начисление дохода шахты за время ожидания не происходит.
    private void expireCaptureProtection(BuildingGoldMine mine)
    {
        GameWorld timerWorld = new GameWorld();
        timerWorld.setGameSpeed(60f);
        for (int tick = 0; tick <= 30; tick++)
        {
            mine.Update(timerWorld);
        }
    }

    // Нейтральная шахта — враг всем через команду (team == null), поэтому ни поиск целей,
    // ни приказ «Целится в здание», ни туман войны правок не требуют.
    @Test
    public void neutralMineIsAnEnemyBuildingForEveryFraction()
    {
        GameWorld world = new GameWorld();
        world.InitTeams(true, new Random(7));
        BuildingGoldMine mine = findMine(world, 0);
        UnitSwordman unit = new UnitSwordman(mine.getX(), mine.getY());
        unit.setFraction(red);
        unit.setSightRange(1000);
        world.AddUnit(unit);
        world.UpdateFogOfWar();

        assertTrue(unit.IsEnemy(mine), "нейтральная шахта — враг любой фракции");
        BattleBuildingCommon target = world.FindNearestEnemyBuilding(unit);
        assertSame(mine, target, "шахта выбирается целью наравне с чужими зданиями");
    }

    // Мечник получает приспособленность за захват — иначе сети не за что учиться идти на шахту.
    @Test
    public void swordmanRewardsCaptureFitness()
    {
        UnitSwordman swordman = new UnitSwordman(0, 0);

        swordman.IncreaseFit(BattleUnitCommon.CAPTURE_FIT_BONUS, BattleUnitCommon.FitType.CAPTURED_BUILDING);

        assertEquals(BattleUnitCommon.CAPTURE_FIT_BONUS, swordman.getFit());
    }

    // Захват случается в середине тика: у сослуживцев, чья очередь дойдёт позже, приказ
    // на шахту снимается сразу же. Иначе юнит стоял бы с атакой на своё здание — проверка
    // лояльности срабатывает только когда команда доходит до выполнения.
    @Test
    public void captureReleasesAllyOrdersButKeepsEnemySiege()
    {
        TestUnit capturer = attackerAt(0, 0, red);
        TestUnit ally = attackerAt(20, 0, red);
        TestUnit enemy = attackerAt(40, 0, blue);
        BuildingGoldMine mine = mineAt(30, 0);
        mine.setInitialHealth(10);
        GameWorld world = worldOf(coreAt(0, 300, red), coreAt(0, 600, blue), capturer, ally, enemy, mine);
        ally.AddCommand(new CommandAttackTarget(mine));
        ally.setTargetObject(mine);
        enemy.AddCommand(new CommandAttackTarget(mine));

        new CommandAttackTarget(mine).Execute(capturer, world);

        assertFalse(ally.GetCurrentCommand() instanceof CommandAttackTarget,
                "приказ союзника бить ставшую своей шахту снят");
        assertNull(ally.getTargetObject(), "выбранная цель тоже сброшена");
        assertTrue(enemy.GetCurrentCommand() instanceof CommandAttackTarget,
                "чужой штурм продолжается: шахта для синих остаётся врагом");
    }

    private TestUnit attackerAt(int x, int y, Fraction fraction)
    {
        TestUnit attacker = new TestUnit(x, y);
        attacker.setFraction(fraction);
        attacker.setDamage(1000);
        attacker.setAttackRange(500);
        attacker.setSightRange(1000);
        return attacker;
    }

    private BuildingGoldMine mineAt(int x, int y)
    {
        BuildingGoldMine mine = new BuildingGoldMine(x, y);
        mine.setFraction(GameWorld.NEUTRAL_FRACTION);
        return mine;
    }

    private BuildingCore coreAt(int x, int y, Fraction fraction)
    {
        BuildingCore core = new BuildingCore(x, y);
        core.setFraction(fraction);
        return core;
    }

    private GameWorld worldOf(PlacedObject... objects)
    {
        GameWorld world = new GameWorld();
        world.setGameSpeed(1f);
        for (PlacedObject object : objects)
        {
            world.AddUnit(object);
        }
        world.UpdateFogOfWar();
        return world;
    }

    private BuildingGoldMine findMine(GameWorld world, int index)
    {
        ArrayList<BuildingGoldMine> mines = new ArrayList<BuildingGoldMine>();
        for (PlacedObject object : world.GetUnits())
        {
            if (object instanceof BuildingGoldMine)
            {
                mines.add((BuildingGoldMine) object);
            }
        }
        assertEquals(GameWorld.GOLD_MINE_COUNT, mines.size(), "в мире столько шахт, сколько задано");
        return mines.get(index);
    }
}
