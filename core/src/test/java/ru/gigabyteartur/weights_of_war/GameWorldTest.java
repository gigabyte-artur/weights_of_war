package ru.gigabyteartur.weights_of_war;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ru.gigabyteartur.weights_of_war.buildings.BuildingCore;
import ru.gigabyteartur.weights_of_war.buildings.BuildingTower;
import ru.gigabyteartur.weights_of_war.brains.ScriptedBrain;
import ru.gigabyteartur.weights_of_war.commands.CommandHealNearestWounded;
import ru.gigabyteartur.weights_of_war.testutil.TestBuilding;
import ru.gigabyteartur.weights_of_war.testutil.TestUnit;
import ru.gigabyteartur.weights_of_war.units.BattleUnitCommon;
import ru.gigabyteartur.weights_of_war.units.UnitPriest;
import ru.gigabyteartur.weights_of_war.units.UnitSwordman;

import java.util.ArrayList;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.*;

public class GameWorldTest extends HeadlessGdxTest
{
    private GameWorld world;
    private final Fraction redFraction = new Fraction("Red", null);
    private final Fraction blueFraction = new Fraction("Blue", null);

    @BeforeEach
    public void setUp()
    {
        world = new GameWorld();
    }

    @Test
    public void findNearestEnemyReturnsClosest()
    {
        TestUnit me = new TestUnit(0, 0);
        me.setFraction(redFraction);
        me.setSightRange(1000);
        TestUnit near = new TestUnit(10, 0);
        near.setFraction(blueFraction);
        TestUnit far = new TestUnit(100, 0);
        far.setFraction(blueFraction);

        world.AddUnit(me);
        world.AddUnit(near);
        world.AddUnit(far);

        world.UpdateFogOfWar();
        assertSame(near, world.FindNearestEnemy(me));
    }

    @Test
    public void findNearestEnemyRespectsSightRange()
    {
        TestUnit me = new TestUnit(0, 0);
        me.setFraction(redFraction);
        me.setSightRange(50);

        TestUnit beyond = new TestUnit(100, 0);
        beyond.setFraction(blueFraction);

        world.AddUnit(me);
        world.AddUnit(beyond);

        world.UpdateFogOfWar();
        // Враг за пределами радиуса обзора не виден.
        assertNull(world.FindNearestEnemy(me));

        // Расширяем радиус обзора — враг становится видимым.
        me.setSightRange(200);
        world.UpdateFogOfWar();
        assertSame(beyond, world.FindNearestEnemy(me));
    }

    @Test
    public void findNearestEnemyIgnoresAlliesAndDead()
    {
        TestUnit me = new TestUnit(0, 0);
        me.setFraction(redFraction);
        me.setSightRange(1000);
        TestUnit ally = new TestUnit(1, 0);
        ally.setFraction(redFraction);
        TestUnit deadEnemy = new TestUnit(2, 0);
        deadEnemy.setFraction(blueFraction);
        deadEnemy.setHealth(0);
        TestUnit enemy = new TestUnit(50, 0);
        enemy.setFraction(blueFraction);

        world.AddUnit(me);
        world.AddUnit(ally);
        world.AddUnit(deadEnemy);
        world.AddUnit(enemy);

        world.UpdateFogOfWar();
        assertSame(enemy, world.FindNearestEnemy(me));
    }

    @Test
    public void findNearestEnemyBuildingIgnoresUnits()
    {
        TestUnit me = new TestUnit(0, 0);
        me.setFraction(redFraction);
        me.setSightRange(1000);
        TestUnit enemyUnit = new TestUnit(5, 0);
        enemyUnit.setFraction(blueFraction);
        TestBuilding enemyBuilding = new TestBuilding(20, 0);
        enemyBuilding.setFraction(blueFraction);

        world.AddUnit(me);
        world.AddUnit(enemyUnit);
        world.AddUnit(enemyBuilding);

        world.UpdateFogOfWar();
        assertSame(enemyBuilding, world.FindNearestEnemyBuilding(me));
    }

    @Test
    public void findMostWoundedAllySkipsTargetsAtHealerCap()
    {
        UnitPriest searcher = new UnitPriest(0, 0);
        searcher.setFraction(redFraction);
        world.AddUnit(searcher);

        UnitPriest mostWounded = new UnitPriest(10, 0);
        mostWounded.setFraction(redFraction);
        mostWounded.setHealth(20);
        world.AddUnit(mostWounded);

        UnitPriest secondWounded = new UnitPriest(20, 0);
        secondWounded.setFraction(redFraction);
        secondWounded.setHealth(40);
        world.AddUnit(secondWounded);

        // Самого раненого уже лечат максимально допустимое число жрецов.
        for (int i = 0; i < UnitPriest.MAX_HEALERS_PER_TARGET; i++)
        {
            UnitPriest healer = new UnitPriest(5 + i, 0);
            healer.setFraction(redFraction);
            healer.setHealTarget(mostWounded);
            world.AddUnit(healer);
        }

        // Поиск должен пропустить «заполненную» цель и вернуть следующего по раненности.
        assertSame(secondWounded, world.FindMostWoundedAlly(searcher, 150, UnitPriest.MAX_HEALERS_PER_TARGET));
    }

    @Test
    public void priestHealCommandDoesNotHealWhileInterrupted()
    {
        UnitPriest priest = new UnitPriest(0, 0);
        priest.setFraction(redFraction);
        world.AddUnit(priest);

        UnitPriest ally = new UnitPriest(10, 0);
        ally.setFraction(redFraction);
        ally.setHealth(40);
        world.AddUnit(ally);

        int healthBefore = ally.getHealth();

        // Урон прерывает лечение.
        priest.MarkAttacked();
        assertTrue(priest.isHealInterrupted());

        CommandHealNearestWounded command = new CommandHealNearestWounded();
        boolean completed = command.Execute(priest, world);

        assertTrue(completed);                        // команда завершилась.
        assertEquals(healthBefore, ally.getHealth()); // здоровье цели не изменилось.
        assertNull(priest.getHealTarget());
    }

    @Test
    public void countEnemiesByDirection()
    {
        TestUnit me = new TestUnit(50, 50);
        me.setFraction(redFraction);
        me.setSightRange(1000);

        TestUnit up = new TestUnit(50, 60);
        up.setFraction(blueFraction);
        TestUnit down = new TestUnit(50, 40);
        down.setFraction(blueFraction);
        TestUnit left = new TestUnit(40, 50);
        left.setFraction(blueFraction);
        TestUnit right = new TestUnit(60, 50);
        right.setFraction(blueFraction);

        world.AddUnit(me);
        world.AddUnit(up);
        world.AddUnit(down);
        world.AddUnit(left);
        world.AddUnit(right);

        assertEquals(1, world.CountEnemiesUp(me, 1000));
        assertEquals(1, world.CountEnemiesDown(me, 1000));
        assertEquals(1, world.CountEnemiesLeft(me, 1000));
        assertEquals(1, world.CountEnemiesRight(me, 1000));
    }

    // Подсчёт врагов в полном круге обзора (без ограничения направления).
    @Test
    public void countEnemiesInSightReturnsFullCircleCount()
    {
        TestUnit me = new TestUnit(50, 50);
        me.setFraction(redFraction);
        me.setSightRange(1000);

        TestUnit near = new TestUnit(60, 50);
        near.setFraction(blueFraction);
        TestUnit far = new TestUnit(2000, 50);
        far.setFraction(blueFraction);
        TestUnit ally = new TestUnit(70, 50);
        ally.setFraction(redFraction);

        world.AddUnit(me);
        world.AddUnit(near);
        world.AddUnit(far);
        world.AddUnit(ally);

        assertEquals(1, world.CountEnemies(me, 1000));
    }

    @Test
    public void countAlliesByDirection()
    {
        TestUnit me = new TestUnit(50, 50);
        me.setFraction(redFraction);
        me.setSightRange(1000);

        TestUnit ally = new TestUnit(50, 60);
        ally.setFraction(redFraction);
        TestUnit enemy = new TestUnit(50, 70);
        enemy.setFraction(blueFraction); // враг не считается союзником

        world.AddUnit(me);
        world.AddUnit(ally);
        world.AddUnit(enemy);

        assertEquals(1, world.CountAlliesUp(me, 1000));
    }

    @Test
    public void getTopAliveUnitsSortsByFitAndFiltersFraction()
    {
        TestUnit a = new TestUnit(0, 0);
        a.setFraction(redFraction);
        a.setFit(10);
        TestUnit b = new TestUnit(1, 0);
        b.setFraction(redFraction);
        b.setFit(30);
        TestUnit c = new TestUnit(2, 0);
        c.setFraction(redFraction);
        c.setFit(20);
        TestUnit otherFraction = new TestUnit(3, 0);
        otherFraction.setFraction(blueFraction);
        otherFraction.setFit(999);
        TestUnit dead = new TestUnit(4, 0);
        dead.setFraction(redFraction);
        dead.setFit(999);
        dead.setHealth(0);

        world.AddUnit(a);
        world.AddUnit(b);
        world.AddUnit(c);
        world.AddUnit(otherFraction);
        world.AddUnit(dead);

        ArrayList<TestUnit> top = world.GetTopAliveUnits(TestUnit.class, 2, redFraction);
        assertEquals(2, top.size());
        assertSame(b, top.get(0));
        assertSame(c, top.get(1));
    }

    @Test
    public void findDeadUnitReturnsDeadUnitOfClassOrNull()
    {
        TestUnit alive = new TestUnit(0, 0);
        alive.setFraction(redFraction);
        world.AddUnit(alive);
        assertNull(world.FindDeadUnit(TestUnit.class));

        TestUnit dead = new TestUnit(1, 0);
        dead.setHealth(0);
        world.AddUnit(dead);
        assertSame(dead, world.FindDeadUnit(TestUnit.class));
    }

    @Test
    public void stagnationAdvancesOncePerGeneration()
    {
        // Одно ядро поколения 1 и юнит без прогресса: за одну генерацию долг растёт на одну волну.
        BuildingCore core = new BuildingCore(0, 0);
        core.setFraction(redFraction);
        world.AddUnit(core);

        TestUnit unit = new TestUnit(0, 0);
        unit.setFraction(redFraction);
        world.AddUnit(unit);

        world.AdvanceStagnationOncePerGeneration(1); // поколение 1 — первая волна
        assertEquals(1f, unit.getStagnationDebt(), 1e-4f);
        world.AdvanceStagnationOncePerGeneration(1); // то же поколение — волна не повторяется
        assertEquals(1f, unit.getStagnationDebt(), 1e-4f);

        world.AdvanceStagnationOncePerGeneration(2);
        assertEquals(2f, unit.getStagnationDebt(), 1e-4f);
        assertFalse(unit.IsDead());
    }

    @Test
    public void isAreaOccupiedDetectsOverlap()
    {
        TestUnit unit = new TestUnit(0, 0); // 10x10 в (0,0)
        world.AddUnit(unit);

        assertTrue(world.IsAreaOccupied(5, 5, 10, 10));
        assertFalse(world.IsAreaOccupied(20, 20, 10, 10));
    }

    @Test
    public void getBestAliveUnitReturnsHighestFitAcrossFactionsAndIgnoresDead()
    {
        TestUnit a = new TestUnit(0, 0);
        a.setFraction(redFraction);
        a.setFit(10);
        TestUnit b = new TestUnit(1, 0);
        b.setFraction(blueFraction);
        b.setFit(30);
        TestUnit c = new TestUnit(2, 0);
        c.setFraction(redFraction);
        c.setFit(20);
        TestUnit dead = new TestUnit(3, 0);
        dead.setFraction(redFraction);
        dead.setFit(999);
        dead.setHealth(0);

        world.AddUnit(a);
        world.AddUnit(b);
        world.AddUnit(c);
        world.AddUnit(dead);

        assertSame(b, world.GetBestAliveUnit(TestUnit.class));
        assertNull(world.GetBestAliveUnit(UnitSwordman.class));
    }

    @Test
    public void findOwnCoreReturnsOwnFactionCore()
    {
        TestUnit unit = new TestUnit(0, 0);
        unit.setFraction(redFraction);

        BuildingCore ownCore = new BuildingCore(100, 100);
        ownCore.setFraction(redFraction);
        TestBuilding otherBuilding = new TestBuilding(150, 150);
        otherBuilding.setFraction(redFraction);
        TestBuilding enemyCore = new TestBuilding(200, 200);
        enemyCore.setFraction(blueFraction);
        TestBuilding deadCore = new TestBuilding(300, 300);
        deadCore.setFraction(redFraction);
        deadCore.setHealth(0);

        world.AddUnit(unit);
        world.AddUnit(ownCore);
        world.AddUnit(otherBuilding);
        world.AddUnit(enemyCore);
        world.AddUnit(deadCore);

        assertSame(ownCore, world.FindOwnCore(unit));
    }

    @Test
    public void calculateSeparationPushesAwayFromNearbyAllies()
    {
        TestUnit self = new TestUnit(0, 0);
        self.setFraction(redFraction);

        TestUnit ally = new TestUnit(10, 0);
        ally.setFraction(redFraction);
        TestUnit enemy = new TestUnit(5, 0); // враг — игнорируется.
        enemy.setFraction(blueFraction);
        TestUnit farAlly = new TestUnit(100, 0); // за пределами радиуса — игнорируется.
        farAlly.setFraction(redFraction);
        TestUnit deadAlly = new TestUnit(0, 10); // мёртвый — игнорируется.
        deadAlly.setFraction(redFraction);
        deadAlly.setHealth(0);

        world.AddUnit(self);
        world.AddUnit(ally);
        world.AddUnit(enemy);
        world.AddUnit(farAlly);
        world.AddUnit(deadAlly);

        float[] sep = self.CalculateSeparation(world);

        // Отталкивание только от ally (расстояние 10, радиус 30).
        assertEquals(-(30f - 10f) / 30f, sep[0], 0.001f);
        assertEquals(0f, sep[1], 0.001f);
    }

    @Test
    public void getDistanceSquaredReturnsSquaredDistance()
    {
        TestUnit a = new TestUnit(0, 0);
        TestUnit b = new TestUnit(3, 4);
        assertEquals(25f, a.GetDistanceSquared(b), 0.001f);
    }

    @Test
    public void initSetsFixedMapBoundsAndPlacesCoresInCorners()
    {
        world.Init();

        // Границы мира — фиксированная карта, не привязанная к экрану.
        assertEquals(0, world.getWorldLeft());
        assertEquals(0, world.getWorldBottom());
        assertEquals(GameWorld.MAP_WIDTH, world.getWorldRight());
        assertEquals(GameWorld.MAP_HEIGHT, world.getWorldTop());

        // Четыре ядра фракций размещены в углах карты.
        int coreCount = 0;
        for (PlacedObject object : world.GetUnits())
        {
            if (object instanceof BuildingCore && !object.IsDead())
            {
                coreCount++;
                // Ядра должны находиться в пределах карты.
                assertTrue(object.getX() >= 0);
                assertTrue(object.getY() >= 0);
                assertTrue(object.getX() + object.getWidth() <= GameWorld.MAP_WIDTH);
                assertTrue(object.getY() + object.getHeight() <= GameWorld.MAP_HEIGHT);
            }
        }
        assertEquals(4, coreCount);
    }

    @Test
    public void randomTeamLayoutKeepsCoresInBoundsAndAtLeastMinDistanceApart()
    {
        GameWorld randomWorld = new GameWorld();
        randomWorld.InitTeams(true, new java.util.Random(42));

        ArrayList<BuildingCore> cores = aliveCores(randomWorld);
        assertEquals(GameWorld.TEAM_CORE_COUNT, cores.size());
        for (BuildingCore core : cores)
        {
            assertTrue(core.getX() >= 0 && core.getY() >= 0);
            assertTrue(core.getX() + core.getWidth() <= GameWorld.MAP_WIDTH);
            assertTrue(core.getY() + core.getHeight() <= GameWorld.MAP_HEIGHT);
        }
        for (int i = 0; i < cores.size(); i++)
        {
            for (int j = i + 1; j < cores.size(); j++)
            {
                assertTrue(CenterDistance(cores.get(i), cores.get(j)) >= GameWorld.MIN_CORE_DISTANCE,
                        "ядра " + cores.get(i).getFraction().getName() + " и " + cores.get(j).getFraction().getName()
                                + " ближе " + GameWorld.MIN_CORE_DISTANCE + " px");
            }
        }
    }

    @Test
    public void randomTeamLayoutIsDeterministicForSameSeedAndDiffersOtherwise()
    {
        GameWorld first = new GameWorld();
        first.InitTeams(true, new java.util.Random(7));
        GameWorld second = new GameWorld();
        second.InitTeams(true, new java.util.Random(7));
        GameWorld third = new GameWorld();
        third.InitTeams(true, new java.util.Random(8));

        assertEquals(CenterPoints(first), CenterPoints(second), "одно зерно — одна раскладка");
        assertNotEquals(CenterPoints(first), CenterPoints(third), "разные зерно — разные раскладки");
    }

    @Test
    public void randomTeamLayoutPlacesOneTowerPerCoreInsideWorld()
    {
        GameWorld randomWorld = new GameWorld();
        randomWorld.InitTeams(true, new java.util.Random(3));

        ArrayList<BuildingTower> towers = new ArrayList<BuildingTower>();
        for (PlacedObject object : randomWorld.GetUnits())
        {
            if (object instanceof BuildingTower)
            {
                towers.add((BuildingTower) object);
                assertTrue(object.getX() >= 0 && object.getY() >= 0);
                assertTrue(object.getX() + object.getWidth() <= GameWorld.MAP_WIDTH);
                assertTrue(object.getY() + object.getHeight() <= GameWorld.MAP_HEIGHT);
            }
        }
        assertEquals(aliveCores(randomWorld).size(), towers.size());
    }

    @Test
    public void defaultInitTeamsRandomizesLayoutBetweenWorlds()
    {
        GameWorld a = new GameWorld();
        a.InitTeams();
        GameWorld b = new GameWorld();
        b.InitTeams();

        assertNotEquals(CenterPoints(a), CenterPoints(b), "два старта мира — две разные раскладки ядер");
    }

    // Эксперимент со скученностью: стартовых ядер четыре вместо десяти — у разведчика
    // меньше союзников в радиусе зрения, а нейтральных зданий на фракцию больше.
    @Test
    public void teamLayoutStartsWithFourCores()
    {
        GameWorld small = new GameWorld();
        small.InitTeams(true, new java.util.Random(11));

        assertEquals(GameWorld.TEAM_CORE_COUNT, aliveCores(small).size());
        assertEquals(4, GameWorld.TEAM_CORE_COUNT);
    }

    // Окно респавна лагеря варваров поднято в 1.5 раза: новый фронт открывается реже.
    @Test
    public void campRespawnWindowRaisedByHalf()
    {
        assertEquals(270f, GameWorld.CAMP_SPAWN_MIN_SECONDS, 0.001f);
        assertEquals(630f, GameWorld.CAMP_SPAWN_MAX_SECONDS, 0.001f);
    }

    private ArrayList<BuildingCore> aliveCores(GameWorld world)
    {
        ArrayList<BuildingCore> cores = new ArrayList<BuildingCore>();
        for (PlacedObject object : world.GetUnits())
        {
            if (object instanceof BuildingCore && !object.IsDead())
            {
                cores.add((BuildingCore) object);
            }
        }
        return cores;
    }

    private ArrayList<String> CenterPoints(GameWorld world)
    {
        ArrayList<String> points = new ArrayList<String>();
        for (BuildingCore core : aliveCores(world))
        {
            points.add((core.getX() + core.getWidth() / 2) + ":" + (core.getY() + core.getHeight() / 2));
        }
        Collections.sort(points);
        return points;
    }

    private float CenterDistance(BuildingCore a, BuildingCore b)
    {
        float dx = (a.getX() + a.getWidth() / 2f) - (b.getX() + b.getWidth() / 2f);
        float dy = (a.getY() + a.getHeight() / 2f) - (b.getY() + b.getHeight() / 2f);
        return (float) Math.sqrt(dx * dx + dy * dy);
    }

    @Test
    public void bestFractionFitIgnoresDeadForeignAndScriptedUnits()
    {
        TestUnit top = new TestUnit(0, 0);
        top.setFraction(redFraction);
        top.setFit(300);
        TestUnit mid = new TestUnit(1, 0);
        mid.setFraction(redFraction);
        mid.setFit(120);
        TestUnit dead = new TestUnit(2, 0);
        dead.setFraction(redFraction);
        dead.setFit(500);
        dead.setHealth(0);
        TestUnit foreign = new TestUnit(3, 0);
        foreign.setFraction(blueFraction);
        foreign.setFit(400);
        TestUnit scripted = new TestUnit(4, 0);
        scripted.setFraction(redFraction);
        scripted.setFit(450);
        scripted.setBrain(new ScriptedBrain());

        world.AddUnit(mid);
        world.AddUnit(dead);
        world.AddUnit(foreign);
        world.AddUnit(scripted);
        world.AddUnit(top);

        assertEquals(300, world.GetBestFractionFit(redFraction));
    }

    @Test
    public void bestFractionFitIsZeroWithoutLivingUnits()
    {
        TestUnit mine = new TestUnit(0, 0);
        mine.setFraction(redFraction);
        mine.setFit(90);
        world.AddUnit(mine);

        assertEquals(0, world.GetBestFractionFit(blueFraction));
    }

    // ---------------------------------------------------------------- союзники в радиусе

    // Живые союзные юниты в круге обзора — и только они: ни врага, ни здания, ни себя.
    @Test
    public void findAlliesInRangeReturnsAliveAllyUnitsOnly()
    {
        TestUnit me = new TestUnit(0, 0);
        me.setFraction(redFraction);
        TestUnit allyNear = new TestUnit(10, 0);
        allyNear.setFraction(redFraction);
        TestUnit allyFar = new TestUnit(500, 0);
        allyFar.setFraction(redFraction);
        TestUnit enemy = new TestUnit(20, 0);
        enemy.setFraction(blueFraction);
        TestBuilding ownBuilding = new TestBuilding(30, 0);
        ownBuilding.setFraction(redFraction);

        world.AddUnit(me);
        world.AddUnit(allyNear);
        world.AddUnit(allyFar);
        world.AddUnit(enemy);
        world.AddUnit(ownBuilding);

        ArrayList<BattleUnitCommon> allies = world.FindAlliesInRange(me, 1000);

        assertEquals(2, allies.size(), "в списке должны быть только два живых союзных юнита");
        assertTrue(allies.contains(allyNear), "ближний союзник потерян");
        assertTrue(allies.contains(allyFar), "дальний союзник потерян");
    }

    // Мёртвый союзник и сам наблюдатель в список не попадают.
    @Test
    public void findAlliesInRangeSkipsDeadAndSelf()
    {
        TestUnit me = new TestUnit(0, 0);
        me.setFraction(redFraction);
        TestUnit dead = new TestUnit(5, 0);
        dead.setFraction(redFraction);
        dead.setHealth(0);
        TestUnit alive = new TestUnit(6, 0);
        alive.setFraction(redFraction);

        world.AddUnit(me);
        world.AddUnit(dead);
        world.AddUnit(alive);

        ArrayList<BattleUnitCommon> allies = world.FindAlliesInRange(me, 100);

        assertEquals(1, allies.size(), "мёртвый союзник и наблюдатель не должны попадать в список");
        assertSame(alive, allies.get(0));
    }

    // Радиус — точный круг, а не осевой квадрат: диагональный союзник за кругом
    // отбрасывается, хотя по осям он «в радиусе».
    @Test
    public void findAlliesInRangeUsesCircleNotAxisBox()
    {
        TestUnit me = new TestUnit(0, 0);
        me.setFraction(redFraction);
        TestUnit inside = new TestUnit(60, 60);      // 84.9 <= 100 — внутри круга
        inside.setFraction(redFraction);
        TestUnit diagonal = new TestUnit(80, 80);    // 113.1 > 100, но |80| <= 100 по осям
        diagonal.setFraction(redFraction);

        world.AddUnit(me);
        world.AddUnit(inside);
        world.AddUnit(diagonal);

        ArrayList<BattleUnitCommon> allies = world.FindAlliesInRange(me, 100);

        assertEquals(1, allies.size(), "союзник по диагонали за кругом должен отбрасываться");
        assertSame(inside, allies.get(0));
    }

    // Союзник определяется командой, а не фракцией: другая фракция той же команды — свой.
    @Test
    public void findAlliesInRangeTreatsSameTeamDifferentFractionAsAlly()
    {
        Team alliance = new Team("Альянс");
        TestUnit me = new TestUnit(0, 0);
        me.setFraction(new Fraction("Красные", null, alliance));
        TestUnit teammate = new TestUnit(5, 0);
        teammate.setFraction(new Fraction("Синие", null, alliance));
        TestUnit stranger = new TestUnit(6, 0);
        stranger.setFraction(new Fraction("Зелёные", null));

        world.AddUnit(me);
        world.AddUnit(teammate);
        world.AddUnit(stranger);

        ArrayList<BattleUnitCommon> allies = world.FindAlliesInRange(me, 100);

        assertEquals(1, allies.size(), "чужая фракция без общей команды не должна попадать в список");
        assertSame(teammate, allies.get(0));
    }

    // Союзников нет — пустой список, а не null: команда проверки на пустоту иначе упала бы.
    @Test
    public void findAlliesInRangeReturnsEmptyListWithoutAllies()
    {
        TestUnit me = new TestUnit(0, 0);
        me.setFraction(redFraction);
        TestUnit enemy = new TestUnit(5, 0);
        enemy.setFraction(blueFraction);

        world.AddUnit(me);
        world.AddUnit(enemy);

        assertNotNull(world.FindAlliesInRange(me, 100));
        assertTrue(world.FindAlliesInRange(me, 100).isEmpty());
    }
}
