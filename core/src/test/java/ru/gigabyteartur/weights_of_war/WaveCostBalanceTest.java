package ru.gigabyteartur.weights_of_war;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ru.gigabyteartur.weights_of_war.buildings.BuildingCore;
import ru.gigabyteartur.weights_of_war.buildings.BuildingGoldMine;
import ru.gigabyteartur.weights_of_war.buildings.BuildingTower;
import ru.gigabyteartur.weights_of_war.testutil.TestUnit;

import java.lang.reflect.Field;
import java.lang.reflect.Proxy;

import static org.junit.jupiter.api.Assertions.*;

// Балансный патч: цена волны зависит от места фракции в ряду по числу живых юнитов.
// Меньшинство платит 800 и 900, большинство — 1500 и 1250, середина остаётся на 1000.
public class WaveCostBalanceTest extends HeadlessGdxTest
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

    // --- Ступени цен ---

    @Test
    public void waveCostRisesWithPopulationTier()
    {
        GameWorld world = new GameWorld();
        BuildingCore weakest = AddFaction(world, "A", 1);
        BuildingCore second = AddFaction(world, "B", 2);
        BuildingCore middle = AddFaction(world, "C", 3);
        BuildingCore secondTop = AddFaction(world, "D", 4);
        BuildingCore leader = AddFaction(world, "E", 5);

        // Пять разных численностей = пять ступеней: две нижние со скидкой, две
        // верхние со штрафом, ровно середина без изменения цены.
        assertEquals(800, world.GetWaveCost(weakest.getFraction()));
        assertEquals(900, world.GetWaveCost(second.getFraction()));
        assertEquals(1000, world.GetWaveCost(middle.getFraction()));
        assertEquals(1250, world.GetWaveCost(secondTop.getFraction()));
        assertEquals(1500, world.GetWaveCost(leader.getFraction()));
    }

    @Test
    public void equalPopulationsGetNoModifier()
    {
        GameWorld world = new GameWorld();
        BuildingCore a = AddFaction(world, "A", 3);
        BuildingCore b = AddFaction(world, "B", 3);
        BuildingCore c = AddFaction(world, "C", 3);

        // Одна ступень на всех — патч молчит, иначе вся партия стартовала бы с
        // одинаковым штрафом и скидкой одновременно.
        assertEquals(1000, world.GetWaveCost(a.getFraction()));
        assertEquals(1000, world.GetWaveCost(b.getFraction()));
        assertEquals(1000, world.GetWaveCost(c.getFraction()));
    }

    @Test
    public void singleFactionGetNoModifier()
    {
        GameWorld world = new GameWorld();
        BuildingCore only = AddFaction(world, "A", 7);

        assertEquals(1000, world.GetWaveCost(only.getFraction()));
    }

    @Test
    public void tiedFactionsShareOneTier()
    {
        GameWorld world = new GameWorld();
        BuildingCore a1 = AddFaction(world, "A1", 1);
        BuildingCore a2 = AddFaction(world, "A2", 1);
        BuildingCore b1 = AddFaction(world, "B1", 5);
        BuildingCore b2 = AddFaction(world, "B2", 5);

        // Равные численности занимают одну ступень, а не разыгрывают места:
        // иначе порядок внутри ничьей зависел бы от позиции в списке юнитов.
        assertEquals(800, world.GetWaveCost(a1.getFraction()));
        assertEquals(800, world.GetWaveCost(a2.getFraction()));
        assertEquals(1500, world.GetWaveCost(b1.getFraction()));
        assertEquals(1500, world.GetWaveCost(b2.getFraction()));
    }

    @Test
    public void middleOfThreeTiersStaysNeutral()
    {
        GameWorld world = new GameWorld();
        BuildingCore weak = AddFaction(world, "A", 1);
        BuildingCore mid = AddFaction(world, "B", 3);
        BuildingCore strong = AddFaction(world, "C", 9);

        assertEquals(800, world.GetWaveCost(weak.getFraction()));
        assertEquals(1000, world.GetWaveCost(mid.getFraction()));
        assertEquals(1500, world.GetWaveCost(strong.getFraction()));
    }

    // --- Кто участвует в ранжении ---

    @Test
    public void factionWithoutLivingCoreLeavesTheRanking()
    {
        GameWorld world = new GameWorld();
        BuildingCore a = AddFaction(world, "A", 3);
        BuildingCore b = AddFaction(world, "B", 4);
        BuildingCore dead = AddFaction(world, "C", 9);
        dead.setHealth(0);   // ядро разрушено — его фракция больше не производит волн

        // Разгромленная фракция с самым большим войском не должна занимать верх
        // таблицы и «тянуть» вниз живых: штраф платят те, кто ещё производит.
        assertEquals(800, world.GetWaveCost(a.getFraction()));
        assertEquals(1500, world.GetWaveCost(b.getFraction()));
    }

    @Test
    public void buildingsDoNotCountAsUnits()
    {
        GameWorld world = new GameWorld();
        BuildingCore poor = AddFaction(world, "A", 0);
        Fraction poorFraction = poor.getFraction();
        BuildingTower tower = new BuildingTower(300, 300);
        tower.setFraction(poorFraction);
        world.AddUnit(tower);
        BuildingGoldMine mine = new BuildingGoldMine(600, 600);
        mine.setFraction(poorFraction);
        world.AddUnit(mine);
        BuildingCore rich = AddFaction(world, "B", 2);

        // Со зданиями на стороне «A» было бы равенство и цена 1000 у обеих фракций.
        assertEquals(800, world.GetWaveCost(poorFraction));
        assertEquals(1500, world.GetWaveCost(rich.getFraction()));
    }

    @Test
    public void deadUnitsDoNotCount()
    {
        GameWorld world = new GameWorld();
        BuildingCore a = AddFaction(world, "A", 0);
        BuildingCore b = AddFaction(world, "B", 3);
        for (TestUnit unit : unitsOf(world, b.getFraction()))
        {
            unit.setHealth(0);
        }

        // Считались бы мёртвые — был бы разрыв 3:0 и цены 800/1500. С нулями у
        // обеих ступень одна и патч выключается.
        assertEquals(1000, world.GetWaveCost(a.getFraction()));
        assertEquals(1000, world.GetWaveCost(b.getFraction()));
    }

    @Test
    public void unknownFractionGetBaseCost()
    {
        GameWorld world = new GameWorld();
        AddFaction(world, "A", 4);

        Fraction outsider = new Fraction("Ghost", null);
        assertEquals(BuildingCore.WAVE_COST, world.GetWaveCost(outsider));
        assertEquals(BuildingCore.WAVE_COST, world.GetWaveCost(null));
    }

    // --- Цена применяется к производству ---

    @Test
    public void leaderWaitsUntilItAccumulatesPenalizedCost() throws Exception
    {
        GameWorld world = new GameWorld();
        AddFaction(world, "A", 1);
        BuildingCore leader = AddFaction(world, "B", 5);
        // Ровно базовая тысяча: на волну середняка её хватает, на лидерскую — нет.
        SetGold(leader, BuildingCore.WAVE_COST);

        leader.Update(world);

        // Порог, а не только списание: лидер волну не выпускает и кулдаун не взводит,
        // он копит до своей цены.
        assertEquals(0, leader.getGenerationNumber());
        assertEquals(BuildingCore.WAVE_COST, leader.getGold());
        assertEquals(0f, leader.getProductionCooldown(), 1e-4f);
    }

    @Test
    public void leaderPaysFullPenaltyOnWave() throws Exception
    {
        GameWorld world = new GameWorld();
        AddFaction(world, "A", 1);
        BuildingCore leader = AddFaction(world, "B", 5);
        SetGold(leader, BuildingCore.WAVE_COST_PENALTY_TOP);

        leader.Update(world);

        assertEquals(1, leader.getGenerationNumber());
        assertEquals(0, leader.getGold());
        assertEquals(BuildingCore.PRODUCTION_COOLDOWN, leader.getProductionCooldown(), 1e-4f);
    }

    @Test
    public void weakestFactionSpendsOnlyDiscountedCost() throws Exception
    {
        GameWorld world = new GameWorld();
        BuildingCore weakest = AddFaction(world, "A", 1);
        AddFaction(world, "B", 5);
        SetGold(weakest, BuildingCore.WAVE_COST_DISCOUNT_LAST);

        weakest.Update(world);

        assertEquals(1, weakest.getGenerationNumber());
        assertEquals(0, weakest.getGold());
    }

    @Test
    public void rankingRefreshesOnNextWorldTick() throws Exception
    {
        GameWorld world = new GameWorld();
        BuildingCore a = AddFaction(world, "A", 0);
        BuildingCore b = AddFaction(world, "B", 4);
        SetGold(a, 0);
        SetGold(b, 0);   // ни одно ядро не произведёт волну и не сдвинет численности
        assertEquals(800, world.GetWaveCost(a.getFraction()));

        for (TestUnit unit : unitsOf(world, b.getFraction()))
        {
            unit.setHealth(0);
        }
        // Снимок тика: пока мир не тикнул, цена не пересчитывается — все ядра
        // одного тика играют против одного и того же рейтинга.
        assertEquals(800, world.GetWaveCost(a.getFraction()));

        world.Update();

        assertEquals(1000, world.GetWaveCost(a.getFraction()));
    }

    // --- Сборка мира под тест ---

    // Фракция с живым ядром и заданным числом живых юнитов.
    private BuildingCore AddFaction(GameWorld world, String name, int unitCount)
    {
        Fraction fraction = new Fraction(name, null);
        BuildingCore core = new BuildingCore(0, 0);
        core.setFraction(fraction);
        world.AddUnit(core);
        for (int i = 0; i < unitCount; i++)
        {
            TestUnit unit = new TestUnit(200 + i * 20, 200);
            unit.setFraction(fraction);
            world.AddUnit(unit);
        }
        return core;
    }

    private java.util.ArrayList<TestUnit> unitsOf(GameWorld world, Fraction fraction)
    {
        java.util.ArrayList<TestUnit> found = new java.util.ArrayList<TestUnit>();
        for (PlacedObject object : world.GetUnits())
        {
            if (object instanceof TestUnit && ((BattleObject) object).getFraction() == fraction)
            {
                found.add((TestUnit) object);
            }
        }
        return found;
    }

    private static void SetGold(BuildingCore core, int value) throws Exception
    {
        Field field = BuildingCore.class.getDeclaredField("gold");
        field.setAccessible(true);
        field.set(core, value);
    }
}
