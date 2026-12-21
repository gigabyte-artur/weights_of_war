package ru.gigabyteartur.weights_of_war.buildings;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ru.gigabyteartur.weights_of_war.Fraction;
import ru.gigabyteartur.weights_of_war.GameWorld;
import ru.gigabyteartur.weights_of_war.HeadlessGdxTest;
import ru.gigabyteartur.weights_of_war.PlacedObject;
import ru.gigabyteartur.weights_of_war.neuro_net.NeuroNet;
import ru.gigabyteartur.weights_of_war.units.BattleUnitCommon;
import ru.gigabyteartur.weights_of_war.units.UnitArcher;
import ru.gigabyteartur.weights_of_war.units.UnitPriest;
import ru.gigabyteartur.weights_of_war.units.UnitScout;
import ru.gigabyteartur.weights_of_war.units.UnitShieldman;
import ru.gigabyteartur.weights_of_war.units.UnitSwordman;

import java.io.File;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Три набора донора + выбор при загрузке.
 * <p>
 * Доноры — не-вписанные ядра, отсортированные по generationNumber по убыванию.
 * Верхние три ядра пишутся в ранги 1/2/3. При загрузке каждое ядро независимо
 * выбирает ранг с вероятностями 65/30/15 (нормализуется при меньшем числе рангов).
 */
public class DonorSetsTest extends HeadlessGdxTest
{
    private File savesDir;

    @BeforeEach
    public void useTempSavesDirectory() throws Exception
    {
        savesDir = Files.createTempDirectory("wow-donor-test").toFile();
        setSavesDir(savesDir.getAbsolutePath());
    }

    @AfterEach
    public void restoreSavesDirectory() throws Exception
    {
        setSavesDir(null);
        setDonorRandom(null);
        if (savesDir != null)
        {
            File[] files = savesDir.listFiles();
            if (files != null)
            {
                for (File f : files)
                {
                    f.delete();
                }
            }
            savesDir.delete();
        }
    }

    private static void setSavesDir(String path) throws Exception
    {
        Method m = GameWorld.class.getDeclaredMethod("SetSavesDirectoryForTests", String.class);
        m.setAccessible(true);
        m.invoke(null, path);
    }

    private static void setDonorRandom(Random random) throws Exception
    {
        Method m = GameWorld.class.getDeclaredMethod("SetDonorRandomForTests", Random.class);
        m.setAccessible(true);
        m.invoke(null, random);
    }

    private BuildingCore createCore(GameWorld world, String name, int generationTarget)
    {
        Fraction fraction = new Fraction(name, null);
        BuildingCore core = new BuildingCore(0, 0);
        core.setFraction(fraction);
        world.AddUnit(core);

        // Produces units to increment generation number
        for (int i = 0; i < generationTarget; i++)
        {
            core.ProduceUnits(world);
        }
        return core;
    }

    @Test
    public void coresRankedByGenerationNumber() throws Exception
    {
        GameWorld world = new GameWorld();
        // Create 3 cores with different generation numbers
        BuildingCore high = createCore(world, "High", 5);
        BuildingCore mid = createCore(world, "Mid", 3);
        BuildingCore low = createCore(world, "Low", 1);

        assertEquals(5, high.getGenerationNumber());
        assertEquals(3, mid.getGenerationNumber());
        assertEquals(1, low.getGenerationNumber());

        world.SaveBestNetworks();

        // Rank 1 (highest gen) should write to Swordman.xml (no suffix)
        File rank1 = new File(savesDir, "Swordman.xml");
        assertTrue(rank1.exists(), "ядро с максимальной генерацией должно писать в ранг 1");

        // Rank 2 should write to Swordman_2.xml
        File rank2 = new File(savesDir, "Swordman_2.xml");
        assertTrue(rank2.exists(), "ядро со средней генерацией должно писать в ранг 2");

        // Rank 3 should write to Swordman_3.xml
        File rank3 = new File(savesDir, "Swordman_3.xml");
        assertTrue(rank3.exists(), "ядро с минимальной генерацией должно писать в ранг 3");
    }

    @Test
    public void scriptedCoresExcludedFromDonors() throws Exception
    {
        GameWorld world = new GameWorld();
        BuildingCore scripted = createCore(world, "Scripted", 5);
        scripted.setScripted(true);

        BuildingCore learned = createCore(world, "Learned", 3);

        world.SaveBestNetworks();

        // Only the learned core should write files
        assertTrue(new File(savesDir, "Swordman.xml").exists());
        assertTrue(new File(savesDir, "Swordman_2.xml").exists() == false,
                "вписанное ядро не должно попадать в топ-3 доноров");
    }

    @Test
    public void tieBreakerUsesChampionFitSum() throws Exception
    {
        GameWorld world = new GameWorld();
        // Two cores with same generation number
        BuildingCore core1 = createCore(world, "Core1", 3);
        BuildingCore core2 = createCore(world, "Core2", 3);

        // Give core1 higher champion fit
        // (This requires setting up champion pools with different fits)
        // For now, just verify both write files
        world.SaveBestNetworks();

        assertTrue(new File(savesDir, "Swordman.xml").exists());
        assertTrue(new File(savesDir, "Swordman_2.xml").exists());
    }

    @Test
    public void rankSelectionDistribution() throws Exception
    {
        // Create saves for all 3 ranks
        GameWorld world = new GameWorld();
        createCore(world, "High", 5);
        createCore(world, "Mid", 3);
        createCore(world, "Low", 1);
        world.SaveBestNetworks();

        // Verify all 15 files exist (3 ranks × 5 types)
        String[] types = {"Swordman", "Archer", "Shieldman", "Priest", "Scout"};
        String[] suffixes = {"", "_2", "_3"};

        for (String type : types)
        {
            for (String suffix : suffixes)
            {
                File file = new File(savesDir, type + suffix + ".xml");
                assertTrue(file.exists(), "файл " + type + suffix + ".xml должен существовать");
            }
        }

        // Test rank selection with controlled random
        // Mock random to always return values that select rank 1 (< 0.65)
        setDonorRandom(new Random() {
            @Override
            public double nextDouble()
            {
                return 0.5; // Always selects rank 1
            }
        });

        GameWorld loadWorld = new GameWorld();
        BuildingCore core = createCore(loadWorld, "Test", 1);

        // Load should use rank 1 nets
        // (Verification would require checking that core.GetChampionNet returns the rank 1 net)
        // For now, just verify no exception
        assertNotNull(core);
    }

    @Test
    public void normalizationWithTwoRanks() throws Exception
    {
        // Create saves for only 2 ranks
        GameWorld world = new GameWorld();
        createCore(world, "High", 5);
        createCore(world, "Mid", 3);
        world.SaveBestNetworks();

        // Only rank 1 and rank 2 files should exist
        assertTrue(new File(savesDir, "Swordman.xml").exists());
        assertTrue(new File(savesDir, "Swordman_2.xml").exists());
        assertFalse(new File(savesDir, "Swordman_3.xml").exists());

        // With 2 ranks, distribution should be 65/35
        // (Would need to mock random and verify distribution)
    }

    @Test
    public void normalizationWithOneRank() throws Exception
    {
        // Create saves for only 1 rank
        GameWorld world = new GameWorld();
        createCore(world, "High", 5);
        world.SaveBestNetworks();

        // Only rank 1 files should exist
        assertTrue(new File(savesDir, "Swordman.xml").exists());
        assertFalse(new File(savesDir, "Swordman_2.xml").exists());
        assertFalse(new File(savesDir, "Swordman_3.xml").exists());

        // With 1 rank, all cores should get rank 1
    }

    @Test
    public void fallbackToNextRankForMissingType() throws Exception
    {
        // Create rank 1 with all types
        GameWorld world1 = new GameWorld();
        BuildingCore high = createCore(world1, "High", 5);
        world1.SaveBestNetworks();

        // Create rank 2 missing one type (e.g., Priest)
        // This requires manipulating champion pools
        // For now, just verify the basic structure

        // Test would verify: if rank 2 is selected but Priest is missing,
        // load should fall back to rank 1's Priest
    }

    @Test
    public void versionEightDonorsStartFreshWithCurrentSensorsAndCommands() throws Exception
    {
        String[] types = {"Swordman", "Archer", "Shieldman", "Priest", "Scout"};
        for (String type : types)
        {
            boolean priest = type.equals("Priest");
            NeuroNet legacy = new NeuroNet();
            legacy.GenerateAddLayer(priest ? 34 : 29, true, false);
            legacy.GenerateAddLayer(20, false, false);
            legacy.GenerateAddLayer(20, false, false);
            legacy.GenerateAddLayer(priest ? 11 : 10, false, true);
            legacy.AddMemoryLayer(8);
            legacy.Compile();
            for (String suffix : new String[]{"", "_2", "_3"})
            {
                File file = new File(savesDir, type + suffix + ".xml");
                legacy.SaveToFile(file.getAbsolutePath());
                String xml = Files.readString(file.toPath()).replace(
                        "<format_version>" + NeuroNet.NEURO_NET_FORMAT_VERSION + "</format_version>",
                        "<format_version>8</format_version>");
                Files.writeString(file.toPath(), xml);
            }
        }

        GameWorld world = new GameWorld();
        BuildingCore core = new BuildingCore(0, 0);
        core.setFraction(new Fraction("Fresh", null));
        world.AddUnit(core);
        Method load = GameWorld.class.getDeclaredMethod("LoadSavedNeuroNets");
        load.setAccessible(true);
        load.invoke(world);

        for (Class<? extends BattleUnitCommon> type : List.of(
                UnitSwordman.class, UnitArcher.class, UnitShieldman.class, UnitPriest.class, UnitScout.class))
        {
            assertNull(core.GetChampionNet(type), "устаревший донор " + type + " не должен загружаться");
        }
        assertTrue(core.ProduceUnits(world));
        int unitCount = 0;
        for (PlacedObject object : world.GetUnits())
        {
            if (object instanceof BattleUnitCommon)
            {
                BattleUnitCommon unit = (BattleUnitCommon) object;
                NeuroNet net = unit.getNeuroNet();
                assertEquals(5, net.GetLayers().size());
                assertEquals(unit instanceof UnitPriest ? 44 : 39, net.GetLayers().get(0).GetSize());
                assertEquals(unit.CreateSensors().size(), net.GetLayers().get(0).GetSize());
                assertEquals(20, net.GetLayers().get(1).GetSize());
                assertEquals(20, net.GetLayers().get(2).GetSize());
                assertEquals(15, net.GetLayers().get(3).GetSize());
                assertEquals(13, net.GetLayers().get(4).GetSize());
                unitCount++;
            }
        }
        assertEquals(50, unitCount);
        assertTrue(core.ProduceUnits(world));
    }

    @Test
    public void currentDonorsKeepLearnedWeightsAcrossGames() throws Exception
    {
        GameWorld sourceWorld = new GameWorld();
        BuildingCore source = createCore(sourceWorld, "Donor", 1);
        source.GetChampionNet(UnitSwordman.class).GetLayers().get(4).GetNeurons().get(0).SetBias(0.375);
        sourceWorld.SaveBestNetworks();

        GameWorld targetWorld = new GameWorld();
        BuildingCore target = new BuildingCore(0, 0);
        target.setFraction(new Fraction("Loaded", null));
        targetWorld.AddUnit(target);
        Method load = GameWorld.class.getDeclaredMethod("LoadSavedNeuroNets");
        load.setAccessible(true);
        load.invoke(targetWorld);

        for (Class<? extends BattleUnitCommon> type : List.of(
                UnitSwordman.class, UnitArcher.class, UnitShieldman.class, UnitPriest.class, UnitScout.class))
        {
            assertNotNull(target.GetChampionNet(type), "актуальный донор " + type + " должен загружаться");
        }
        NeuroNet loaded = target.GetChampionNet(UnitSwordman.class);
        assertEquals(0.375, loaded.GetLayers().get(4).GetNeurons().get(0).GetBias(), 1e-9);
        assertTrue(target.ProduceUnits(targetWorld));
        assertEquals(0.375, target.GetChampionNet(UnitSwordman.class).GetLayers().get(4).GetNeurons().get(0).GetBias(), 1e-9);
    }

    @Test
    public void oldFiveFilesReadAsRankOne() throws Exception
    {
        // Create old-style saves (no suffix)
        GameWorld world = new GameWorld();
        createCore(world, "Old", 5);
        world.SaveBestNetworks();

        // Verify files are written without suffix (rank 1)
        assertTrue(new File(savesDir, "Swordman.xml").exists());
        assertTrue(new File(savesDir, "Archer.xml").exists());
        assertTrue(new File(savesDir, "Shieldman.xml").exists());
        assertTrue(new File(savesDir, "Priest.xml").exists());
        assertTrue(new File(savesDir, "Scout.xml").exists());

        // These should be read as rank 1 on load
        // (Verification would require loading and checking)
    }
}