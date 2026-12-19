package ru.gigabyteartur.weights_of_war.chronicle;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ru.gigabyteartur.weights_of_war.Fraction;
import ru.gigabyteartur.weights_of_war.GameWorld;
import ru.gigabyteartur.weights_of_war.HeadlessGdxTest;
import ru.gigabyteartur.weights_of_war.PlacedObject;
import ru.gigabyteartur.weights_of_war.buildings.BuildingCore;
import ru.gigabyteartur.weights_of_war.buildings.BuildingTower;
import ru.gigabyteartur.weights_of_war.commands.CommandAttackTarget;
import ru.gigabyteartur.weights_of_war.testutil.TestUnit;

import java.lang.reflect.Proxy;
import java.util.ArrayList;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Виновник разрушения приходит из приказа атаки: только там здание теряет здоровье до
 * нуля, и только там ещё известно, кто бил. Летопись читает отметку в том же тике.
 */
public class ChronicleAttributionTest extends HeadlessGdxTest
{
    private static final float DT = 1f / 60f;
    private final Fraction red = new Fraction("Red", null);
    private final Fraction cyan = new Fraction("Cyan", null);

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

    // Удар по башне оставляет на ней отметку: класс атакующего — не только фракция,
    // потому что постмортем спрашивает «чем снесли», а не только «кто».
    @Test
    public void attackOrderMarksTargetWithAttackerFractionAndClass()
    {
        TestUnit attacker = attackerAt(0, 0);
        BuildingTower tower = towerAt(30, 0, 10);
        GameWorld world = worldOf(attacker, tower, coreAt(0, 300));

        new CommandAttackTarget(tower).Execute(attacker, world);

        assertSame(red, tower.GetLastAttackerFraction());
        assertEquals("Тест", tower.GetLastAttackerClass());
    }

    // Сквозной прогон: башня снята юнитом, и в летописи стоит не голое «разрушено»,
    // а разрушено с именем виновника — иначе лента не отвечает на главный вопрос боя.
    @Test
    public void towerKilledByUnitIsChronicaledWithAttacker()
    {
        TestUnit attacker = attackerAt(0, 0);
        BuildingTower tower = towerAt(30, 0, 10);
        GameWorld world = worldOf(attacker, tower, coreAt(0, 300));
        ArrayList<PlacedObject> units = world.GetUnits();
        BattleChronicle chronicle = new BattleChronicle();
        chronicle.Scan(units, 0f);

        new CommandAttackTarget(tower).Execute(attacker, world);
        chronicle.Scan(units, 145f);

        ChronicleEvent event = chronicle.GetEvents().get(chronicle.GetEvents().size() - 1);
        assertEquals(ChronicleEvent.Kind.BUILDING_DESTROYED, event.GetKind());
        assertSame(cyan, event.GetVictim());
        assertSame(red, event.GetActor());
        assertEquals("Тест", event.GetAttackerClass());
    }

    private TestUnit attackerAt(int x, int y)
    {
        TestUnit attacker = new TestUnit(x, y);
        attacker.setFraction(red);
        attacker.setDamage(1000);
        attacker.setAttackRange(500);
        attacker.setSightRange(1000);
        return attacker;
    }

    private BuildingTower towerAt(int x, int y, int health)
    {
        BuildingTower tower = new BuildingTower(x, y);
        tower.setFraction(cyan);
        tower.setInitialHealth(health);
        return tower;
    }

    private BuildingCore coreAt(int x, int y)
    {
        BuildingCore core = new BuildingCore(x, y);
        core.setFraction(red);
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
