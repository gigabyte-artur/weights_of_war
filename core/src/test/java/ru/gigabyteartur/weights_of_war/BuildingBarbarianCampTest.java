package ru.gigabyteartur.weights_of_war;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ru.gigabyteartur.weights_of_war.buildings.BuildingBarbarianCamp;
import ru.gigabyteartur.weights_of_war.buildings.BuildingCore;

import java.lang.reflect.Proxy;

import static org.junit.jupiter.api.Assertions.*;

// Лагерь варваров: отсчёт превращения в игровом времени, замена лагеря ядром
// и палитра цветов фракции варваров.
public class BuildingBarbarianCampTest extends HeadlessGdxTest
{
    private static final float DT = 1f / 60f;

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

    // Скорость 6 при кадре 1/60 — одна игровая секунда за 10 кадров: три игровые
    // минуты (CAMP_TRANSFORM_TIME) проходят за 1800 кадров.
    @Test
    public void campTransformsAfterThreeGameMinutes()
    {
        BuildingBarbarianCamp camp = newCamp(100, 100);
        GameWorld world = new GameWorld();
        world.setGameSpeed(6f);

        for (int tick = 0; tick < 1799; tick++)
        {
            camp.Update(world);
        }
        assertFalse(camp.IsTransformReady(), "за 1799 кадров до трёх игровых минут не доходит");

        camp.Update(world);
        assertTrue(camp.IsTransformReady());
    }

    // Разрушенный лагерь в ядро не превращается: отсчёт идёт только по живым.
    @Test
    public void deadCampDoesNotTransform()
    {
        BuildingBarbarianCamp camp = newCamp(100, 100);
        camp.setInitialHealth(0);
        GameWorld world = new GameWorld();
        world.setGameSpeed(60f);

        for (int tick = 0; tick < 1800; tick++)
        {
            camp.Update(world);
        }

        assertFalse(camp.IsTransformReady());
    }

    // Мир заменяет переживший отсчёт лагерь ядром на его месте: скриптовая
    // стратегия, стартовое золото и цвет из палитры.
    @Test
    public void worldReplacesCampWithScriptedCore()
    {
        GameWorld world = new GameWorld();
        world.setGameSpeed(6f);
        BuildingBarbarianCamp camp = newCamp(500, 500);
        world.AddUnit(camp);

        // UpdateBarbarianCamps дёргается раз в 10 кадров: та копит игровой отсчёт
        // спавна лагерей, и за 1800 кадров он не должен дойти до минимального
        // интервала — иначе мир добавит новый лагерь и проверка исчезновения лопнет.
        for (int tick = 0; tick < 1800; tick++)
        {
            camp.Update(world);
            if (tick % 10 == 9)
            {
                world.UpdateBarbarianCamps();
            }
        }

        for (PlacedObject object : world.GetUnits())
        {
            assertFalse(object instanceof BuildingBarbarianCamp, "лагерь должен исчезнуть");
        }
        BuildingCore core = findCore(world);
        assertTrue(core.isScripted());
        assertEquals(GameWorld.BARBARIAN_START_GOLD, core.getGold());
        assertEquals(GameWorld.BARBARIAN_FRACTION_NAME, core.getFraction().getName());
        assertEquals(GameWorld.BARBARIAN_COLOR_PALETTE[0], core.getFraction().getColor());
        // Центр лагеря (540, 540) сохраняется: ядро 100x100 встаёт на (490, 490).
        assertEquals(490, core.getX());
        assertEquals(490, core.getY());
    }

    // Лагерей может быть сколько угодно: два лагеря дают два ядра разных цветов.
    @Test
    public void twoCampsBecomeCoresWithDifferentColors()
    {
        GameWorld world = new GameWorld();
        world.setGameSpeed(6f);
        BuildingBarbarianCamp first = newCamp(500, 500);
        BuildingBarbarianCamp second = newCamp(1500, 1500);
        world.AddUnit(first);
        world.AddUnit(second);

        for (int tick = 0; tick < 1800; tick++)
        {
            first.Update(world);
            second.Update(world);
            if (tick % 10 == 9)
            {
                world.UpdateBarbarianCamps();
            }
        }

        int cores = 0;
        java.util.List<BuildingCore> found = new java.util.ArrayList<>();
        for (PlacedObject object : world.GetUnits())
        {
            assertFalse(object instanceof BuildingBarbarianCamp);
            if (object instanceof BuildingCore)
            {
                cores++;
                found.add((BuildingCore) object);
            }
        }
        assertEquals(2, cores);
        assertNotEquals(found.get(0).getFraction().getColor(), found.get(1).getFraction().getColor(),
                "два ядра варваров должны получить разные цвета палитры");
    }

    // Палитра пропускает занятый цвет: первый свободный — следующий в списке.
    @Test
    public void paletteSkipsUsedColors()
    {
        GameWorld world = new GameWorld();
        BuildingCore used = new BuildingCore(0, 0);
        used.setFraction(new Fraction("Red", GameWorld.BARBARIAN_COLOR_PALETTE[0]));
        world.AddUnit(used);

        assertEquals(GameWorld.BARBARIAN_COLOR_PALETTE[1], world.FindFreeBarbarianColor());
    }

    // Цвет разрушенной фракции не держится: он снова доступен палитре.
    @Test
    public void paletteFreesColorsOfDeadFactions()
    {
        GameWorld world = new GameWorld();
        BuildingCore used = new BuildingCore(0, 0);
        used.setFraction(new Fraction("Red", GameWorld.BARBARIAN_COLOR_PALETTE[0]));
        used.setInitialHealth(0);
        world.AddUnit(used);

        assertEquals(GameWorld.BARBARIAN_COLOR_PALETTE[0], world.FindFreeBarbarianColor());
    }

    // До минимального интервала спавн не происходит.
    @Test
    public void noCampBeforeMinSpawnInterval()
    {
        GameWorld world = new GameWorld();
        world.Init();
        world.setGameSpeed(60f);

        for (int tick = 0; tick < (int) GameWorld.CAMP_SPAWN_MIN_SECONDS - 1; tick++)
        {
            world.UpdateBarbarianCamps();
        }

        assertEquals(0, countCamps(world));
    }

    // За максимальный интервал лагерь гарантированно появляется, и он нейтральный.
    @Test
    public void spawnerAddsNeutralCampWithinMaxInterval()
    {
        GameWorld world = new GameWorld();
        world.Init();
        world.setGameSpeed(60f);

        for (int tick = 0; tick < (int) GameWorld.CAMP_SPAWN_MAX_SECONDS; tick++)
        {
            world.UpdateBarbarianCamps();
        }

        assertTrue(countCamps(world) >= 1, "за максимальный интервал респавна лагерь должен появиться");
        for (PlacedObject object : world.GetUnits())
        {
            if (object instanceof BuildingBarbarianCamp)
            {
                assertEquals(GameWorld.NEUTRAL_FRACTION, ((BuildingBarbarianCamp) object).getFraction());
            }
        }
    }

    private static BuildingBarbarianCamp newCamp(int x, int y)
    {
        BuildingBarbarianCamp camp = new BuildingBarbarianCamp(x, y);
        camp.setFraction(GameWorld.NEUTRAL_FRACTION);
        return camp;
    }

    private static BuildingCore findCore(GameWorld world)
    {
        for (PlacedObject object : world.GetUnits())
        {
            if (object instanceof BuildingCore)
            {
                return (BuildingCore) object;
            }
        }
        throw new AssertionError("ядро не найдено");
    }

    private static int countCamps(GameWorld world)
    {
        int count = 0;
        for (PlacedObject object : world.GetUnits())
        {
            if (object instanceof BuildingBarbarianCamp)
            {
                count++;
            }
        }
        return count;
    }
}