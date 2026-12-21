package ru.gigabyteartur.weights_of_war;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ru.gigabyteartur.weights_of_war.buildings.BuildingCore;
import ru.gigabyteartur.weights_of_war.commands.CommandMoveToOwnCore;
import ru.gigabyteartur.weights_of_war.commands.OrderTracker;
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
import java.lang.reflect.Proxy;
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

    // Заглушка графики с фиксированной дельтой времени: юнит.Update читает
    // Gdx.graphics.getDeltaTime(), а headless-бэкенд всегда отдаёт 0.
    private static Graphics graphicsStub(float delta)
    {
        return (Graphics) Proxy.newProxyInstance(Graphics.class.getClassLoader(),
                new Class<?>[]{Graphics.class},
                (proxy, method, args) ->
                {
                    if (method.getName().equals("getDeltaTime"))
                    {
                        return delta;
                    }
                    Class<?> type = method.getReturnType();
                    if (type == int.class) return 0;
                    if (type == float.class) return 0f;
                    if (type == boolean.class) return false;
                    if (type == long.class) return 0L;
                    return null;
                });
    }

    // Реген стенда отступления: 5 HP/сек, в стандартном мире — 1 HP/сек. Без быстрого
    // регена долечивание раненого (~60 с) длиннее его жизни под ударом (~2.5 с при
    // 8 HP/сек урона), и отход физически невозможен — быстрый реген удлиняет
    // горизонт фитнесса раненого юнита, не подменяя его решения.
    @Test
    public void retreatStandRegeneratesFivePerSecondStandardOne()
    {
        Graphics previous = Gdx.graphics;
        // Дельта 0.5 с при скорости игры 2× (дефолт RunOptions) — ровно одна игровая секунда.
        Gdx.graphics = graphicsStub(0.5f);
        try
        {
            GameWorld stand = standWorld(42);
            UnitSwordman standUnit = new UnitSwordman(600, 300);
            stand.AddUnit(standUnit);
            standUnit.setHealth(50);
            standUnit.Update(stand);
            assertEquals(55, standUnit.getHealth(), "мечник стенда лечится 5 HP за секунду");

            GameWorld duel = WorldFactory.Create(WorldScenarios.Duel(), new RunOptions()
                    .WithSeed(42).WithSavesDirectory(savesDir.getAbsolutePath()));
            UnitSwordman duelUnit = new UnitSwordman(600, 300);
            duel.AddUnit(duelUnit);
            duelUnit.setHealth(50);
            duelUnit.Update(duel);
            assertEquals(51, duelUnit.getHealth(), "мечник стандартного мира лечится 1 HP за секунду");
        }
        finally
        {
            Gdx.graphics = previous;
        }
    }

    // Режим 10: пока горит сигнал «под атакой», реген стенда делится на 3 —
    // 50→51 HP за игровую секунду вместо 50→55 (дезэнгейдж возвращает полный реген,
    // держать бой в критическом состоянии дороже). В стандартном мире делитель 1:
    // под атакой реген не слабее обычного.
    @Test
    public void attackedUnitRegeneratesThreeTimesSlowerOnStand()
    {
        Graphics previous = Gdx.graphics;
        Gdx.graphics = graphicsStub(0.5f);
        try
        {
            GameWorld stand = standWorld(42);
            UnitSwordman standUnit = new UnitSwordman(600, 300);
            stand.AddUnit(standUnit);
            standUnit.setHealth(50);
            standUnit.MarkAttacked();
            standUnit.Update(stand);
            assertEquals(51, standUnit.getHealth(), "под атакой реген стенда 5/3 HP в секунду");

            GameWorld duel = WorldFactory.Create(WorldScenarios.Duel(), new RunOptions()
                    .WithSeed(42).WithSavesDirectory(savesDir.getAbsolutePath()));
            UnitSwordman duelUnit = new UnitSwordman(600, 300);
            duel.AddUnit(duelUnit);
            duelUnit.setHealth(50);
            duelUnit.MarkAttacked();
            duelUnit.Update(duel);
            assertEquals(51, duelUnit.getHealth(), "в стандартном мире под атакой реген не слабее");
        }
        finally
        {
            Gdx.graphics = previous;
        }
    }

    // Режим 10: раненый юнит (<20% HP) на стенде движется в 1.5 раза быстрее —
    // 150 px за игровую секунду вместо 100: побег рвёт контакт с преследователем
    // той же скорости. Здоровый юнит стенда и раненый в стандартном мире — 100 px.
    @Test
    public void woundedUnitsMoveOneAndHalfFasterOnStand()
    {
        Graphics previous = Gdx.graphics;
        Gdx.graphics = graphicsStub(0.5f);
        try
        {
            GameWorld stand = standWorld(42);
            UnitSwordman wounded = new UnitSwordman(100, 100);
            wounded.setHealth(15);
            stand.AddUnit(wounded);
            wounded.setTarget(400, 100);
            wounded.MoveToTarget(stand);
            assertEquals(250, wounded.getX(), "раненый на стенде проходит 150 px за игровую секунду");

            UnitSwordman healthy = new UnitSwordman(100, 300);
            stand.AddUnit(healthy);
            healthy.setTarget(400, 300);
            healthy.MoveToTarget(stand);
            assertEquals(200, healthy.getX(), "здоровый юнит проходит 100 px как прежде");

            GameWorld duel = WorldFactory.Create(WorldScenarios.Duel(), new RunOptions()
                    .WithSeed(42).WithSavesDirectory(savesDir.getAbsolutePath()));
            UnitSwordman duelWounded = new UnitSwordman(100, 100);
            duelWounded.setHealth(15);
            duel.AddUnit(duelWounded);
            duelWounded.setTarget(400, 100);
            duelWounded.MoveToTarget(duel);
            assertEquals(200, duelWounded.getX(), "в стандартном мире раненый проходит 100 px");
        }
        finally
        {
            Gdx.graphics = previous;
        }
    }

    // --- спавн только мечников ---

    // Правила стенда: угроза НЕ сжигает приказ — «К ядру» живёт до истечения срока
    // 5–10 секунд, даже если юнита бьют (решение сети не отменяется механикой).
    // В обычном мире тот же удар сжигает приказ немедленно.
    @Test
    public void standOrdersSurviveAttacksWhileStandardOrdersBurn()
    {
        GameWorld stand = standWorld(42);
        UnitSwordman standUnit = new UnitSwordman(600, 300);
        stand.AddUnit(standUnit);
        assertFalse(stand.getRules().isInterruptOrdersOnThreat(), "правила стенда — без прерываний по угрозе");
        OrderTracker tracker = new OrderTracker();
        tracker.Begin(9, new CommandMoveToOwnCore());
        assertTrue(tracker.IsActive());
        standUnit.MarkAttacked();
        assertFalse(tracker.Advance(0.1f, standUnit, stand),
                "на стенде удар не сжигает приказ «К ядру»");
        assertTrue(tracker.IsActive(), "приказ «К ядру» живёт дальше");

        GameWorld normal = WorldFactory.Create(WorldScenarios.Duel(), new RunOptions()
                .WithSeed(42).WithSavesDirectory(savesDir.getAbsolutePath()));
        assertTrue(normal.getRules().isInterruptOrdersOnThreat(), "стандартный мир — прерывания по угрозе как прежде");
        UnitSwordman duelUnit = new UnitSwordman(600, 300);
        normal.AddUnit(duelUnit);
        OrderTracker duelTracker = new OrderTracker();
        duelTracker.Begin(9, new CommandMoveToOwnCore());
        duelUnit.MarkAttacked();
        assertTrue(duelTracker.Advance(0.1f, duelUnit, normal),
                "в обычном мире удар сжигает приказ");
        assertFalse(duelTracker.IsActive());
    }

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
        // должны дойти до пула чемпионов ядра. Стенд отступления применяет
        // штраф за смерть 0.5: в пул попадает половина фита погибшего.
        assertTrue(core.ProduceUnits(world));
        assertEquals(250, core.GetChampionFit(UnitSwordman.class),
                "фит умершего юнита попадает в пул чемпионов с половинным штрафом за смерть");
        NeuroNet champion = core.GetChampionNet(UnitSwordman.class);
        assertNotNull(champion);
        assertEquals(0.5 * axons, weightSum(champion), 1e-9,
                "сеть чемпиона — копия сети умершего убийцы");
    }

    // Штраф за смерть применяется только к мёртвым юнитам и только там, где
    // профиль обучения его задал: живой фит не дисконтируется нигде, юнит без
    // мира и мир Standard() (штраф 1) показывают честный фит.
    @Test
    public void deathPenaltyDiscountsOnlyDeadUnitsOfTheRetreatStand()
    {
        GameWorld world = standWorld(42);
        UnitSwordman unit = new UnitSwordman(10, 10);
        world.AddUnit(unit);
        unit.setFit(500);
        assertEquals(500, unit.getSelectionFit(), "живой юнит стенда — фит без штрафа");
        assertEquals(0.5f, world.getTraining().getDeathFitPenalty(), 1e-6,
                "профиль обучения стенда — штраф за смерть 0.5");

        unit.setHealth(0);
        assertTrue(unit.IsDead());
        assertEquals(250, unit.getSelectionFit(), "мёртвый юнит стенда — половина фита");
        assertEquals(500, unit.getFit(), "getFit() остаётся честным фитом");

        GameWorld standard = new GameWorld();
        standard.InitTeams(true, new Random(42));
        UnitSwordman duelist = new UnitSwordman(10, 10);
        standard.AddUnit(duelist);
        duelist.setFit(500);
        assertEquals(1f, standard.getTraining().getDeathFitPenalty(), 1e-6,
                "профиль Standard() — штрафа за смерть нет");
        duelist.setHealth(0);
        assertEquals(500, duelist.getSelectionFit(), "мёртвый юнит обычного мира — фит без штрафа");

        UnitSwordman orphan = new UnitSwordman(10, 10);
        orphan.setFit(500);
        orphan.setHealth(0);
        assertEquals(500, orphan.getSelectionFit(), "юнит без мира — без штрафа");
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