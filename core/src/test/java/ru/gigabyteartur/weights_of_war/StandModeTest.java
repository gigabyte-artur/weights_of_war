package ru.gigabyteartur.weights_of_war;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ru.gigabyteartur.weights_of_war.buildings.BuildingCore;
import ru.gigabyteartur.weights_of_war.neuro_net.Axon;
import ru.gigabyteartur.weights_of_war.neuro_net.Layer;
import ru.gigabyteartur.weights_of_war.neuro_net.NeuroNet;
import ru.gigabyteartur.weights_of_war.neuro_net.Neuron;
import ru.gigabyteartur.weights_of_war.units.BattleUnitCommon;
import ru.gigabyteartur.weights_of_war.units.UnitSwordman;
import ru.gigabyteartur.weights_of_war.world.RunOptions;
import ru.gigabyteartur.weights_of_war.world.WorldFactory;
import ru.gigabyteartur.weights_of_war.world.WorldScenarios;

import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

public class StandModeTest extends HeadlessGdxTest
{
    private File savesDir;

    @BeforeEach
    public void tempSaves() throws Exception
    {
        savesDir = Files.createTempDirectory("wow-stand-saves").toFile();
        GameWorld.SetSavesDirectoryForTests(savesDir.getAbsolutePath());
    }

    @AfterEach
    public void restore()
    {
        GameWorld.SetSavesDirectoryForTests(null);
        if (savesDir != null)
        {
            File[] fs = savesDir.listFiles();
            if (fs != null)
            {
                for (File f : fs)
                {
                    f.delete();
                }
            }
            savesDir.delete();
        }
    }

    private GameWorld standWorld(long seed)
    {
        return WorldFactory.Create(WorldScenarios.RetreatExperiment(), new RunOptions()
                .WithSeed(seed).WithSavesDirectory(savesDir.getAbsolutePath()));
    }

    private int countOf(GameWorld world, Class<?> type)
    {
        int n = 0;
        for (PlacedObject object : world.GetUnits())
        {
            if (type.isInstance(object))
            {
                n++;
            }
        }
        return n;
    }

    // Сумма весов всех аксонов сети — отпечаток для сравнения копий.
    private static double weightSum(NeuroNet net)
    {
        double sum = 0;
        for (Layer layer : net.GetLayers())
        {
            for (Neuron neuron : layer.GetNeurons())
            {
                for (Axon axon : neuron.GetAxons())
                {
                    sum += axon.GetWeight();
                }
            }
        }
        return sum;
    }

    // --- состав мира стенда ---

    @Test
    public void standWorldHasTwoCoresAndNothingElse()
    {
        GameWorld world = standWorld(42);
        assertEquals(2, countOf(world, BuildingCore.class), "на стенде два ядра");
        assertEquals(2, world.GetUnits().size(), "на стенде нет башен, нейтральных зданий и лагерей");

        // Ядра в 400 px друг от друга (= SPAWN_RADIUS): диски спавна перекрываются,
        // контакт волн гарантирован, разбежавшиеся одиночки остаются в зоне боя.
        ArrayList<BuildingCore> cores = new ArrayList<>();
        for (PlacedObject object : world.GetUnits())
        {
            if (object instanceof BuildingCore)
            {
                cores.add((BuildingCore) object);
            }
        }
        double distance = cores.get(0).GetDistance(cores.get(1));
        assertTrue(distance < 700, "ядра стенда близко: контакт волн гарантирован, d=" + distance);
    }

    @Test
    public void normalModeKeepsFullWorld()
    {
        GameWorld world = new GameWorld();
        world.InitTeams(true, new Random(42));
        assertEquals(4, countOf(world, BuildingCore.class));
        assertTrue(world.GetUnits().size() > 4,
                "обычный мир содержит башни и нейтральные здания");
    }

    // --- прочность ядер ---

    @Test
    public void standCoreIsDurableAndNormalCoreIsNot()
    {
        GameWorld world = standWorld(42);
        for (PlacedObject object : world.GetUnits())
        {
            if (object instanceof BuildingCore)
            {
                assertEquals(20000, ((BuildingCore) object).getMaxHealth(),
                        "ядро стенда прочное: партия не кончается на 3-4 поколении");
            }
        }

        GameWorld normal = new GameWorld();
        normal.InitTeams(true, new Random(42));
        for (PlacedObject object : normal.GetUnits())
        {
            if (object instanceof BuildingCore)
            {
                assertEquals(BuildingCore.DEFAULT_MAX_HEALTH, ((BuildingCore) object).getMaxHealth(),
                        "обычное ядро — прочность как прежде");
            }
        }
    }

    // --- спавн только мечников ---

    @Test
    public void standWaveSpawnsOnlySwordmen()
    {
        GameWorld world = standWorld(42);
        BuildingCore core = (BuildingCore) world.GetUnits().get(0);
        assertTrue(core.ProduceUnits(world));
        assertTrue(core.ProduceUnits(world));
        assertEquals(2 * BuildingCore.SWORDMEN_COUNT, countOf(world, UnitSwordman.class));
        assertEquals(2 + 2 * BuildingCore.SWORDMEN_COUNT, world.GetUnits().size(),
                "волна стенда не добавляет юнитов других типов");
    }

    // --- фитнесс: только убийства ---

    @Test
    public void standFitnessCountsOnlyKills()
    {
        GameWorld world = standWorld(42);
        UnitSwordman unit = new UnitSwordman(10, 10);
        world.AddUnit(unit);
        unit.IncreaseFit(50, BattleUnitCommon.FitType.DAMAGE_TO_UNITS);
        assertEquals(0, unit.getFit(), "урон по юнитам на стенде не считается");
        unit.IncreaseFit(200, BattleUnitCommon.FitType.DAMAGE_TO_BUILDINGS);
        assertEquals(0, unit.getFit(), "урон по зданиям на стенде не считается");
        unit.IncreaseFit(100, BattleUnitCommon.FitType.KILLED_ENEMY_UNIT);
        assertEquals(100, unit.getFit(), "убийство на стенде считается");
        unit.IncreaseFit(10, BattleUnitCommon.FitType.CAPTURED_BUILDING);
        assertEquals(100, unit.getFit(), "захват на стенде не считается");
        unit.IncreaseFit(30, BattleUnitCommon.FitType.STUCK_PENALTY);
        assertEquals(100, unit.getFit(), "штраф за застой на стенде не считается");
    }

    @Test
    public void normalModeFitnessStillCountsDamage()
    {
        UnitSwordman unit = new UnitSwordman(10, 10);
        unit.IncreaseFit(50, BattleUnitCommon.FitType.DAMAGE_TO_UNITS);
        assertEquals(50, unit.getFit(), "вне стенда урон по юнитам считается как прежде");
    }

    // --- сохранение результатов умерших ---

    @Test
    public void deadKillerBecomesChampionOfNextWave()
    {
        GameWorld world = standWorld(7);
        BuildingCore core = (BuildingCore) world.GetUnits().get(0);
        assertTrue(core.ProduceUnits(world));

        // Один мечник становится «убийцей»: характерная сеть (все веса 0.5),
        // высокий фит — и погибает.
        UnitSwordman killer = null;
        for (PlacedObject object : world.GetUnits())
        {
            if (object instanceof UnitSwordman)
            {
                killer = (UnitSwordman) object;
                break;
            }
        }
        assertNotNull(killer);
        NeuroNet net = BattleUnitCommon.CreateNeuroNetUnit();
        int axons = 0;
        for (Layer layer : net.GetLayers())
        {
            for (Neuron neuron : layer.GetNeurons())
            {
                for (Axon axon : neuron.GetAxons())
                {
                    axon.SetWeight(0.5);
                    axons++;
                }
            }
        }
        killer.setNeuroNet(net);
        killer.setFit(500);
        killer.setHealth(0);
        assertTrue(killer.IsDead());

        // Следующая волна: отбор берёт и мёртвого убийцу — его сеть и фит
        // должны дойти до пула чемпионов ядра.
        assertTrue(core.ProduceUnits(world));
        assertEquals(500, core.GetChampionFit(UnitSwordman.class),
                "фит умершего юнита попадает в пул чемпионов");
        NeuroNet champion = core.GetChampionNet(UnitSwordman.class);
        assertNotNull(champion);
        assertEquals(0.5 * axons, weightSum(champion), 1e-9,
                "сеть чемпиона — копия сети умершего убийцы");
    }

    @Test
    public void getTopUnitsIncludesDeadButAliveSelectionDoesNot()
    {
        GameWorld world = standWorld(7);
        BuildingCore core = (BuildingCore) world.GetUnits().get(0);
        assertTrue(core.ProduceUnits(world));

        UnitSwordman dead = null;
        for (PlacedObject object : world.GetUnits())
        {
            if (object instanceof UnitSwordman)
            {
                dead = (UnitSwordman) object;
                break;
            }
        }
        dead.setFit(500);
        dead.setHealth(0);

        ArrayList<UnitSwordman> topAny = world.GetTopUnits(UnitSwordman.class, 5, core.getFraction());
        assertFalse(topAny.isEmpty());
        assertEquals(500, topAny.get(0).getFit(), "GetTopUnits отдаёт мёртвого лидера первым");
        assertTrue(topAny.get(0).IsDead());

        ArrayList<UnitSwordman> topAlive = world.GetTopAliveUnits(UnitSwordman.class, 5, core.getFraction());
        for (UnitSwordman unit : topAlive)
        {
            assertFalse(unit.IsDead(), "GetTopAliveUnits по-прежнему исключает мёртвых");
        }
    }
}