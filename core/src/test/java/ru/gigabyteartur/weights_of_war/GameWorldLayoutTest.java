package ru.gigabyteartur.weights_of_war;

import org.junit.jupiter.api.Test;
import ru.gigabyteartur.weights_of_war.buildings.BattleBuildingCommon;
import ru.gigabyteartur.weights_of_war.buildings.BuildingBallista;
import ru.gigabyteartur.weights_of_war.buildings.BuildingCannon;
import ru.gigabyteartur.weights_of_war.buildings.BuildingCore;
import ru.gigabyteartur.weights_of_war.buildings.BuildingEngineersWorkshop;
import ru.gigabyteartur.weights_of_war.buildings.BuildingGoldMine;
import ru.gigabyteartur.weights_of_war.buildings.BuildingLifeWell;
import ru.gigabyteartur.weights_of_war.buildings.BuildingMedicalTent;
import ru.gigabyteartur.weights_of_war.buildings.BuildingOutpost;
import ru.gigabyteartur.weights_of_war.buildings.BuildingTower;
import ru.gigabyteartur.weights_of_war.units.UnitSwordman;

import java.util.ArrayList;

import static org.junit.jupiter.api.Assertions.*;

// Раскладка случайных ядер: ядра разбросаны по карте, поэтому их башни могут
// оказаться рядом с чужими зданиями. Проверки ниже фиксируют инварианты раскладки.
public class GameWorldLayoutTest extends HeadlessGdxTest
{
    @Test
    public void enemyBuildingsNeverStandWithinTowerAttackRange()
    {
        for (int seed = 0; seed < 200; seed++)
        {
            GameWorld world = new GameWorld();
            world.InitTeams(true, new java.util.Random(seed));

            for (PlacedObject object : world.GetUnits())
            {
                if (!(object instanceof BuildingTower) || object.IsDead())
                {
                    continue;
                }
                BuildingTower tower = (BuildingTower) object;
                for (PlacedObject other : world.GetUnits())
                {
                    if (!(other instanceof BattleBuildingCommon) || other == object || other.IsDead())
                    {
                        continue;
                    }
                    BattleBuildingCommon building = (BattleBuildingCommon) other;
                    if (!tower.IsEnemy(building))
                    {
                        continue;
                    }
                    // Расстояние между центрами: GetDistance считает между левыми верхними
                    // углами, что занижает результат для зданий разных размеров.
                    float dx = (tower.getX() + tower.getWidth() / 2f) - (building.getX() + building.getWidth() / 2f);
                    float dy = (tower.getY() + tower.getHeight() / 2f) - (building.getY() + building.getHeight() / 2f);
                    float centerDistance = (float) Math.sqrt(dx * dx + dy * dy);
                    assertTrue(centerDistance >= BuildingTower.ATTACK_RANGE,
                            "башня " + tower.getFraction().getName() + " и здание " + building.getFraction().getName()
                                    + " ближе радиуса атаки: " + centerDistance + " px");
                }
            }
        }
    }

    // Башня обязана защищать своё ядро: не дальше MAX_TOWER_CORE_DISTANCE от него.
    @Test
    public void towerStaysWithinMaxDistanceFromOwnCore()
    {
        for (int seed = 0; seed < 200; seed++)
        {
            GameWorld world = new GameWorld();
            world.InitTeams(true, new java.util.Random(seed));

            for (PlacedObject object : world.GetUnits())
            {
                if (!(object instanceof BuildingTower) || object.IsDead())
                {
                    continue;
                }
                BuildingTower tower = (BuildingTower) object;
                BuildingCore core = findCoreOf(world, tower.getFraction());
                assertNotNull(core, "у башни " + tower.getFraction().getName() + " есть ядро");

                float dx = (tower.getX() + tower.getWidth() / 2f) - (core.getX() + core.getWidth() / 2f);
                float dy = (tower.getY() + tower.getHeight() / 2f) - (core.getY() + core.getHeight() / 2f);
                float centerDistance = (float) Math.sqrt(dx * dx + dy * dy);
                assertTrue(centerDistance <= GameWorld.MAX_TOWER_CORE_DISTANCE,
                        "башня " + tower.getFraction().getName() + " дальше " + GameWorld.MAX_TOWER_CORE_DISTANCE
                                + " px от своего ядра: " + centerDistance + " px");
            }
        }
    }

    // Золотые шахты: GOLD_MINE_COUNT штук, все нейтральные, целиком в мире и не ближе
    // GOLD_MINE_BUILDING_DISTANCE между центрами к ЛЮБОМУ зданию — своему или чужому.
    @Test
    public void goldMinesStandNeutralAndClearOfEveryBuilding()
    {
        for (int seed = 0; seed < 200; seed++)
        {
            GameWorld world = new GameWorld();
            world.InitTeams(true, new java.util.Random(seed));

            int mineCount = 0;
            for (PlacedObject object : world.GetUnits())
            {
                if (!(object instanceof BuildingGoldMine))
                {
                    continue;
                }
                BuildingGoldMine mine = (BuildingGoldMine) object;
                mineCount++;
                assertEquals(GameWorld.NEUTRAL_FRACTION, mine.getFraction(),
                        "seed " + seed + ": шахта ставится нейтральной");
                assertTrue(mine.getX() >= world.getWorldLeft() && mine.getY() >= world.getWorldBottom()
                                && mine.getX() + mine.getWidth() <= world.getWorldRight()
                                && mine.getY() + mine.getHeight() <= world.getWorldTop(),
                        "seed " + seed + ": шахта выходит за границы мира");

                for (PlacedObject other : world.GetUnits())
                {
                    if (!(other instanceof BattleBuildingCommon) || other == mine)
                    {
                        continue;
                    }
                    BattleBuildingCommon building = (BattleBuildingCommon) other;
                    float centerDistance = CenterDistance(mine, building);
                    assertTrue(centerDistance >= GameWorld.GOLD_MINE_BUILDING_DISTANCE,
                            "seed " + seed + ": шахта ближе " + GameWorld.GOLD_MINE_BUILDING_DISTANCE
                                    + " px к зданию " + building.GetClassName() + " (" + centerDistance + " px)");
                }
            }
            assertEquals(GameWorld.GOLD_MINE_COUNT, mineCount, "seed " + seed + ": шахт в мире");
        }
    }

    // Прежний мир из четырёх фракций (Init) получает шахты на тех же правах.
    @Test
    public void legacyWorldAlsoHasGoldMines()
    {
        GameWorld world = new GameWorld();
        world.Init();

        int mineCount = 0;
        for (PlacedObject object : world.GetUnits())
        {
            if (object instanceof BuildingGoldMine)
            {
                mineCount++;
            }
        }
        assertEquals(GameWorld.GOLD_MINE_COUNT, mineCount);
    }

    // Колодцы жизни: LIFE_WELL_COUNT штук, все нейтральны, целиком в мире и не ближе
    // GOLD_MINE_BUILDING_DISTANCE между центрами к ЛЮБОМУ зданию — тому же правилу,
    // что и шахты, потому что ставятся той же раскладкой.
    @Test
    public void lifeWellsStandNeutralAndClearOfEveryBuilding()
    {
        for (int seed = 0; seed < 200; seed++)
        {
            GameWorld world = new GameWorld();
            world.InitTeams(true, new java.util.Random(seed));

            int wellCount = 0;
            for (PlacedObject object : world.GetUnits())
            {
                if (!(object instanceof BuildingLifeWell))
                {
                    continue;
                }
                BuildingLifeWell well = (BuildingLifeWell) object;
                wellCount++;
                assertEquals(GameWorld.NEUTRAL_FRACTION, well.getFraction(),
                        "seed " + seed + ": колодец ставится нейтральным");
                assertTrue(well.getX() >= world.getWorldLeft() && well.getY() >= world.getWorldBottom()
                                && well.getX() + well.getWidth() <= world.getWorldRight()
                                && well.getY() + well.getHeight() <= world.getWorldTop(),
                        "seed " + seed + ": колодец выходит за границы мира");

                for (PlacedObject other : world.GetUnits())
                {
                    if (!(other instanceof BattleBuildingCommon) || other == well)
                    {
                        continue;
                    }
                    BattleBuildingCommon building = (BattleBuildingCommon) other;
                    float centerDistance = CenterDistance(well, building);
                    assertTrue(centerDistance >= GameWorld.GOLD_MINE_BUILDING_DISTANCE,
                            "seed " + seed + ": колодец ближе " + GameWorld.GOLD_MINE_BUILDING_DISTANCE
                                    + " px к зданию " + building.GetClassName() + " (" + centerDistance + " px)");
                }
            }
            assertEquals(GameWorld.LIFE_WELL_COUNT, wellCount, "seed " + seed + ": колодцев в мире");
        }
    }

    // Прежний мир из четырёх фракций (Init) получает колодцы на тех же правах.
    @Test
    public void legacyWorldAlsoHasLifeWells()
    {
        GameWorld world = new GameWorld();
        world.Init();

        int wellCount = 0;
        for (PlacedObject object : world.GetUnits())
        {
            if (object instanceof BuildingLifeWell)
            {
                wellCount++;
            }
        }
        assertEquals(GameWorld.LIFE_WELL_COUNT, wellCount);
    }

    // Баллисты: BALLISTA_COUNT штук, все нейтральны, целиком в мире и не ближе
    // GOLD_MINE_BUILDING_DISTANCE между центрами к ЛЮБОМУ зданию — тому же правилу,
    // что и шахты с колодцами, потому что ставятся той же раскладкой.
    @Test
    public void ballistasStandNeutralAndClearOfEveryBuilding()
    {
        for (int seed = 0; seed < 200; seed++)
        {
            GameWorld world = new GameWorld();
            world.InitTeams(true, new java.util.Random(seed));

            int ballistaCount = 0;
            for (PlacedObject object : world.GetUnits())
            {
                if (!(object instanceof BuildingBallista))
                {
                    continue;
                }
                BuildingBallista ballista = (BuildingBallista) object;
                ballistaCount++;
                assertEquals(GameWorld.NEUTRAL_FRACTION, ballista.getFraction(),
                        "seed " + seed + ": баллиста ставится нейтральной");
                assertTrue(ballista.getX() >= world.getWorldLeft() && ballista.getY() >= world.getWorldBottom()
                                && ballista.getX() + ballista.getWidth() <= world.getWorldRight()
                                && ballista.getY() + ballista.getHeight() <= world.getWorldTop(),
                        "seed " + seed + ": баллиста выходит за границы мира");

                for (PlacedObject other : world.GetUnits())
                {
                    if (!(other instanceof BattleBuildingCommon) || other == ballista)
                    {
                        continue;
                    }
                    BattleBuildingCommon building = (BattleBuildingCommon) other;
                    float centerDistance = CenterDistance(ballista, building);
                    assertTrue(centerDistance >= GameWorld.GOLD_MINE_BUILDING_DISTANCE,
                            "seed " + seed + ": баллиста ближе " + GameWorld.GOLD_MINE_BUILDING_DISTANCE
                                    + " px к зданию " + building.GetClassName() + " (" + centerDistance + " px)");
                }
            }
            assertEquals(GameWorld.BALLISTA_COUNT, ballistaCount, "seed " + seed + ": баллист в мире");
        }
    }

    // Прежний мир из четырёх фракций (Init) получает баллисты на тех же правах.
    @Test
    public void legacyWorldAlsoHasBallistas()
    {
        GameWorld world = new GameWorld();
        world.Init();

        int ballistaCount = 0;
        for (PlacedObject object : world.GetUnits())
        {
            if (object instanceof BuildingBallista)
            {
                ballistaCount++;
            }
        }
        assertEquals(GameWorld.BALLISTA_COUNT, ballistaCount);
    }

    // Пушки: CANNON_COUNT штук, все нейтральны, целиком в мире и не ближе
    // GOLD_MINE_BUILDING_DISTANCE между центрами к ЛЮБОМУ зданию. Ставятся последними
    // из нейтральных строений, поэтому расстояние держат уже они, а не соседи.
    @Test
    public void cannonsStandNeutralAndClearOfEveryBuilding()
    {
        for (int seed = 0; seed < 200; seed++)
        {
            GameWorld world = new GameWorld();
            world.InitTeams(true, new java.util.Random(seed));

            int cannonCount = 0;
            for (PlacedObject object : world.GetUnits())
            {
                if (!(object instanceof BuildingCannon))
                {
                    continue;
                }
                BuildingCannon cannon = (BuildingCannon) object;
                cannonCount++;
                assertEquals(GameWorld.NEUTRAL_FRACTION, cannon.getFraction(),
                        "seed " + seed + ": пушка ставится нейтральной");
                assertTrue(cannon.getX() >= world.getWorldLeft() && cannon.getY() >= world.getWorldBottom()
                                && cannon.getX() + cannon.getWidth() <= world.getWorldRight()
                                && cannon.getY() + cannon.getHeight() <= world.getWorldTop(),
                        "seed " + seed + ": пушка выходит за границы мира");

                for (PlacedObject other : world.GetUnits())
                {
                    if (!(other instanceof BattleBuildingCommon) || other == cannon)
                    {
                        continue;
                    }
                    BattleBuildingCommon building = (BattleBuildingCommon) other;
                    float centerDistance = CenterDistance(cannon, building);
                    assertTrue(centerDistance >= GameWorld.GOLD_MINE_BUILDING_DISTANCE,
                            "seed " + seed + ": пушка ближе " + GameWorld.GOLD_MINE_BUILDING_DISTANCE
                                    + " px к зданию " + building.GetClassName() + " (" + centerDistance + " px)");
                }
            }
            assertEquals(GameWorld.CANNON_COUNT, cannonCount, "seed " + seed + ": пушек в мире");
        }
    }

    // Медицинские палатки: MEDICAL_TENT_COUNT штук, все нейтральные, целиком в мире
    // и не ближе GOLD_MINE_BUILDING_DISTANCE между центрами к ЛЮБОМУ зданию — тому же
    // правилу, что и шахты с колодцами и баллистами, потому что ставятся той же раскладкой.
    @Test
    public void medicalTentsStandNeutralAndClearOfEveryBuilding()
    {
        for (int seed = 0; seed < 200; seed++)
        {
            GameWorld world = new GameWorld();
            world.InitTeams(true, new java.util.Random(seed));

            int tentCount = 0;
            for (PlacedObject object : world.GetUnits())
            {
                if (!(object instanceof BuildingMedicalTent))
                {
                    continue;
                }
                BuildingMedicalTent tent = (BuildingMedicalTent) object;
                tentCount++;
                assertEquals(GameWorld.NEUTRAL_FRACTION, tent.getFraction(),
                        "seed " + seed + ": палатка ставится нейтральной");
                assertTrue(tent.getX() >= world.getWorldLeft() && tent.getY() >= world.getWorldBottom()
                                && tent.getX() + tent.getWidth() <= world.getWorldRight()
                                && tent.getY() + tent.getHeight() <= world.getWorldTop(),
                        "seed " + seed + ": палатка выходит за границы мира");

                for (PlacedObject other : world.GetUnits())
                {
                    if (!(other instanceof BattleBuildingCommon) || other == tent)
                    {
                        continue;
                    }
                    BattleBuildingCommon building = (BattleBuildingCommon) other;
                    float centerDistance = CenterDistance(tent, building);
                    assertTrue(centerDistance >= GameWorld.GOLD_MINE_BUILDING_DISTANCE,
                            "seed " + seed + ": палатка ближе " + GameWorld.GOLD_MINE_BUILDING_DISTANCE
                                    + " px к зданию " + building.GetClassName() + " (" + centerDistance + " px)");
                }
            }
            assertEquals(GameWorld.MEDICAL_TENT_COUNT, tentCount, "seed " + seed + ": палаток в мире");
        }
    }

    // Прежний мир из четырёх фракций (Init) получает палатки на тех же правах.
    @Test
    public void legacyWorldAlsoHasMedicalTents()
    {
        GameWorld world = new GameWorld();
        world.Init();

        int tentCount = 0;
        for (PlacedObject object : world.GetUnits())
        {
            if (object instanceof BuildingMedicalTent)
            {
                tentCount++;
            }
        }
        assertEquals(GameWorld.MEDICAL_TENT_COUNT, tentCount);
    }

    // Аванпосты: OUTPOST_COUNT штук, все нейтральные, целиком в мире и не ближе
    // GOLD_MINE_BUILDING_DISTANCE между центрами к ЛЮБОМУ зданию — тому же правилу,
    // что и шахты с колодцами, баллистами и палатками, потому что ставятся той же раскладкой.
    @Test
    public void outpostsStandNeutralAndClearOfEveryBuilding()
    {
        for (int seed = 0; seed < 200; seed++)
        {
            GameWorld world = new GameWorld();
            world.InitTeams(true, new java.util.Random(seed));

            int outpostCount = 0;
            for (PlacedObject object : world.GetUnits())
            {
                if (!(object instanceof BuildingOutpost))
                {
                    continue;
                }
                BuildingOutpost outpost = (BuildingOutpost) object;
                outpostCount++;
                assertEquals(GameWorld.NEUTRAL_FRACTION, outpost.getFraction(),
                        "seed " + seed + ": аванпост ставится нейтральным");
                assertTrue(outpost.getX() >= world.getWorldLeft() && outpost.getY() >= world.getWorldBottom()
                                && outpost.getX() + outpost.getWidth() <= world.getWorldRight()
                                && outpost.getY() + outpost.getHeight() <= world.getWorldTop(),
                        "seed " + seed + ": аванпост выходит за границы мира");

                for (PlacedObject other : world.GetUnits())
                {
                    if (!(other instanceof BattleBuildingCommon) || other == outpost)
                    {
                        continue;
                    }
                    BattleBuildingCommon building = (BattleBuildingCommon) other;
                    float centerDistance = CenterDistance(outpost, building);
                    assertTrue(centerDistance >= GameWorld.GOLD_MINE_BUILDING_DISTANCE,
                            "seed " + seed + ": аванпост ближе " + GameWorld.GOLD_MINE_BUILDING_DISTANCE
                                    + " px к зданию " + building.GetClassName() + " (" + centerDistance + " px)");
                }
            }
            assertEquals(GameWorld.OUTPOST_COUNT, outpostCount, "seed " + seed + ": аванпостов в мире");
        }
    }

    // Прежний мир из четырёх фракций (Init) получает аванпосты на тех же правах.
    @Test
    public void legacyWorldAlsoHasOutposts()
    {
        GameWorld world = new GameWorld();
        world.Init();

        int outpostCount = 0;
        for (PlacedObject object : world.GetUnits())
        {
            if (object instanceof BuildingOutpost)
            {
                outpostCount++;
            }
        }
        assertEquals(GameWorld.OUTPOST_COUNT, outpostCount);
    }

    // Мастерские инженера: ENGINEERS_WORKSHOP_COUNT штук, все нейтральные, целиком в мире
    // и не ближе GOLD_MINE_BUILDING_DISTANCE между центрами к ЛЮБОМУ зданию — тому же
    // правилу, что и шахты с колодцами, баллистами, палатками и аванпостами.
    @Test
    public void engineersWorkshopsStandNeutralAndClearOfEveryBuilding()
    {
        for (int seed = 0; seed < 200; seed++)
        {
            GameWorld world = new GameWorld();
            world.InitTeams(true, new java.util.Random(seed));

            int workshopCount = 0;
            for (PlacedObject object : world.GetUnits())
            {
                if (!(object instanceof BuildingEngineersWorkshop))
                {
                    continue;
                }
                BuildingEngineersWorkshop workshop = (BuildingEngineersWorkshop) object;
                workshopCount++;
                assertEquals(GameWorld.NEUTRAL_FRACTION, workshop.getFraction(),
                        "seed " + seed + ": мастерская ставится нейтральной");
                assertTrue(workshop.getX() >= world.getWorldLeft() && workshop.getY() >= world.getWorldBottom()
                                && workshop.getX() + workshop.getWidth() <= world.getWorldRight()
                                && workshop.getY() + workshop.getHeight() <= world.getWorldTop(),
                        "seed " + seed + ": мастерская выходит за границы мира");

                for (PlacedObject other : world.GetUnits())
                {
                    if (!(other instanceof BattleBuildingCommon) || other == workshop)
                    {
                        continue;
                    }
                    BattleBuildingCommon building = (BattleBuildingCommon) other;
                    float centerDistance = CenterDistance(workshop, building);
                    assertTrue(centerDistance >= GameWorld.GOLD_MINE_BUILDING_DISTANCE,
                            "seed " + seed + ": мастерская ближе " + GameWorld.GOLD_MINE_BUILDING_DISTANCE
                                    + " px к зданию " + building.GetClassName() + " (" + centerDistance + " px)");
                }
            }
            assertEquals(GameWorld.ENGINEERS_WORKSHOP_COUNT, workshopCount,
                    "seed " + seed + ": мастерских в мире");
        }
    }

    // Прежний мир из четырёх фракций (Init) получает мастерские на тех же правах.
    @Test
    public void legacyWorldAlsoHasEngineersWorkshops()
    {
        GameWorld world = new GameWorld();
        world.Init();

        int workshopCount = 0;
        for (PlacedObject object : world.GetUnits())
        {
            if (object instanceof BuildingEngineersWorkshop)
            {
                workshopCount++;
            }
        }
        assertEquals(GameWorld.ENGINEERS_WORKSHOP_COUNT, workshopCount);
    }

    // Расстояние между центрами зданий: GetDistance считает по левым верхним углам
    // и занижает результат для зданий разных размеров.
    private float CenterDistance(PlacedObject a, PlacedObject b)
    {
        float dx = (a.getX() + a.getWidth() / 2f) - (b.getX() + b.getWidth() / 2f);
        float dy = (a.getY() + a.getHeight() / 2f) - (b.getY() + b.getHeight() / 2f);
        return (float) Math.sqrt(dx * dx + dy * dy);
    }

    private BuildingCore findCoreOf(GameWorld world, Fraction fraction)
    {
        for (PlacedObject object : world.GetUnits())
        {
            if (object instanceof BuildingCore)
            {
                BuildingCore core = (BuildingCore) object;
                if (core.getFraction() == fraction)
                {
                    return core;
                }
            }
        }
        return null;
    }

    // Башня не должна простоять под чужой башней: иначе одна башня бьёт по другой
    // быстрее, чем та успевает ответить, и «Цели в радиусе» показывает цель,
    // которую башня не может поразить.
    @Test
    public void towersOfOpposingTeamsNeverOverlap()
    {
        GameWorld world = new GameWorld();
        world.InitTeams(true, new java.util.Random(1));

        ArrayList<BuildingTower> towers = new ArrayList<BuildingTower>();
        for (PlacedObject object : world.GetUnits())
        {
            if (object instanceof BuildingTower)
            {
                towers.add((BuildingTower) object);
            }
        }
        for (int i = 0; i < towers.size(); i++)
        {
            for (int j = i + 1; j < towers.size(); j++)
            {
                if (towers.get(i).IsEnemy(towers.get(j)))
                {
                    assertFalse(Overlaps(towers.get(i), towers.get(j)),
                            "башни разных команд пересекаются");
                }
            }
        }
    }

    private boolean Overlaps(PlacedObject a, PlacedObject b)
    {
        return a.getX() < b.getX() + b.getWidth()
                && a.getX() + a.getWidth() > b.getX()
                && a.getY() < b.getY() + b.getHeight()
                && a.getY() + a.getHeight() > b.getY();
    }

    // Соседи по команде не враги: башня не считает цель союзника целью. Команда берётся
    // у ядра боевой раскладки, а не пишется руками — в раскладке у каждой фракции своя
    // команда, и любое выдуманное имя команды стало бы союзником по ошибке чужой башне.
    // Это не баг, а поведение команд; тест фиксирует его, чтобы «врагов нет»
    // рядом с союзником не путали с пропуском врага.
    @Test
    public void towerIgnoresAlliesOfTheSameTeam()
    {
        GameWorld world = new GameWorld();
        world.InitTeams(true, new java.util.Random(2));

        BuildingTower tower = findTower(world, "Blue");
        UnitSwordman ally = new UnitSwordman(tower.getX(), tower.getY());
        ally.setFraction(new Fraction("Yellow", null, tower.getFraction().getTeam()));
        world.AddUnit(ally);

        assertFalse(tower.IsEnemy(ally), "фракции одной команды не враги");
    }

    // Враг из другой команды для башни — цель: она должна её поражать.
    @Test
    public void towerTreatsForeignTeamUnitAsEnemyInRange()
    {
        GameWorld world = new GameWorld();
        world.InitTeams(true, new java.util.Random(3));

        BuildingTower tower = findTower(world, "Blue");
        UnitSwordman enemy = new UnitSwordman(tower.getX() + 10, tower.getY());
        enemy.setFraction(new Fraction("Magenta", null, new Team("B")));
        world.AddUnit(enemy);

        assertTrue(tower.IsEnemy(enemy), "фракции разных команд — враги");
        assertTrue(tower.GetDistance(enemy) <= BuildingTower.ATTACK_RANGE);
    }

    private BuildingTower findTower(GameWorld world, String fractionName)
    {
        for (PlacedObject object : world.GetUnits())
        {
            if (object instanceof BuildingTower)
            {
                BuildingTower tower = (BuildingTower) object;
                if (tower.getFraction() != null && fractionName.equals(tower.getFraction().getName()))
                {
                    return tower;
                }
            }
        }
        fail("нет башни фракции " + fractionName);
        return null;
    }

    // Ядро и его башня — одна фракция: башня никогда не считает своё ядро целью.
    @Test
    public void towerNeverTargetsItsOwnCore()
    {
        GameWorld world = new GameWorld();
        world.InitTeams(true, new java.util.Random(4));

        for (PlacedObject object : world.GetUnits())
        {
            if (!(object instanceof BuildingTower))
            {
                continue;
            }
            BuildingTower tower = (BuildingTower) object;
            for (PlacedObject other : world.GetUnits())
            {
                if (other instanceof BuildingCore)
                {
                    BuildingCore core = (BuildingCore) other;
                    if (core.getFraction() == tower.getFraction())
                    {
                        assertFalse(tower.IsEnemy(core), "своё ядро — не враг");
                    }
                }
            }
        }
    }
}