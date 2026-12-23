package ru.gigabyteartur.weights_of_war;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics;
import com.badlogic.gdx.graphics.Color;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ru.gigabyteartur.weights_of_war.buildings.BuildingBallista;
import ru.gigabyteartur.weights_of_war.buildings.BuildingBarbarianCamp;
import ru.gigabyteartur.weights_of_war.buildings.BuildingCapturableNeutral;
import ru.gigabyteartur.weights_of_war.buildings.BuildingCannon;
import ru.gigabyteartur.weights_of_war.buildings.BuildingCore;
import ru.gigabyteartur.weights_of_war.buildings.BuildingEngineersWorkshop;
import ru.gigabyteartur.weights_of_war.buildings.BuildingGoldMine;
import ru.gigabyteartur.weights_of_war.buildings.BuildingLifeWell;
import ru.gigabyteartur.weights_of_war.buildings.BuildingMedicalTent;
import ru.gigabyteartur.weights_of_war.buildings.BuildingOutpost;
import ru.gigabyteartur.weights_of_war.testutil.TestUnit;

import java.lang.reflect.Proxy;

import static org.junit.jupiter.api.Assertions.*;

// Обзор захваченных зданий: он включается переходом под контроль и принадлежит только
// владельцу. Нейтральное здание не светит туманом войны никому — в том числе варварам,
// чьи ядра носят СВОЮ фракцию "Barbarians", а не NEUTRAL_FRACTION лагерей и шахт.
public class CapturedBuildingVisionTest extends HeadlessGdxTest
{
    private static final float DT = 1f / 60f;

    private final Fraction red = new Fraction("Red", Color.RED);
    private final Fraction blue = new Fraction("Blue", Color.BLUE);
    // Наблюдаемые фракции (Red, Blue) не должны владеть тем, на что смотрим: союзник
    // виден фракции всегда и без радиуса (FogOfWar.FindAllyObjects), и проверка
    // «враг за туманом» на своём юните была бы ложной.
    private final Fraction target = new Fraction("Green", Color.FOREST);

    private GameWorld world;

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
        world = new GameWorld();
        world.setGameSpeed(1f);
    }

    // Владелец видит то, что открыло его здание: враг за пределами обзора юнита, но
    // внутри обзора захваченной шахты. Юниты одной фракции делят зрение (FogOfWar),
    // поэтому находка идёт через FindNearestEnemy того же юнита.
    @Test
    public void capturedBuildingRevealsEnemyBeyondUnitSight()
    {
        TestUnit scout = ownUnitAt(0, 0);
        BuildingGoldMine mine = neutralMineAt(400, 0);
        TestUnit enemy = enemyAt(600, 0);
        world.AddUnit(scout);
        world.AddUnit(mine);
        world.AddUnit(enemy);
        world.UpdateFogOfWar();

        assertFalse(world.IsVisible(red, enemy), "пока шахта нейтральна, юнит с обзором 150 врага на 600 не видит");

        mine.Capture(red);
        world.UpdateFogOfWar();

        assertTrue(world.IsVisible(red, enemy), "захваченная шахта открыла врага владельцу");
        assertSame(enemy, world.FindNearestEnemy(scout), "юнит стреляет по тому, что видит фракция");
    }

    // Нейтральное здание не даёт обзора ни одной стороне: ни реальной фракции, ни
    // NEUTRAL_FRACTION, которая носит лагеря и все нейтральные здания сразу.
    @Test
    public void neutralBuildingRevealsNothingToAnyone()
    {
        TestUnit scout = ownUnitAt(0, 0);
        BuildingGoldMine mine = neutralMineAt(400, 0);
        TestUnit enemy = enemyAt(600, 0);
        world.AddUnit(scout);
        world.AddUnit(mine);
        world.AddUnit(enemy);
        world.UpdateFogOfWar();

        assertEquals(0, mine.getSightRange(), "у нейтрального здания обзора нет");
        assertFalse(world.IsVisible(red, enemy));
        assertFalse(world.IsVisible(GameWorld.NEUTRAL_FRACTION, enemy),
                "нейтральная фракция не получает зрение от своего же здания");
        assertFalse(world.IsVisible(blue, enemy));
    }

    // Ядро, выросшее из лагеря, — отдельная фракция, а не NEUTRAL_FRACTION. Проверка идёт
    // настоящим путём мира (UpdateBarbarianCamps), потому что именно на этом различии
    // держится ответ «нейтральные здания не светят варварам».
    @Test
    public void barbarianCoresGetNoVisionFromNeutralBuildings()
    {
        world.setGameSpeed(6f);
        BuildingBarbarianCamp camp = new BuildingBarbarianCamp(0, 0);
        camp.setFraction(GameWorld.NEUTRAL_FRACTION);
        world.AddUnit(camp);
        for (int tick = 0; tick < 1800; tick++)
        {
            camp.Update(world);
            if (tick % 10 == 9)
            {
                world.UpdateBarbarianCamps();
            }
        }

        BuildingCore barbarianCore = null;
        for (PlacedObject object : world.GetUnits())
        {
            if (object instanceof BuildingCore)
            {
                barbarianCore = (BuildingCore) object;
            }
        }
        assertNotNull(barbarianCore, "лагерь должен превратиться в ядро");
        Fraction barbarians = barbarianCore.getFraction();
        assertNotSame(GameWorld.NEUTRAL_FRACTION, barbarians,
                "ядро варваров играет своей фракцией, а не нейтральной");
        assertEquals(GameWorld.BARBARIAN_FRACTION_NAME, barbarians.getName());

        // Враг в 200 px от нейтральной шахты: в её будущем обзоре, вне обзора ядра (400 px).
        BuildingGoldMine mine = neutralMineAt(1000, 0);
        TestUnit enemy = new TestUnit(1200, 0);
        enemy.setFraction(red);
        world.AddUnit(mine);
        world.AddUnit(enemy);
        world.UpdateFogOfWar();

        assertFalse(world.IsVisible(barbarians, enemy), "нейтральная шахта не открыла врага варварам");
        assertFalse(world.IsVisible(GameWorld.NEUTRAL_FRACTION, enemy), "и нейтральной фракции тоже");

        // Захватив свои же здания, варвары становятся хозяевами и обзор получают: правило
        // одно для всех фракций, а нейтральность здесь ни при чём.
        assertTrue(mine.Capture(barbarians));
        world.UpdateFogOfWar();
        assertTrue(world.IsVisible(barbarians, enemy), "захваченное здание светит своему хозяину");
    }

    // Перехват здания другой фракцией переносит обзор: старый хозяин слепнет на этом месте.
    @Test
    public void recaptureMovesVisionToNewOwner()
    {
        BuildingGoldMine mine = neutralMineAt(400, 0);
        TestUnit enemy = enemyAt(600, 0);
        world.AddUnit(mine);
        world.AddUnit(enemy);

        mine.Capture(red);
        world.UpdateFogOfWar();
        assertTrue(world.IsVisible(red, enemy), "первый владелец видит");
        assertFalse(world.IsVisible(blue, enemy), "второй — ещё нет");

        mine.Capture(blue);
        world.UpdateFogOfWar();
        assertTrue(world.IsVisible(blue, enemy), "новый владелец видит");
        assertFalse(world.IsVisible(red, enemy), "прежний хозяин обзор потерял");
    }

    // Одно правило на все захватываемые здания: до захвата ноль, после — общий радиус.
    @Test
    public void everyCapturableBuildingSharesOneVisionRadius()
    {
        BuildingCapturableNeutral[] buildings = {
                new BuildingGoldMine(0, 0),
                new BuildingLifeWell(0, 0),
                new BuildingBallista(0, 0),
                new BuildingMedicalTent(0, 0),
                new BuildingOutpost(0, 0),
                new BuildingEngineersWorkshop(0, 0),
                new BuildingCannon(0, 0),
        };
        for (BuildingCapturableNeutral building : buildings)
        {
            building.setFraction(GameWorld.NEUTRAL_FRACTION);
            assertEquals(0, building.getSightRange(), building.GetClassName() + ": нейтральное здание слепо");

            assertTrue(building.Capture(red), building.GetClassName() + ": захват прошёл");
            assertEquals(BuildingCapturableNeutral.CAPTURED_SIGHT_RANGE, building.getSightRange(),
                    building.GetClassName() + ": владелец получил общий радиус обзора");
        }
    }

    // Захват варварской фракцией не превращает здание в нейтральное и не оставляет его слепым.
    @Test
    public void neutralCaptorIsRefusedAndVisionStaysOff()
    {
        BuildingGoldMine mine = neutralMineAt(400, 0);
        assertFalse(mine.Capture(GameWorld.NEUTRAL_FRACTION), "нейтральная фракция не захватчик");
        assertSame(GameWorld.NEUTRAL_FRACTION, mine.getFraction());
        assertEquals(0, mine.getSightRange(), "отказ в захвате не добавляет обзора");
    }

    private TestUnit ownUnitAt(int x, int y)
    {
        TestUnit unit = new TestUnit(x, y);
        unit.setFraction(red);
        unit.setSightRange(150);
        return unit;
    }

    private TestUnit enemyAt(int x, int y)
    {
        TestUnit enemy = new TestUnit(x, y);
        enemy.setFraction(target);
        return enemy;
    }

    private BuildingGoldMine neutralMineAt(int x, int y)
    {
        BuildingGoldMine mine = new BuildingGoldMine(x, y);
        mine.setFraction(GameWorld.NEUTRAL_FRACTION);
        return mine;
    }
}
