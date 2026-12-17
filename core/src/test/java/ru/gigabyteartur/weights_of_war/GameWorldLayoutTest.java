package ru.gigabyteartur.weights_of_war;

import org.junit.jupiter.api.Test;
import ru.gigabyteartur.weights_of_war.buildings.BattleBuildingCommon;
import ru.gigabyteartur.weights_of_war.buildings.BuildingCore;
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

    // Соседи по команде (Blue и Yellow — обе команда A) не враги: их башня не считает
    // целью. Это не баг, а поведение команд; тест фиксирует его, чтобы «врагов нет»
    // рядом с союзником не путали с пропуском врага.
    @Test
    public void towerIgnoresAlliesOfTheSameTeam()
    {
        GameWorld world = new GameWorld();
        world.InitTeams(true, new java.util.Random(2));

        BuildingTower tower = findTower(world, "Blue");
        UnitSwordman ally = new UnitSwordman(tower.getX(), tower.getY());
        ally.setFraction(new Fraction("Yellow", null, new Team("A")));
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