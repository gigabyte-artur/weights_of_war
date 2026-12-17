package ru.gigabyteartur.weights_of_war;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ru.gigabyteartur.weights_of_war.buildings.BuildingCore;
import ru.gigabyteartur.weights_of_war.buildings.BuildingGoldMine;

import java.lang.reflect.Proxy;

import static org.junit.jupiter.api.Assertions.*;

// Доход золотой шахты (20 золота в игровую секунду владельцу) и правила захвата.
public class BuildingGoldMineTest extends HeadlessGdxTest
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

    // Скорость 6 при кадре 1/60 — ровно одна игровая секунда за 10 кадров, поэтому
    // начисление выходит целым каждый кадр и округление накопителя не съедает золото.
    @Test
    public void ownedMinePaysGoldPerGameSecond()
    {
        BuildingCore core = new BuildingCore(0, 0);
        core.setFraction(red);
        BuildingGoldMine mine = new BuildingGoldMine(100, 100);
        mine.Capture(red);
        GameWorld world = new GameWorld();
        world.setGameSpeed(6f);
        world.AddUnit(core);
        world.AddUnit(mine);

        for (int tick = 0; tick < 10; tick++)
        {
            mine.Update(world);
        }

        assertEquals(BuildingCore.START_GOLD + BuildingGoldMine.GOLD_PER_SECOND, core.getGold());
    }

    // «Учти игровую скорость»: за одно и то же число кадров скорость 6 даёт вдвое
    // больше золота, чем скорость 3.
    @Test
    public void incomeScalesWithGameSpeed()
    {
        BuildingCore fastCore = new BuildingCore(0, 0);
        fastCore.setFraction(red);
        BuildingCore slowCore = new BuildingCore(0, 0);
        slowCore.setFraction(blue);
        BuildingGoldMine fastMine = new BuildingGoldMine(100, 100);
        fastMine.Capture(red);
        BuildingGoldMine slowMine = new BuildingGoldMine(400, 400);
        slowMine.Capture(blue);

        GameWorld fastWorld = new GameWorld();
        fastWorld.setGameSpeed(6f);
        fastWorld.AddUnit(fastCore);
        fastWorld.AddUnit(fastMine);
        GameWorld slowWorld = new GameWorld();
        slowWorld.setGameSpeed(3f);
        slowWorld.AddUnit(slowCore);
        slowWorld.AddUnit(slowMine);

        for (int tick = 0; tick < 10; tick++)
        {
            fastMine.Update(fastWorld);
            slowMine.Update(slowWorld);
        }

        int slowIncome = slowCore.getGold() - BuildingCore.START_GOLD;
        int fastIncome = fastCore.getGold() - BuildingCore.START_GOLD;
        assertTrue(slowIncome > 0, "на скорости 3 за 10 кадров тоже что-то начислено");
        assertEquals(2 * slowIncome, fastIncome);
    }

    // Нейтральная шахта никому не платит: доход начинается с захвата.
    @Test
    public void neutralMinePaysNothing()
    {
        BuildingCore core = new BuildingCore(0, 0);
        core.setFraction(red);
        BuildingGoldMine mine = new BuildingGoldMine(100, 100);
        mine.setFraction(GameWorld.NEUTRAL_FRACTION);
        GameWorld world = new GameWorld();
        world.setGameSpeed(60f);
        world.AddUnit(core);
        world.AddUnit(mine);

        for (int tick = 0; tick < 60; tick++)
        {
            mine.Update(world);
        }

        assertEquals(BuildingCore.START_GOLD, core.getGold());
        assertEquals(0f, mine.getGoldRemainder(), "нейтральная шахта даже не копит остаток");
    }

    // Дробный остаток меньше единицы не начисляется, а дожидается следующей единицы.
    @Test
    public void fractionalIncomeAccumulatesBeforePayout()
    {
        BuildingCore core = new BuildingCore(0, 0);
        core.setFraction(red);
        BuildingGoldMine mine = new BuildingGoldMine(100, 100);
        mine.Capture(red);
        GameWorld world = new GameWorld();
        world.setGameSpeed(1f);
        world.AddUnit(core);
        world.AddUnit(mine);

        mine.Update(world);

        assertEquals(BuildingCore.START_GOLD, core.getGold(), "за один кадр игровой прибыли не хватает на единицу золота");
        assertTrue(mine.getGoldRemainder() > 0f, "остаток копится, а не теряется");
    }

    // Ядра нет вовсе — начисление уходит в никуда и не превращается в долг шахты.
    @Test
    public void incomeWithoutCoreIsNotBanked()
    {
        BuildingGoldMine mine = new BuildingGoldMine(100, 100);
        mine.Capture(red);
        GameWorld world = new GameWorld();
        world.setGameSpeed(60f);
        world.AddUnit(mine);

        mine.Update(world);

        assertEquals(0f, mine.getGoldRemainder(), "остаток списывается, а не растёт до бесконечности");
    }

    // Разрушенное ядро дохода не получает: золото теряется, а не копится.
    @Test
    public void incomeSkipsDestroyedCore()
    {
        BuildingCore core = new BuildingCore(0, 0);
        core.setFraction(red);
        core.setInitialHealth(0);
        BuildingGoldMine mine = new BuildingGoldMine(100, 100);
        mine.Capture(red);
        GameWorld world = new GameWorld();
        world.setGameSpeed(60f);
        world.AddUnit(core);
        world.AddUnit(mine);

        for (int tick = 0; tick < 10; tick++)
        {
            mine.Update(world);
        }

        assertEquals(BuildingCore.START_GOLD, core.getGold(), "разрушенному ядру золото не начисляется");
        assertTrue(mine.getGoldRemainder() < 1f, "начисленное списывается, а не копится в долг");
    }

    // --- Захват ---

    @Test
    public void captureMovesOwnershipAndRestoresFullHealth()
    {
        BuildingGoldMine mine = new BuildingGoldMine(100, 100);
        mine.setFraction(GameWorld.NEUTRAL_FRACTION);
        mine.setInitialHealth(1);

        assertTrue(mine.Capture(red));

        assertEquals(red, mine.getFraction());
        assertEquals(BuildingGoldMine.DEFAULT_MAX_HEALTH, mine.getHealth());
        assertFalse(mine.IsDead(), "шахта не разрушается, а меняет владельца");
        assertTrue(mine.IsOwned());
    }

    // Остаток прежнего владельца новому не достаётся — это меньше единицы золота.
    @Test
    public void captureDropsPreviousOwnersRemainder()
    {
        BuildingGoldMine mine = new BuildingGoldMine(100, 100);
        mine.Capture(red);
        GameWorld world = new GameWorld();
        world.setGameSpeed(1f);
        world.AddUnit(mine);
        mine.Update(world);
        assertTrue(mine.getGoldRemainder() > 0f);

        mine.Capture(blue);

        assertEquals(0f, mine.getGoldRemainder());
    }

    // Шахту можно отбить: тот же путь меняет владельца и поднимает здоровье.
    @Test
    public void mineCanBeRecaptured()
    {
        BuildingGoldMine mine = new BuildingGoldMine(100, 100);
        mine.Capture(red);
        mine.setInitialHealth(0);

        assertTrue(mine.Capture(blue));
        assertEquals(blue, mine.getFraction());
        assertEquals(BuildingGoldMine.DEFAULT_MAX_HEALTH, mine.getHealth());
    }

    // Захватчику без фракции шахта не переходит: иначе здание повисло бы «ни за кем».
    @Test
    public void captureWithoutFractionIsRejected()
    {
        BuildingGoldMine mine = new BuildingGoldMine(100, 100);
        mine.setFraction(GameWorld.NEUTRAL_FRACTION);
        mine.setInitialHealth(10);

        assertFalse(mine.Capture(null));
        assertFalse(mine.Capture(GameWorld.NEUTRAL_FRACTION));
        assertEquals(GameWorld.NEUTRAL_FRACTION, mine.getFraction());
        assertEquals(10, mine.getHealth());
    }

    @Test
    public void mineClassNameAndDefaults()
    {
        BuildingGoldMine mine = new BuildingGoldMine(0, 0);
        assertEquals("Золотая шахта", mine.GetClassName());
        assertEquals(BuildingGoldMine.DEFAULT_MAX_HEALTH, mine.getMaxHealth());
        assertEquals(BuildingGoldMine.DEFAULT_MAX_HEALTH, mine.getHealth());
        assertEquals(BuildingGoldMine.DEFAULT_WIDTH, mine.getWidth());
        assertEquals(BuildingGoldMine.DEFAULT_HEIGHT, mine.getHeight());
        assertFalse(mine.IsOwned());
    }
}
