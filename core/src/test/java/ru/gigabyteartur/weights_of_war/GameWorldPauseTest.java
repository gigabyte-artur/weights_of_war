package ru.gigabyteartur.weights_of_war;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ru.gigabyteartur.weights_of_war.buildings.BuildingCore;
import ru.gigabyteartur.weights_of_war.testutil.TestUnit;

import java.lang.reflect.Proxy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Пауза останавливает симуляцию боя, не останавливая игру: мир не двигает юнитов,
 * не ведёт часы и не пишет летопись, поэтому снятая пауза продолжает ровно тот бой,
 * который игрок оставил.
 */
public class GameWorldPauseTest extends HeadlessGdxTest
{
    private static final float DT = 1f / 60f;
    private final Fraction red = new Fraction("Red", null);

    @BeforeEach
    public void stubGraphics()
    {
        // Кадр 1/60 сек: при скорости 60 один тик мира стоит одна игровая секунда.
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
                    if (t == int.class) return 1280;
                    if (t == float.class) return 0f;
                    if (t == boolean.class) return false;
                    if (t == long.class) return 0L;
                    return null;
                });
    }

    // На паузе тик обязан быть пустым целиком: и часы, и летопись, и восстановление
    // здоровья юнита. Часы стоят сами по себе ещё ничего не значат — они последние в
    // Update, а юнит мог обновляться и до них.
    @Test
    public void pausedWorldFreezesTheBattle()
    {
        GameWorld world = worldWithWoundedUnit();
        world.Update();
        world.setPaused(true);
        assertTrue(world.isPaused(), "пауза установлена");

        float seconds = world.GetGameSeconds();
        int events = world.GetChronicle().GetEvents().size();
        int health = woundedUnit(world).getHealth();

        for (int tick = 0; tick < 20; tick++)
        {
            world.Update();
        }

        assertEquals(seconds, world.GetGameSeconds(), 0.001f, "игровые часы на паузе стоят");
        assertEquals(events, world.GetChronicle().GetEvents().size(), "летопись на паузе не пишется");
        assertEquals(health, woundedUnit(world).getHealth(), "юнит на паузе не лечится");
    }

    // Снятая пауза продолжает тот же бой, а не начинает новый: часы и реген
    // возвращаются к жизни на том же месте.
    @Test
    public void unpausingResumesTheSameBattle()
    {
        GameWorld world = worldWithWoundedUnit();
        world.Update();
        world.setPaused(true);
        for (int tick = 0; tick < 20; tick++)
        {
            world.Update();
        }
        float seconds = world.GetGameSeconds();
        int health = woundedUnit(world).getHealth();

        world.setPaused(false);
        assertFalse(world.isPaused(), "пауза снята");
        for (int tick = 0; tick < 20; tick++)
        {
            world.Update();
        }

        assertTrue(world.GetGameSeconds() > seconds, "после снятия паузы часы идут");
        assertTrue(woundedUnit(world).getHealth() > health, "после снятия паузы юнит лечится");
    }

    // Раненый юнит нужен, чтобы заморозку было видно не только по часам: реген
    // здоровья идёт внутри BattleUnitCommon.Update и не зависит от границ мира.
    private GameWorld worldWithWoundedUnit()
    {
        GameWorld world = new GameWorld();
        world.setGameSpeed(60f);
        // Ядро нужно, чтобы партия не выглядела проигранной: мёртвый мир не
        // обновляется даже без паузы, и тест проверял бы не паузу.
        BuildingCore core = new BuildingCore(3000, 3000);
        core.setFraction(red);
        world.AddUnit(core);

        TestUnit unit = new TestUnit(1000, 1000);
        unit.setFraction(red);
        unit.setHealth(10);
        world.AddUnit(unit);
        return world;
    }

    private TestUnit woundedUnit(GameWorld world)
    {
        for (PlacedObject object : world.GetUnits())
        {
            if (object instanceof TestUnit)
            {
                return (TestUnit) object;
            }
        }
        throw new IllegalStateException("раненого юнита нет в мире");
    }
}
