package ru.gigabyteartur.weights_of_war;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics;
import com.badlogic.gdx.graphics.Color;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ru.gigabyteartur.weights_of_war.buildings.BuildingBarbarianCamp;
import ru.gigabyteartur.weights_of_war.buildings.BuildingCore;
import ru.gigabyteartur.weights_of_war.buildings.BuildingTower;
import ru.gigabyteartur.weights_of_war.neuro_net.NeuroNet;
import ru.gigabyteartur.weights_of_war.units.BattleUnitCommon;
import ru.gigabyteartur.weights_of_war.units.UnitArcher;
import ru.gigabyteartur.weights_of_war.units.UnitSwordman;
import ru.gigabyteartur.weights_of_war.training.KillsOnlyFitness;
import ru.gigabyteartur.weights_of_war.training.TrainingProfile;
import ru.gigabyteartur.weights_of_war.world.RunOptions;
import ru.gigabyteartur.weights_of_war.world.WorldFactory;
import ru.gigabyteartur.weights_of_war.world.WorldScenario;
import ru.gigabyteartur.weights_of_war.world.WorldScenarios;

import java.lang.reflect.Proxy;
import java.nio.file.Path;
import java.util.ArrayList;

import static org.junit.jupiter.api.Assertions.*;

class WorldScenarioTest extends HeadlessGdxTest
{
    @TempDir Path directory;

    private RunOptions options()
    {
        return new RunOptions().WithSeed(42).WithNetworkLoading(false).WithNetworkSaving(false);
    }

    private ArrayList<BuildingCore> cores(GameWorld world)
    {
        ArrayList<BuildingCore> result = new ArrayList<>();
        for (PlacedObject object : world.GetUnits())
            if (object instanceof BuildingCore) result.add((BuildingCore) object);
        return result;
    }

    @Test
    void presetsCreateTwoFourAndTenIndependentSides()
    {
        WorldScenario[] scenarios = {WorldScenarios.Duel(), WorldScenarios.Small(), WorldScenarios.Large()};
        int[] counts = {2, 4, 10};
        for (int i = 0; i < scenarios.length; i++)
        {
            ArrayList<BuildingCore> created = cores(WorldFactory.Create(scenarios[i], options()));
            assertEquals(counts[i], created.size());
            for (int a = 0; a < created.size(); a++)
                for (int b = a + 1; b < created.size(); b++)
                    assertTrue(created.get(a).IsEnemy(created.get(b)));
        }
    }

    @Test
    void retreatAndNormalWorldsKeepTheirOwnRules()
    {
        GameWorld retreat = WorldFactory.Create(WorldScenarios.RetreatExperiment(), options());
        GameWorld normal = WorldFactory.Create(WorldScenarios.Small(), options());
        assertEquals(2, retreat.GetUnits().size());
        assertEquals(20000, cores(retreat).get(0).getMaxHealth());
        assertEquals(BuildingCore.DEFAULT_MAX_HEALTH, cores(normal).get(0).getMaxHealth());
        assertTrue(cores(retreat).get(0).ProduceUnits(retreat));
        assertEquals(0, retreat.GetUnits().stream().filter(UnitArcher.class::isInstance).count());
        UnitSwordman standUnit = (UnitSwordman) retreat.GetUnits().stream()
                .filter(UnitSwordman.class::isInstance).findFirst().orElseThrow();
        standUnit.IncreaseFit(50, BattleUnitCommon.FitType.DAMAGE_TO_UNITS);
        standUnit.IncreaseFit(100, BattleUnitCommon.FitType.KILLED_ENEMY_UNIT);
        assertEquals(100, standUnit.getFit());
        UnitSwordman normalUnit = new UnitSwordman(100, 100);
        normal.AddUnit(normalUnit);
        normalUnit.IncreaseFit(50, BattleUnitCommon.FitType.DAMAGE_TO_UNITS);
        assertEquals(50, normalUnit.getFit());
    }

    @Test
    void samePresetAndSeedCreateFreshObjectsAtSamePositions()
    {
        WorldScenario scenario = WorldScenarios.Large();
        ArrayList<BuildingCore> first = cores(WorldFactory.Create(scenario, options()));
        ArrayList<BuildingCore> second = cores(WorldFactory.Create(scenario, options()));
        for (int i = 0; i < first.size(); i++)
        {
            assertNotSame(first.get(i), second.get(i));
            assertNotSame(first.get(i).getFraction(), second.get(i).getFraction());
            assertNotSame(first.get(i).getFraction().getTeam(), second.get(i).getFraction().getTeam());
            assertEquals(first.get(i).getX(), second.get(i).getX());
            assertEquals(first.get(i).getY(), second.get(i).getY());
        }
    }

    @Test
    void trainingOverrideDoesNotChangeWorldComposition()
    {
        GameWorld world = WorldFactory.Create(WorldScenarios.Small(), options()
                .WithTraining(new TrainingProfile(new KillsOnlyFitness(), false, 50, 4, 8)));
        assertEquals(4, cores(world).size());
        assertEquals(4, world.GetUnits().stream().filter(BuildingTower.class::isInstance).count());
        UnitSwordman unit = new UnitSwordman(100, 100);
        world.AddUnit(unit);
        unit.IncreaseFit(50, BattleUnitCommon.FitType.DAMAGE_TO_UNITS);
        unit.IncreaseFit(100, BattleUnitCommon.FitType.KILLED_ENEMY_UNIT);
        assertEquals(100, unit.getFit());
    }

    @Test
    void barbarianOptionControlsLaterSpawnsNotOnlyInitialLayout()
    {
        Graphics previous = Gdx.graphics;
        Gdx.graphics = (Graphics) Proxy.newProxyInstance(Graphics.class.getClassLoader(),
                new Class<?>[]{Graphics.class}, (proxy, method, args) ->
                method.getName().equals("getDeltaTime") ? 1f : method.invoke(previous, args));
        try
        {
            GameWorld enabled = WorldFactory.Create(WorldScenarios.WithBarbarians(WorldScenarios.Duel()), options());
            GameWorld disabled = WorldFactory.Create(WorldScenarios.Duel(), options());
            enabled.setGameSpeed(631);
            disabled.setGameSpeed(631);
            enabled.UpdateBarbarianCamps();
            disabled.UpdateBarbarianCamps();
            assertEquals(1, enabled.GetUnits().stream().filter(BuildingBarbarianCamp.class::isInstance).count());
            assertEquals(0, disabled.GetUnits().stream().filter(BuildingBarbarianCamp.class::isInstance).count());
        }
        finally { Gdx.graphics = previous; }
    }

    @Test
    void completedResultSurvivesCorpseReuseAndNetworkChanges()
    {
        GameWorld world = WorldFactory.Create(WorldScenarios.RetreatExperiment(), options());
        BuildingCore core = cores(world).get(0);
        UnitSwordman unit = new UnitSwordman(100, 100);
        unit.setFraction(core.getFraction());
        NeuroNet network = BattleUnitCommon.CreateNeuroNetUnit();
        unit.setNeuroNet(network);
        unit.setFit(500);
        world.AddUnit(unit);
        unit.setHealth(0);
        // Стенд отступления дисконтирует фит мёртвого юнита штрафом за смерть 0.5.
        assertEquals(250, core.GetChampionFit(UnitSwordman.class));
        assertNotSame(network, core.GetChampionNet(UnitSwordman.class));
        unit.Reset(200, 200);
        unit.ResetUnitState();
        unit.setNeuroNet(BattleUnitCommon.CreateNeuroNetUnit());
        assertEquals(0, unit.getFit());
        assertEquals(250, core.GetChampionFit(UnitSwordman.class));
    }

    @Test
    void normalProfileDoesNotArchiveDeadUnits()
    {
        GameWorld world = WorldFactory.Create(WorldScenarios.Small(), options());
        BuildingCore core = cores(world).get(0);
        UnitSwordman unit = new UnitSwordman(100, 100);
        unit.setFraction(core.getFraction());
        unit.setNeuroNet(BattleUnitCommon.CreateNeuroNetUnit());
        unit.setFit(500);
        world.AddUnit(unit);
        unit.setHealth(0);
        assertEquals(0, core.GetChampionFit(UnitSwordman.class));
    }

    @Test
    void saveAndLoadDirectoriesBelongToEachWorld()
    {
        Path firstDir = directory.resolve("first");
        Path secondDir = directory.resolve("second");
        GameWorld first = WorldFactory.Create(WorldScenarios.RetreatExperiment(), options()
                .WithSavesDirectory(firstDir.toString()).WithNetworkSaving(true));
        GameWorld second = WorldFactory.Create(WorldScenarios.RetreatExperiment(), options()
                .WithSavesDirectory(secondDir.toString()).WithNetworkSaving(true));
        cores(first).get(0).SetNeuroNets(BattleUnitCommon.CreateNeuroNetUnit(), null, null, null, null);
        first.SaveBestNetworks();
        assertTrue(firstDir.resolve("Swordman.xml").toFile().exists());
        assertFalse(secondDir.resolve("Swordman.xml").toFile().exists());
        second.SaveBestNetworks();
        GameWorld loaded = WorldFactory.Create(WorldScenarios.RetreatExperiment(), options()
                .WithSavesDirectory(firstDir.toString()).WithNetworkLoading(true));
        assertNotNull(cores(loaded).get(0).GetChampionNet(UnitSwordman.class));
    }

    @Test
    void disabledSavingDoesNotCreateDirectory()
    {
        Path target = directory.resolve("disabled");
        GameWorld world = WorldFactory.Create(WorldScenarios.Small(), options().WithSavesDirectory(target.toString()));
        cores(world).get(0).SetNeuroNets(BattleUnitCommon.CreateNeuroNetUnit(), null, null, null, null);
        world.SaveBestNetworks();
        assertFalse(target.toFile().exists());
    }

    @Test
    void commandLineOptionsSelectFitnessLimitsAndSaveMode()
    {
        RunOptions parsed = new RunOptions().ReadArguments(new String[]{"--seed", "42", "--fitness", "kills",
                "--generations", "5", "--seconds", "10", "--speed", "3", "--no-load", "--no-save"}, 0);
        GameWorld world = WorldFactory.Create(WorldScenarios.Small(), parsed);
        assertEquals(3f, world.getGameSpeed());
        UnitSwordman unit = new UnitSwordman();
        world.AddUnit(unit);
        unit.IncreaseFit(50, BattleUnitCommon.FitType.DAMAGE_TO_UNITS);
        assertEquals(0, unit.getFit());
        assertThrows(IllegalArgumentException.class, () -> new RunOptions().ReadArguments(new String[]{"--seed"}, 0));
        assertThrows(IllegalArgumentException.class, () -> new RunOptions().ReadArguments(new String[]{"--unknown"}, 0));
        assertThrows(IllegalArgumentException.class, () -> new RunOptions().ReadArguments(new String[]{"--fitness", "unknown"}, 0));
    }

    @Test
    void explicitTimeLimitEndsWorldWithoutGenerationProgress()
    {
        Graphics previous = Gdx.graphics;
        Gdx.graphics = (Graphics) Proxy.newProxyInstance(Graphics.class.getClassLoader(),
                new Class<?>[]{Graphics.class}, (proxy, method, args) ->
                method.getName().equals("getDeltaTime") ? 1f : method.invoke(previous, args));
        try
        {
            GameWorld world = WorldFactory.Create(WorldScenarios.Duel(), options().WithTimeLimit(2f));
            world.Update();
            assertTrue(world.IsGameOver());
            assertEquals(2f, world.GetGameSeconds());
        }
        finally { Gdx.graphics = previous; }
    }

    @Test
    void changingScenarioTrainingDoesNotWriteNormalSaves()
    {
        GameWorld.SetSavesDirectoryForTests(directory.toString());
        try
        {
            WorldScenario custom = WorldScenarios.Small().WithTraining(TrainingProfile.KillsOnly());
            GameWorld world = WorldFactory.Create(custom, options().WithNetworkSaving(true));
            cores(world).get(0).SetNeuroNets(BattleUnitCommon.CreateNeuroNetUnit(), null, null, null, null);
            world.SaveBestNetworks();
            assertFalse(directory.resolve("Swordman.xml").toFile().exists());
            assertTrue(directory.resolve("experiments/small/Swordman.xml").toFile().exists());
        }
        finally { GameWorld.SetSavesDirectoryForTests(null); }
    }

    @Test
    void waveCountsAllowDisablingSwordmenWithoutDisablingOtherTypes()
    {
        GameWorld world = WorldFactory.Create(WorldScenarios.Duel().WithRules(
                WorldScenarios.Duel().getRules().WithWaveCounts(0, 2, 0, 0, 0)), options());
        assertTrue(cores(world).get(0).ProduceUnits(world));
        assertEquals(0, world.GetUnits().stream().filter(UnitSwordman.class::isInstance).count());
        assertEquals(2, world.GetUnits().stream().filter(UnitArcher.class::isInstance).count());
    }

    @Test
    void batchSeedAdvancesWithoutMutatingOriginalOptions()
    {
        RunOptions base = options();
        ArrayList<BuildingCore> first = cores(WorldFactory.Create(WorldScenarios.Small(), base.ForGame(1)));
        ArrayList<BuildingCore> next = cores(WorldFactory.Create(WorldScenarios.Small(), base.ForGame(2)));
        ArrayList<BuildingCore> expected = cores(WorldFactory.Create(WorldScenarios.Small(), options().WithSeed(43)));
        ArrayList<BuildingCore> original = cores(WorldFactory.Create(WorldScenarios.Small(), base));
        assertNotEquals(first.get(0).getX(), next.get(0).getX());
        assertEquals(expected.get(0).getX(), next.get(0).getX());
        assertEquals(first.get(0).getX(), original.get(0).getX());
    }

    @Test
    void customScenarioSharesTeamsOnlyWithinItsOwnWorld()
    {
        Color color = new Color(Color.RED);
        ArrayList<WorldScenario.CoreSpec> specs = new ArrayList<>();
        specs.add(new WorldScenario.CoreSpec("First", "Allies", color, 0f, 0f));
        specs.add(new WorldScenario.CoreSpec("Second", "Allies", color, 1f, 0f, true));
        specs.add(new WorldScenario.CoreSpec("Third", "Enemy", color, 1f, 1f));
        WorldScenario scenario = new WorldScenario("custom", "Custom", specs,
                WorldScenarios.Duel().getRules(), null, false, 0f);
        color.set(Color.BLUE);
        specs.clear();
        ArrayList<BuildingCore> created = cores(WorldFactory.Create(scenario, options()));
        assertEquals(3, created.size());
        assertSame(created.get(0).getFraction().getTeam(), created.get(1).getFraction().getTeam());
        assertFalse(created.get(0).IsEnemy(created.get(1)));
        assertTrue(created.get(0).IsEnemy(created.get(2)));
        assertTrue(created.get(1).isScripted());
        assertEquals(Color.RED, scenario.getCores().get(0).getColor());
        assertThrows(UnsupportedOperationException.class, () -> scenario.getCores().clear());
    }

    @Test
    void fractionalPassiveIncomeAccumulatesOnlyInConfiguredWorld()
    {
        Graphics previous = Gdx.graphics;
        Gdx.graphics = (Graphics) Proxy.newProxyInstance(Graphics.class.getClassLoader(),
                new Class<?>[]{Graphics.class}, (proxy, method, args) ->
                method.getName().equals("getDeltaTime") ? 1f : method.invoke(previous, args));
        try
        {
            GameWorld earning = WorldFactory.Create(WorldScenarios.Duel().WithRules(
                    WorldScenarios.Duel().getRules().WithEconomy(0, 0.5f, 10f)), options().WithGameSpeed(1f));
            // нулевая ставка для сравнения: Standard теперь даёт 100/мин, поэтому
            // мир «без дохода» строится явным WithGoldIncome(0).
            GameWorld normal = WorldFactory.Create(WorldScenarios.Duel().WithRules(
                    WorldScenarios.Duel().getRules().WithGoldIncome(0f)), options().WithGameSpeed(1f));
            BuildingCore first = cores(earning).get(0);
            BuildingCore second = cores(normal).get(0);
            second.setGold(0);
            first.Update(earning);
            assertEquals(0, first.getGold());
            first.Update(earning);
            second.Update(normal);
            assertEquals(1, first.getGold());
            assertEquals(0, second.getGold());
        }
        finally { Gdx.graphics = previous; }
    }

    @Test
    void generationLimitFromOptionsEndsTheCreatedWorld()
    {
        GameWorld world = WorldFactory.Create(WorldScenarios.Duel(), options().WithMaxGenerations(1));
        world.Update();
        assertEquals(1, cores(world).get(0).getGenerationNumber());
        assertTrue(world.IsGameOver());
    }

    @Test
    void invalidScenarioIsRejectedBeforeWorldCreation()
    {
        assertThrows(IllegalArgumentException.class, () -> WorldScenarios.Find("missing"));
    }

    @Test
    void duelCornersWorldPlacesTwoCoresInOppositeCornersOfSmallMap()
    {
        GameWorld world = WorldFactory.Create(WorldScenarios.DuelCorners(), options());

        assertEquals(4000, world.getWorldRight());
        assertEquals(4000, world.getWorldTop());

        ArrayList<BuildingCore> created = cores(world);
        assertEquals(2, created.size());
        int bottomLeft = 0;
        int topRight = 0;
        for (BuildingCore core : created)
        {
            if (core.getX() == 0 && core.getY() == 0)
            {
                bottomLeft++;
            }
            if (core.getX() + core.getWidth() == 4000 && core.getY() + core.getHeight() == 4000)
            {
                topRight++;
            }
        }
        assertEquals(1, bottomLeft);
        assertEquals(1, topRight);

        // Только ядра и башни фракций: нейтральных строений и лагерей варваров нет.
        assertEquals(2, world.GetUnits().stream().filter(BuildingTower.class::isInstance).count());
        assertEquals(4, world.GetUnits().size());
    }

    @Test
    void allWorldsCarryFlatPassiveGoldIncomeExceptRetreatOverride()
    {
        // 100 золота в минуту на ядро безусловно — правило Standard() для всех миров.
        // Стенд retreat задаёт собственную ставку 10/сек явно и остаётся при своём.
        for (WorldScenario scenario : WorldScenarios.All())
        {
            if (scenario.getId().equals("retreat"))
            {
                assertEquals(10f, scenario.getRules().getGoldPerSecond(), 1e-4f,
                        scenario.getId() + " сохраняет свою ставку дохода");
                continue;
            }
            assertEquals(100f / 60f, scenario.getRules().getGoldPerSecond(), 1e-4f,
                    scenario.getId() + " должен давать 100 золота в минуту");
        }
    }

    @Test
    void duelCornersCoreEarnsFlatHundredGoldPerGameMinute()
    {
        Graphics previous = Gdx.graphics;
        Gdx.graphics = (Graphics) Proxy.newProxyInstance(Graphics.class.getClassLoader(),
                new Class<?>[]{Graphics.class}, (proxy, method, args) ->
                method.getName().equals("getDeltaTime") ? 1f : method.invoke(previous, args));
        try
        {
            GameWorld world = WorldFactory.Create(WorldScenarios.DuelCorners(), options().WithGameSpeed(60f));
            BuildingCore core = cores(world).get(0);
            core.setGold(0);
            // Один кадр = 60 игровых секунд = одна игровая минута: начисляется
            // ровно 100 золота. На волну золота не хватает — ядро молчит.
            core.Update(world);
            assertEquals(100, core.getGold());
        }
        finally { Gdx.graphics = previous; }
    }

    @Test
    void mapSizeOverrideRejectsNonPositiveValues()
    {
        WorldScenario base = WorldScenarios.Duel();
        assertThrows(IllegalArgumentException.class, () -> base.WithMapSize(0, 4000));
        assertThrows(IllegalArgumentException.class, () -> base.WithMapSize(4000, -1));
    }
}
