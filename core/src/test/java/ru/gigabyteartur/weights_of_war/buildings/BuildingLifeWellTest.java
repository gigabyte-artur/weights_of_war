package ru.gigabyteartur.weights_of_war.buildings;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ru.gigabyteartur.weights_of_war.Fraction;
import ru.gigabyteartur.weights_of_war.GameWorld;
import ru.gigabyteartur.weights_of_war.HeadlessGdxTest;
import ru.gigabyteartur.weights_of_war.PlacedObject;
import ru.gigabyteartur.weights_of_war.commands.CommandAttackTarget;
import ru.gigabyteartur.weights_of_war.testutil.TestUnit;
import ru.gigabyteartur.weights_of_war.units.BattleUnitCommon;
import ru.gigabyteartur.weights_of_war.units.UnitPriest;
import ru.gigabyteartur.weights_of_war.units.UnitSwordman;

import java.lang.reflect.Proxy;

import static org.junit.jupiter.api.Assertions.*;

// Колодец жизни: нейтральное здание, которое захватывается как золотая шахта и лечит
// союзников в радиусе, пока под контролем реальной фракции.
public class BuildingLifeWellTest extends HeadlessGdxTest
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

    // Ноль здоровья колодца — это захват, а не гибель: здание остаётся в мире
    // с полным здоровьем и новым владельцем.
    @Test
    public void drivingWellToZeroCapturesItInsteadOfDestroying()
    {
        TestUnit attacker = attackerAt(0, 0, red);
        BuildingLifeWell well = wellAt(30, 0);
        well.setInitialHealth(10);
        GameWorld world = worldOf(coreAt(0, 300, red), attacker, well);

        new CommandAttackTarget(well).Execute(attacker, world);

        assertEquals(red, well.getFraction(), "колодец перешёл к фракции атакующего");
        assertEquals(BuildingLifeWell.DEFAULT_MAX_HEALTH, well.getHealth(),
                "здание встаёт с полным здоровьем");
        assertFalse(well.IsDead());
        assertTrue(world.GetUnits().contains(well), "колодец не удаляется из мира");
    }

    // Захватывающий юнит-мечник: здоровье 100, половина снята — есть чего лечить.
    private UnitSwordman woundedAllyAt(int x, int y, Fraction fraction, int health)
    {
        UnitSwordman ally = new UnitSwordman(x, y);
        ally.setFraction(fraction);
        ally.setHealth(health);
        return ally;
    }

    // За одну игровую секунду захваченный колодец возвращает союзнику ровно
    // HEAL_PER_SECOND здоровья — 12 HP/сек при скорости 6 это 24 HP за 20 кадров.
    @Test
    public void ownedWellHealsAllyPerGameSecond()
    {
        UnitSwordman ally = woundedAllyAt(100, 0, red, 40);
        BuildingLifeWell well = wellAt(120, 0);
        well.Capture(red);
        GameWorld world = worldOf(coreAt(0, 300, red), ally, well);
        world.setGameSpeed(6f);

        for (int tick = 0; tick < 20; tick++)
        {
            well.Update(world);
        }

        assertEquals(64, ally.getHealth(), "две игровые секунды по 6 скоростей жреца = 24 HP");
    }

    // Скорость колодца выражена через жреца: «вшестеро быстрее» обязано пережить
    // ребаланс жреца, не рассинхронизировавшись с ним.
    @Test
    public void healRateIsSixTimesPriest()
    {
        assertEquals(6f * UnitPriest.HEAL_PER_SECOND, BuildingLifeWell.HEAL_PER_SECOND, 0f);
    }

    // Нейтральный колодец не лечит никого: сила просыпается вместе с владельцем.
    // Раненый той же нейтральной фракции (как юнит варварского ядра) — самый коварный
    // случай: колодец считается ему союзником, и только отсутствие владельца держит
    // канал закрытым.
    @Test
    public void neutralWellHealsNobody()
    {
        TestUnit sameFractionWounded = woundedTestUnitAt(100, 0, GameWorld.NEUTRAL_FRACTION, 40);
        UnitSwordman ally = woundedAllyAt(110, 0, red, 40);
        BuildingLifeWell well = wellAt(120, 0);
        GameWorld world = worldOf(coreAt(0, 300, red), sameFractionWounded, ally, well);
        world.setGameSpeed(6f);

        for (int tick = 0; tick < 20; tick++)
        {
            well.Update(world);
        }

        assertEquals(40, sameFractionWounded.getHealth(), "свою нейтральную фракцию не лечит");
        assertEquals(40, ally.getHealth(), "здоровье союзника не изменилось");
        assertNull(well.getHealTarget(), "нейтральный колодец не держит канал лечения");
    }

    // Лечения «про запас» нет: разовое применение не может поднять здоровье выше
    // потолка. Скорость 60 за кадр даёт 12 HP сразу — при 2 HP до потолка лишнее
    // сгорает, а не улетает сверх максимума.
    @Test
    public void wellNeverHealsAboveMaxHealth()
    {
        UnitSwordman ally = woundedAllyAt(100, 0, red, 98);
        BuildingLifeWell well = wellAt(120, 0);
        well.Capture(red);
        GameWorld world = worldOf(coreAt(0, 300, red), ally, well);
        world.setGameSpeed(60f);

        well.Update(world);

        assertEquals(100, ally.getHealth(), "долечено ровно до потолка, не выше");
    }

    private TestUnit woundedTestUnitAt(int x, int y, Fraction fraction, int health)
    {
        TestUnit unit = new TestUnit(x, y);
        unit.setFraction(fraction);
        unit.setHealth(health);
        return unit;
    }

    // Канал держится за самого раненого: из двух союзников помощь уходит тому, у кого
    // меньше процент здоровья.
    @Test
    public void wellHealsTheMostWoundedAlly()
    {
        UnitSwordman badlyWounded = woundedAllyAt(100, 0, red, 30);
        UnitSwordman slightlyWounded = woundedAllyAt(110, 0, red, 70);
        BuildingLifeWell well = wellAt(120, 0);
        well.Capture(red);
        GameWorld world = worldOf(coreAt(0, 300, red), badlyWounded, slightlyWounded, well);
        world.setGameSpeed(6f);

        for (int tick = 0; tick < 20; tick++)
        {
            well.Update(world);
        }

        assertEquals(54, badlyWounded.getHealth(), "лечится самый раненый");
        assertEquals(70, slightlyWounded.getHealth(), "остальной союзник ждёт своей очереди");
    }

    // Радиус действия ограничивается осями: союзник дальше HEAL_RANGE каналу не виден.
    @Test
    public void wellIgnoresWoundedAllyOutsideRadius()
    {
        UnitSwordman ally = woundedAllyAt(100, 0, red, 40);
        BuildingLifeWell well = wellAt(100 + BuildingLifeWell.HEAL_RANGE + 50, 0);
        well.Capture(red);
        GameWorld world = worldOf(coreAt(0, 300, red), ally, well);
        world.setGameSpeed(6f);

        for (int tick = 0; tick < 20; tick++)
        {
            well.Update(world);
        }

        assertEquals(40, ally.getHealth(), "вне радиуса колодец бесполезен");
        assertNull(well.getHealTarget());
    }

    // Чужой раненый юнит — не цель: колодец лечит свою сторону, а не всех вокруг.
    @Test
    public void wellIgnoresWoundedEnemy()
    {
        UnitSwordman enemy = woundedAllyAt(100, 0, blue, 40);
        BuildingLifeWell well = wellAt(120, 0);
        well.Capture(red);
        GameWorld world = worldOf(coreAt(0, 300, red), enemy, well);
        world.setGameSpeed(6f);

        for (int tick = 0; tick < 20; tick++)
        {
            well.Update(world);
        }

        assertEquals(40, enemy.getHealth(), "врага колодец не лечит");
        assertNull(well.getHealTarget());
    }

    // --- Захват через бой, те же правила, что у шахты ---

    // Захват колодца золота не даёт, но даёт приспособленность: иначе сети не за что
    // учиться идти на колодец.
    @Test
    public void capturingWellGivesNoGoldButGrantsFitness()
    {
        TestUnit attacker = attackerAt(0, 0, red);
        BuildingLifeWell well = wellAt(30, 0);
        well.setInitialHealth(10);
        BuildingCore attackerCore = coreAt(0, 300, red);
        GameWorld world = worldOf(attackerCore, attacker, well);

        new CommandAttackTarget(well).Execute(attacker, world);

        assertEquals(BuildingCore.START_GOLD, attackerCore.getGold(), "золотой награды за колодец нет");
        // Фит = разовый бонус за захват + фит за нанесённый урон (16 = (int)(1000 * 1/60)).
        assertEquals(BattleUnitCommon.CAPTURE_FIT_BONUS + 16, attacker.getFit());
    }

    // Свежезахваченный колодец неуязвим 30 игровых секунд, а потом снова принимает удар.
    @Test
    public void capturedWellIsInvulnerableThenDamageableAgain()
    {
        BuildingLifeWell well = wellAt(30, 0);
        well.Capture(red);
        TestUnit blueAttacker = attackerAt(60, 0, blue);
        GameWorld world = worldOf(coreAt(0, 300, blue), blueAttacker, well);

        new CommandAttackTarget(well).Execute(blueAttacker, world);

        assertEquals(BuildingLifeWell.DEFAULT_MAX_HEALTH, well.getHealth(), "удар поглощён защитой");
        assertEquals(0, blueAttacker.getFit(), "за урон по неуязвимому колодцу приспособленности нет");

        expireCaptureProtection(well);
        new CommandAttackTarget(well).Execute(blueAttacker, world);

        assertEquals(BuildingLifeWell.DEFAULT_MAX_HEALTH - 16, well.getHealth(),
                "через 30 игровых секунд защита кончилась и удар прошёл");
    }

    // Прогоняет таймер защиты до нуля: 31 кадр скорости 60 — это больше 30 игровых секунд.
    private void expireCaptureProtection(BuildingLifeWell well)
    {
        GameWorld timerWorld = new GameWorld();
        timerWorld.setGameSpeed(60f);
        for (int tick = 0; tick <= 30; tick++)
        {
            well.Update(timerWorld);
        }
    }

    // Колодец участвует в общем цикле мира: в настоящом мире из раскладки он стоит,
    // захватывается реальной фракцией и лечит через world.Update(), а не только при
    // прямом вызове его Update.
    @Test
    public void wellHealsThroughWorldUpdateLoop()
    {
        GameWorld world = new GameWorld();
        world.InitTeams(true, new java.util.Random(11));
        BuildingLifeWell well = firstWell(world);
        Fraction owner = anyLivingCore(world).getFraction();

        well.Capture(owner);
        UnitSwordman ally = woundedAllyAt(well.getX(), well.getY(), owner, 40);
        world.AddUnit(ally);
        world.setGameSpeed(6f);

        for (int tick = 0; tick < 20; tick++)
        {
            world.Update();
        }

        // 12 HP от колодца за две игровые секунды плюс 2 HP собственной регенерации юнита.
        int expected = 40 + (int) (BuildingLifeWell.HEAL_PER_SECOND * 2)
                + (int) (BattleUnitCommon.HEALTH_REGEN_PER_SECOND * 2);
        assertEquals(expected, ally.getHealth(), "мир сам крутит обновление колодца");
    }

    private BuildingLifeWell firstWell(GameWorld world)
    {
        for (PlacedObject object : world.GetUnits())
        {
            if (object instanceof BuildingLifeWell)
            {
                return (BuildingLifeWell) object;
            }
        }
        fail("в мире нет ни одного колодца жизни");
        return null;
    }

    // Любое живое ядро мира — источник фракции-владельца: захват должен отдавать колодец
    // настоящей стороне из раскладки, а не выдуманной.
    private BuildingCore anyLivingCore(GameWorld world)
    {
        for (PlacedObject object : world.GetUnits())
        {
            if (object instanceof BuildingCore && !object.IsDead())
            {
                return (BuildingCore) object;
            }
        }
        fail("в мире нет живого ядра");
        return null;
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

    private BuildingLifeWell wellAt(int x, int y)
    {
        BuildingLifeWell well = new BuildingLifeWell(x, y);
        well.setFraction(GameWorld.NEUTRAL_FRACTION);
        return well;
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
}
