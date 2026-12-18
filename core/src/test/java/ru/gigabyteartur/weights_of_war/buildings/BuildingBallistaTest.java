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
import ru.gigabyteartur.weights_of_war.units.UnitSwordman;

import java.lang.reflect.Proxy;

import static org.junit.jupiter.api.Assertions.*;

// Баллиста: нейтральное здание, которое захватывается как золотая шахта и,
// став собственностью фракции, атакует вражеских юнитов в радиусе со скоростью башни.
public class BuildingBallistaTest extends HeadlessGdxTest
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

    // Ноль здоровья баллисты — это захват, а не гибель: здание остаётся в мире
    // с полным здоровьем и новым владельцем, как у шахты и колодца.
    @Test
    public void drivingBallistaToZeroCapturesItInsteadOfDestroying()
    {
        TestUnit attacker = attackerAt(0, 0, red);
        BuildingBallista ballista = ballistaAt(30, 0);
        ballista.setInitialHealth(10);
        GameWorld world = worldOf(coreAt(0, 300, red), attacker, ballista);

        new CommandAttackTarget(ballista).Execute(attacker, world);

        assertEquals(red, ballista.getFraction(), "баллиста перешла к фракции атакующего");
        assertEquals(BuildingBallista.DEFAULT_MAX_HEALTH, ballista.getHealth(),
                "здание встаёт с полным здоровьем");
        assertFalse(ballista.IsDead());
        assertTrue(world.GetUnits().contains(ballista), "баллиста не удаляется из мира");
    }

    // Захват баллисты не даёт золота, но даёт приспособленность: иначе сети не за что
    // учиться идти на баллисту.
    @Test
    public void capturingBallistaGivesNoGoldButGrantsFitness()
    {
        TestUnit attacker = attackerAt(0, 0, red);
        BuildingBallista ballista = ballistaAt(30, 0);
        ballista.setInitialHealth(10);
        BuildingCore attackerCore = coreAt(0, 300, red);
        GameWorld world = worldOf(attackerCore, attacker, ballista);

        new CommandAttackTarget(ballista).Execute(attacker, world);

        assertEquals(BuildingCore.START_GOLD, attackerCore.getGold(), "золотой награды за баллисту нет");
        // Фит = разовый бонус за захват + фит за нанесённый урон (16 = (int)(1000 * 1/60)).
        assertEquals(BattleUnitCommon.CAPTURE_FIT_BONUS + 16, attacker.getFit());
    }

    // Свежезахваченная баллиста неуязвима 30 игровых секунд, а потом снова принимает удар.
    @Test
    public void capturedBallistaIsInvulnerableThenDamageableAgain()
    {
        BuildingBallista ballista = ballistaAt(30, 0);
        ballista.Capture(red);
        TestUnit blueAttacker = attackerAt(60, 0, blue);
        GameWorld world = worldOf(coreAt(0, 300, blue), blueAttacker, ballista);

        new CommandAttackTarget(ballista).Execute(blueAttacker, world);

        assertEquals(BuildingBallista.DEFAULT_MAX_HEALTH, ballista.getHealth(), "удар поглощён защитой");
        assertEquals(0, blueAttacker.getFit(), "за урон по неуязвимой баллисте приспособленности нет");

        expireCaptureProtection(ballista);
        new CommandAttackTarget(ballista).Execute(blueAttacker, world);

        assertEquals(BuildingBallista.DEFAULT_MAX_HEALTH - 16, ballista.getHealth(),
                "через 30 игровых секунд защита кончилась и удар прошёл");
    }

    // Прогоняет таймер защиты до нуля: 31 кадр скорости 60 — это больше 30 игровых секунд.
    private void expireCaptureProtection(BuildingBallista ballista)
    {
        GameWorld timerWorld = new GameWorld();
        timerWorld.setGameSpeed(60f);
        for (int tick = 0; tick <= 30; tick++)
        {
            ballista.Update(timerWorld);
        }
    }

    // Скорость атаки задана через башню, а не литералом: ребаланс башни должен
    // примениться к баллисте без рассинхронизации.
    @Test
    public void attackStatsMatchTower()
    {
        assertEquals(BuildingTower.ATTACK_INTERVAL, BuildingBallista.ATTACK_INTERVAL, 0f);
        assertEquals(BuildingTower.ATTACK_DAMAGE, BuildingBallista.ATTACK_DAMAGE);
        assertEquals(BuildingTower.ATTACK_RANGE, BuildingBallista.ATTACK_RANGE);
    }

    // Захваченная баллиста бьёт ближайшего врага в радиусе: 11 тиков скорости 6 —
    // это 1,1 игровой секунды, ровно один выстрел ATTACK_DAMAGE урона.
    @Test
    public void ownedBallistaShootsNearestEnemyOncePerGameSecond()
    {
        UnitSwordman enemy = enemyAt(20, 0, blue);
        BuildingBallista ballista = ballistaAt(0, 0);
        ballista.Capture(red);
        GameWorld world = worldOf(coreAt(0, 300, red), enemy, ballista);
        world.setGameSpeed(6f);

        for (int tick = 0; tick < 11; tick++)
        {
            ballista.Update(world);
        }

        assertEquals(100 - BuildingBallista.ATTACK_DAMAGE, enemy.getHealth(),
                "одна игровая секунда = один выстрел");
    }

    // До накопления интервала выстрела урона нет: половина игровой секунды — тишина.
    @Test
    public void ballistaDoesNotShootBeforeAttackIntervalElapses()
    {
        UnitSwordman enemy = enemyAt(20, 0, blue);
        BuildingBallista ballista = ballistaAt(0, 0);
        ballista.Capture(red);
        GameWorld world = worldOf(coreAt(0, 300, red), enemy, ballista);
        world.setGameSpeed(6f);

        for (int tick = 0; tick < 5; tick++)
        {
            ballista.Update(world);
        }

        assertEquals(100, enemy.getHealth(), "интервал ещё не накоплен");
    }

    // Нейтральная баллиста не стреляет: орудие просыпается вместе с владельцем.
    // Раненый той же нейтральной фракции — самый коварный случай: формально «свой»,
    // и только отсутствие владельца держит выстрелы закрытыми.
    @Test
    public void neutralBallistaShootsNobody()
    {
        UnitSwordman sameFractionEnemy = enemyAt(20, 0, GameWorld.NEUTRAL_FRACTION);
        UnitSwordman realEnemy = enemyAt(30, 0, blue);
        BuildingBallista ballista = ballistaAt(0, 0);
        GameWorld world = worldOf(coreAt(0, 300, red), sameFractionEnemy, realEnemy, ballista);
        world.setGameSpeed(6f);

        for (int tick = 0; tick < 60; tick++)
        {
            ballista.Update(world);
        }

        assertEquals(100, sameFractionEnemy.getHealth(), "нейтральную фракцию не трогает");
        assertEquals(100, realEnemy.getHealth(), "здоровье врага не изменилось");
    }

    // Союзника баллиста не бьёт, даже если он ближе врага.
    @Test
    public void ballistaIgnoresAllies()
    {
        UnitSwordman ally = enemyAt(20, 0, red);
        UnitSwordman farEnemy = enemyAt(250, 0, blue);
        BuildingBallista ballista = ballistaAt(0, 0);
        ballista.Capture(red);
        GameWorld world = worldOf(coreAt(0, 300, red), ally, farEnemy, ballista);
        world.setGameSpeed(6f);

        for (int tick = 0; tick < 11; tick++)
        {
            ballista.Update(world);
        }

        assertEquals(100, ally.getHealth(), "своих не бьёт");
        assertEquals(100 - BuildingBallista.ATTACK_DAMAGE, farEnemy.getHealth(),
                "бьёт врага, даже когда рядом союзник");
    }

    // Враг дальше ATTACK_RANGE не достаем: радиус действия ограничивается.
    @Test
    public void ballistaIgnoresEnemyOutsideAttackRange()
    {
        UnitSwordman enemy = enemyAt(BuildingBallista.ATTACK_RANGE + 50, 0, blue);
        BuildingBallista ballista = ballistaAt(0, 0);
        ballista.Capture(red);
        GameWorld world = worldOf(coreAt(0, 300, red), enemy, ballista);
        world.setGameSpeed(6f);

        for (int tick = 0; tick < 60; tick++)
        {
            ballista.Update(world);
        }

        assertEquals(100, enemy.getHealth(), "вне радиуса баллиста бесполезна");
    }

    // Мёртвого юнита целью не берёт: живой враг дальше стреляет первым.
    @Test
    public void ballistaIgnoresDeadUnits()
    {
        UnitSwordman corpse = enemyAt(20, 0, blue);
        corpse.setHealth(0);
        UnitSwordman liveEnemy = enemyAt(250, 0, blue);
        BuildingBallista ballista = ballistaAt(0, 0);
        ballista.Capture(red);
        GameWorld world = worldOf(coreAt(0, 300, red), corpse, liveEnemy, ballista);
        world.setGameSpeed(6f);

        for (int tick = 0; tick < 11; tick++)
        {
            ballista.Update(world);
        }

        assertEquals(100 - BuildingBallista.ATTACK_DAMAGE, liveEnemy.getHealth(),
                "целью становится живой враг, а не труп рядом");
    }

    // Баллиста участвует в общем цикле мира: в настоящом мире из раскладки она стоит,
    // захватывается реальной фракцией и бьёт через world.Update(), а не только при
    // прямом вызове её Update.
    @Test
    public void ballistaShootsThroughWorldUpdateLoop()
    {
        GameWorld world = new GameWorld();
        world.InitTeams(true, new java.util.Random(11));
        BuildingBallista ballista = firstBallista(world);
        Fraction owner = anyLivingCore(world).getFraction();

        ballista.Capture(owner);
        UnitSwordman enemy = enemyAt(ballista.getX(), ballista.getY(), null);
        enemy.setFraction(fractionEnemyOf(world, owner));
        world.AddUnit(enemy);
        world.setGameSpeed(6f);

        int healthBefore = enemy.getHealth();
        for (int tick = 0; tick < 20; tick++)
        {
            world.Update();
        }

        // 20 тиков скорости 6 — две игровые секунды: два выстрела баллисты плюс
        // собственная регенерация юнита, как в тесте колодца.
        int expected = healthBefore - 2 * BuildingBallista.ATTACK_DAMAGE
                + (int) (BattleUnitCommon.HEALTH_REGEN_PER_SECOND * 2);
        assertEquals(expected, enemy.getHealth(), "мир сам крутит обновление баллисты");
    }

    private Fraction fractionEnemyOf(GameWorld world, Fraction owner)
    {
        for (PlacedObject object : world.GetUnits())
        {
            if (object instanceof BuildingCore && !object.IsDead()
                    && ((BuildingCore) object).getFraction() != owner)
            {
                return ((BuildingCore) object).getFraction();
            }
        }
        fail("в мире нет чужого живого ядра");
        return null;
    }

    private BuildingBallista firstBallista(GameWorld world)
    {
        for (PlacedObject object : world.GetUnits())
        {
            if (object instanceof BuildingBallista)
            {
                return (BuildingBallista) object;
            }
        }
        fail("в мире нет ни одной баллисты");
        return null;
    }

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

    // Вражеский юнит со 100 здоровья: отсчёт урона виден сразу.
    private UnitSwordman enemyAt(int x, int y, Fraction fraction)
    {
        UnitSwordman enemy = new UnitSwordman(x, y);
        if (fraction != null)
        {
            enemy.setFraction(fraction);
        }
        enemy.setHealth(100);
        return enemy;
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

    private BuildingBallista ballistaAt(int x, int y)
    {
        BuildingBallista ballista = new BuildingBallista(x, y);
        ballista.setFraction(GameWorld.NEUTRAL_FRACTION);
        return ballista;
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