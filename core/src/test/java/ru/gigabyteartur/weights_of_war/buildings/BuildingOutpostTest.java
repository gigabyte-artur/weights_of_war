package ru.gigabyteartur.weights_of_war.buildings;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ru.gigabyteartur.weights_of_war.Fraction;
import ru.gigabyteartur.weights_of_war.GameWorld;
import ru.gigabyteartur.weights_of_war.HeadlessGdxTest;
import ru.gigabyteartur.weights_of_war.PlacedObject;
import ru.gigabyteartur.weights_of_war.units.BattleUnitCommon;

import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

// Аванпост: захват стандартный (BuildingCapturableNeutral), а польза от него — не польза
// вокруг точки, а якорь спавна волн владельца: новая волна выпускается из случайного
// здания между ядром фракции и всеми её аванпостами.
public class BuildingOutpostTest extends HeadlessGdxTest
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

    // Нейтральный аванпост якорем не становится: волна рождается только из ядра,
    // иначе нейтральное здание спавнило бы волны «ничей» фракции.
    @Test
    public void neutralOutpostIsNotSpawnAnchor() throws Exception
    {
        BuildingCore core = coreAt(0, 0, red);
        BuildingOutpost outpost = outpostAt(2000, 2000);
        GameWorld world = worldOf(core, outpost);
        SetRandom(core, 0.0, 0);   // индекс 0 — единственный кандидат, ядро.

        assertSame(core, core.FindSpawnAnchor(world));
        assertEquals(0, world.GetOwnedOutposts(red).size());
    }

    // Аванпост владельца становится якорем: выбор индекса 1 из {ядро, аванпост}.
    @Test
    public void ownedOutpostBecomesSpawnAnchor() throws Exception
    {
        BuildingCore core = coreAt(0, 0, red);
        BuildingOutpost outpost = outpostAt(2000, 2000);
        outpost.Capture(red);
        GameWorld world = worldOf(core, outpost);
        SetRandom(core, 0.99, 1);  // индекс 1 — аванпост.

        assertSame(outpost, core.FindSpawnAnchor(world));
        assertEquals(1, world.GetOwnedOutposts(red).size());
    }

    // Чужой аванпост чужим якорем не становится: волна рождается только из своих зданий.
    @Test
    public void foreignOutpostIsNotSpawnAnchor() throws Exception
    {
        BuildingCore core = coreAt(0, 0, red);
        BuildingOutpost outpost = outpostAt(2000, 2000);
        outpost.Capture(blue);
        GameWorld world = worldOf(core, outpost);
        SetRandom(core, 0.0, 0);

        assertEquals(0, world.GetOwnedOutposts(red).size());
        assertSame(core, core.FindSpawnAnchor(world));
        assertEquals(1, world.GetOwnedOutposts(blue).size());
    }

    // Волна рождается вокруг якоря: все юниты волны — в радиусе SPAWN_RADIUS от аванпоста,
    // а ядро волны не получает. Якорь фиксируется броском nextInt, остальные броски
    // (пропуск волны, реген центра карты, перенос генов, угол и радиус) держим высокими.
    @Test
    public void waveSpawnsAroundOwnedOutpost() throws Exception
    {
        BuildingCore core = coreAt(0, 0, red);
        BuildingOutpost outpost = outpostAt(2000, 2000);
        outpost.Capture(red);
        GameWorld world = worldOf(core, outpost);
        SetRandom(core, 0.9, 1);

        assertTrue(core.ProduceUnits(world));

        int centerX = outpost.getX() + outpost.getWidth() / 2;
        int centerY = outpost.getY() + outpost.getHeight() / 2;
        int spawned = 0;
        for (PlacedObject object : world.GetUnits())
        {
            if (!(object instanceof BattleUnitCommon))
            {
                continue;
            }
            spawned++;
            float dx = object.getX() - centerX;
            float dy = object.getY() - centerY;
            float distance = (float) Math.sqrt(dx * dx + dy * dy);
            assertTrue(distance <= BuildingCore.SPAWN_RADIUS + 100f,
                    "юнит волны дальше радиуса спавна от аванпоста: " + distance + " px");
        }
        assertEquals(BuildingCore.SWORDMEN_COUNT + BuildingCore.ARCHERS_COUNT
                        + BuildingCore.SHIELDMEN_COUNT + BuildingCore.PRIESTS_COUNT
                        + BuildingCore.SCOUTS_COUNT,
                spawned, "волна выпустила весь отряд");
    }

    // Захват стандартный: здание переходит к атакующему с полным здоровьем и
    // неуязвимостью, переход под контроль второй фракции его не ломает.
    @Test
    public void captureMovesOutpostToAttackerWithProtection()
    {
        BuildingOutpost outpost = outpostAt(0, 0);

        outpost.Capture(red);
        assertEquals(red, outpost.getFraction());
        assertTrue(outpost.IsOwned());
        assertTrue(outpost.IsCaptureProtected());
        assertEquals(BuildingOutpost.DEFAULT_MAX_HEALTH, outpost.getHealth());

        outpost.Capture(blue);
        assertEquals(blue, outpost.getFraction());
        assertTrue(outpost.IsOwned());
    }

    // Подменяет генератор случайных чисел ядра: nextDouble всегда value,
    // nextInt(bound) всегда index (срезается до bound - 1).
    private static void SetRandom(BuildingCore core, double value, int index) throws Exception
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

            @Override
            public int nextInt(int bound)
            {
                return Math.min(index, bound - 1);
            }
        });
    }

    private BuildingOutpost outpostAt(int x, int y)
    {
        BuildingOutpost outpost = new BuildingOutpost(x, y);
        outpost.setFraction(GameWorld.NEUTRAL_FRACTION);
        return outpost;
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