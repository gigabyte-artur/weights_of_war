package ru.gigabyteartur.weights_of_war;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ru.gigabyteartur.weights_of_war.buildings.BuildingBarbarianCamp;
import ru.gigabyteartur.weights_of_war.buildings.BuildingCore;
import ru.gigabyteartur.weights_of_war.buildings.BuildingTower;
import ru.gigabyteartur.weights_of_war.chronicle.BattleChronicle;
import ru.gigabyteartur.weights_of_war.chronicle.ChronicleEvent;

import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Мир ведёт игровые часы и летопись: событие привязано к игровому времени боя, а не
 * к часам машины, иначе два прогона на разной скорости сравнивать нельзя.
 */
public class GameWorldChronicleTest extends HeadlessGdxTest
{
    private static final float DT = 1f / 60f;
    private final Fraction red = new Fraction("Red", null);
    private final Fraction blue = new Fraction("Blue", null);
    private File chroniclesDir;

    @BeforeEach
    public void stubGraphicsAndChroniclesDirectory() throws Exception
    {
        // Кадр 1/60 сек: при скорости 60 один тик мира стоит одна игровая секунда.
        Gdx.graphics = (Graphics) GraphicsReturning(DT);
        chroniclesDir = Files.createTempDirectory("wow-world-chronicle").toFile();
        SetChronicleDirectory(chroniclesDir.getAbsolutePath());
    }

    @AfterEach
    public void restoreChroniclesDirectory()
    {
        // Не null, а общий каталог тестов: после null каждая следующая партия
        // дописывала бы файл в домашний каталог пользователя.
        SetChronicleDirectory(GetChroniclesDirForTests());
        DeleteRecursively(chroniclesDir);
        chroniclesDir.delete();
    }

    private static Object GraphicsReturning(float deltaTime)
    {
        return java.lang.reflect.Proxy.newProxyInstance(
                Graphics.class.getClassLoader(),
                new Class<?>[]{Graphics.class},
                (proxy, method, args) ->
                {
                    if (method.getName().equals("getDeltaTime"))
                    {
                        return deltaTime;
                    }
                    Class<?> t = method.getReturnType();
                    if (t == int.class) return 1280;
                    if (t == float.class) return 0f;
                    if (t == boolean.class) return false;
                    if (t == long.class) return 0L;
                    return null;
                });
    }

    // Часы мира идут в игровых секундах: при скорости 60 и кадре 1/60 тик стоит
    // одна секунда. Реальное время для летописи бесполезно — оно зависит от мощности
    // машины, а не от боя.
    @Test
    public void worldClockCountsGameSeconds()
    {
        GameWorld world = worldWithCores();
        world.setGameSpeed(60f);
        assertEquals(0f, world.GetGameSeconds(), 0.001f);

        for (int tick = 0; tick < 10; tick++)
        {
            world.Update();
        }

        assertEquals(10f, world.GetGameSeconds(), 0.05f);
    }

    // Первый тик открывает летопись: у разбора боя должно быть с чего начинать ленту.
    @Test
    public void firstTickOpensTheChronicle()
    {
        GameWorld world = worldWithCores();
        world.setGameSpeed(60f);

        world.Update();

        assertEquals(ChronicleEvent.Kind.BATTLE_OPENED, world.GetChronicle().GetEvents().get(0).GetKind());
    }

    // Переход состояния внутри тика попадает в летопись сам, без напоминания со
    // стороны вызывающего кода: башню убивают извне, а возрождается она внутри
    // собственного Update по таймеру RESPAWN_TIME — скан обязан заметить оба края.
    @Test
    public void worldTickCapturesTowerDeathAndRebuild()
    {
        GameWorld world = worldWithCores();
        world.setGameSpeed(60f);
        BuildingTower tower = new BuildingTower(6500, 6500);
        tower.setFraction(blue);
        world.AddUnit(tower);
        world.Update();

        tower.setHealth(0);
        world.Update();

        assertTrue(HasEvent(world.GetChronicle(), ChronicleEvent.Kind.BUILDING_DESTROYED),
                "гибель башни записана");

        for (int tick = 0; tick < (int) BuildingTower.RESPAWN_TIME + 3; tick++)
        {
            world.Update();
        }

        assertTrue(HasEvent(world.GetChronicle(), ChronicleEvent.Kind.TOWER_REBUILT),
                "возрождение башни записано");
    }

    // Лагерь появляется и становится ядром вне цикла зданий: ни спавн, ни превращение
    // не видны как переход состояния, поэтому мир сообщает о них сам.
    @Test
    public void campSpawnAndTransformReachesChronicle()
    {
        GameWorld world = worldWithCores();
        world.setGameSpeed(60f);

        for (int tick = 0; tick < (int) GameWorld.CAMP_SPAWN_MIN_SECONDS + 2; tick++)
        {
            world.UpdateBarbarianCamps();
        }
        BuildingBarbarianCamp camp = findCamp(world);
        assertNotNull(camp, "лагерь поставлен");
        assertTrue(HasEvent(world.GetChronicle(), ChronicleEvent.Kind.CAMP_SPAWNED));

        for (int tick = 0; tick < (int) BuildingBarbarianCamp.CAMP_TRANSFORM_TIME + 2; tick++)
        {
            camp.Update(world);
            world.UpdateBarbarianCamps();
        }

        assertTrue(HasEvent(world.GetChronicle(), ChronicleEvent.Kind.CAMP_BECAME_CORE),
                "превращение лагеря в ядро записано");
    }

    // Конец партии выгружает летопись на диск и закрывает её итогом: в памяти лента
    // живёт до выхода из процесса, а headless-батч заканчивается именно выходом.
    // Условие победы требует второго поколения, поэтому ядро победителя предварительно
    // выпускает две волны — как это делает игра.
    @Test
    public void gameOverExportsChronicleFile()
    {
        GameWorld world = worldWithCores();
        world.setGameSpeed(60f);
        world.SetGameNumber(4);
        BuildingCore winner = findCore(world, red);
        winner.ProduceUnits(world);
        winner.ProduceUnits(world);
        findCore(world, blue).setHealth(0);

        world.Update();

        assertTrue(world.IsGameOver(), "партия окончена: ядро синих разрушено на втором поколении");
        File[] files = chroniclesDir.listFiles();
        assertNotNull(files);
        assertEquals(1, files.length, "летопись записана одним файлом");
        assertTrue(files[0].getName().contains("_game-4.xml"), "номер партии в имени файла");
    }

    private GameWorld worldWithCores()
    {
        GameWorld world = new GameWorld();
        // Ядра унесены от угла карты: лагерь ставится в (50, 50), пока границы мира
        // не заданы, и близко к ядру ему не встать по зазору CAMP_BUILDING_DISTANCE.
        world.AddUnit(coreAt(3000, 3000, red));
        world.AddUnit(coreAt(5000, 5000, blue));
        world.UpdateFogOfWar();
        return world;
    }

    private BuildingCore coreAt(int x, int y, Fraction fraction)
    {
        BuildingCore core = new BuildingCore(x, y);
        core.setFraction(fraction);
        return core;
    }

    private static BuildingBarbarianCamp findCamp(GameWorld world)
    {
        for (PlacedObject object : world.GetUnits())
        {
            if (object instanceof BuildingBarbarianCamp)
            {
                return (BuildingBarbarianCamp) object;
            }
        }
        return null;
    }

    private static BuildingCore findCore(GameWorld world, Fraction fraction)
    {
        for (PlacedObject object : world.GetUnits())
        {
            if (object instanceof BuildingCore && ((BuildingCore) object).getFraction() == fraction)
            {
                return (BuildingCore) object;
            }
        }
        return null;
    }

    private static boolean HasEvent(BattleChronicle chronicle, ChronicleEvent.Kind kind)
    {
        ArrayList<ChronicleEvent> events = chronicle.GetEvents();
        for (ChronicleEvent event : events)
        {
            if (event.GetKind() == kind)
            {
                return true;
            }
        }
        return false;
    }

    private static void DeleteRecursively(File file)
    {
        File[] children = file.listFiles();
        if (children != null)
        {
            for (File child : children)
            {
                DeleteRecursively(child);
            }
        }
    }
}
