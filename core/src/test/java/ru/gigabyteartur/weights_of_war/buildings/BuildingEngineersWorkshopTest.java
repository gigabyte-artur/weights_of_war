package ru.gigabyteartur.weights_of_war.buildings;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ru.gigabyteartur.weights_of_war.Fraction;
import ru.gigabyteartur.weights_of_war.GameWorld;
import ru.gigabyteartur.weights_of_war.HeadlessGdxTest;
import ru.gigabyteartur.weights_of_war.PlacedObject;

import java.lang.reflect.Proxy;

import static org.junit.jupiter.api.Assertions.*;

// Мастерская инженера: захват стандартный (BuildingCapturableNeutral), а польза от неё —
// реген здоровья зданий владельца. Юниты лечатся и без мастерских (BattleUnitCommon),
// зданий же без мастерской не восстанавливается вообще ничего.
public class BuildingEngineersWorkshopTest extends HeadlessGdxTest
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

    // Нейтральная мастерская зданий не лечит: сила просыпается вместе с владельцем.
    @Test
    public void neutralWorkshopGivesNoBuildingRegen()
    {
        GameWorld world = worldOf(coreAt(0, 300, red), workshopAt(0, 0));

        assertEquals(0, world.CountOwnedEngineersWorkshops(red));
        assertEquals(0f, world.GetFactionBuildingRegenPerSecond(red), 0f);
    }

    // Одна мастерская владельца добавляет BUILDING_REGEN_PER_WORKSHOP HP в игровую секунду.
    @Test
    public void oneOwnedWorkshopRegensOneHpPerSecond()
    {
        BuildingEngineersWorkshop workshop = workshopAt(0, 0);
        workshop.Capture(red);
        GameWorld world = worldOf(coreAt(0, 300, red), workshop);

        assertEquals(1, world.CountOwnedEngineersWorkshops(red));
        assertEquals(BuildingEngineersWorkshop.BUILDING_REGEN_PER_WORKSHOP,
                world.GetFactionBuildingRegenPerSecond(red), 1e-6);
    }

    // Чужая фракция регена чужой мастерской не получает: иначе варвары чинили бы здания
    // за счёт захваченной у них же мастерской.
    @Test
    public void otherFractionGetsNoRegenFromForeignWorkshop()
    {
        BuildingEngineersWorkshop workshop = workshopAt(0, 0);
        workshop.Capture(red);
        GameWorld world = worldOf(coreAt(0, 300, red), workshop);

        assertEquals(0, world.CountOwnedEngineersWorkshops(blue));
        assertEquals(0f, world.GetFactionBuildingRegenPerSecond(blue), 0f);
    }

    // Бонус линейный: три мастерской дают тройную скорость, а не накопленный квадрат.
    @Test
    public void threeWorkshopsStackLinearly()
    {
        BuildingEngineersWorkshop first = workshopAt(0, 0);
        BuildingEngineersWorkshop second = workshopAt(200, 0);
        BuildingEngineersWorkshop third = workshopAt(400, 0);
        first.Capture(red);
        second.Capture(red);
        third.Capture(red);
        GameWorld world = worldOf(coreAt(0, 300, red), first, second, third);

        assertEquals(3, world.CountOwnedEngineersWorkshops(red));
        assertEquals(3 * BuildingEngineersWorkshop.BUILDING_REGEN_PER_WORKSHOP,
                world.GetFactionBuildingRegenPerSecond(red), 1e-6);
    }

    // Перехват мастерской переносит реген: у прежнего владельца он исчезает, у нового —
    // появляется, иначе отданная точка продолжала бы чинить чужие здания.
    @Test
    public void captureMovesRegenToTheNewOwner()
    {
        BuildingEngineersWorkshop workshop = workshopAt(0, 0);
        workshop.Capture(red);
        GameWorld world = worldOf(coreAt(0, 300, red), workshop);

        workshop.Capture(blue);

        assertEquals(0, world.CountOwnedEngineersWorkshops(red));
        assertEquals(0f, world.GetFactionBuildingRegenPerSecond(red), 0f);
        assertEquals(1, world.CountOwnedEngineersWorkshops(blue));
        assertEquals(BuildingEngineersWorkshop.BUILDING_REGEN_PER_WORKSHOP,
                world.GetFactionBuildingRegenPerSecond(blue), 1e-6);
    }

    // Мастерская чинит здания владельца: раненое ядро восстанавливает
    // BUILDING_REGEN_PER_WORKSHOP HP в игровую секунду. Скорость 60 при DT 1/60 даёт ровно
    // одну игровую секунду на тик, поэтому 20 тиков — 20 игровых секунд.
    @Test
    public void ownedWorkshopRegensWoundedCore()
    {
        BuildingEngineersWorkshop workshop = workshopAt(0, 0);
        workshop.Capture(red);
        BuildingCore core = coreAt(0, 300, red);
        core.setHealth(500);
        GameWorld world = worldOf(core, workshop);
        world.setGameSpeed(60f);

        for (int tick = 0; tick < 20; tick++)
        {
            core.Update(world);
        }

        assertEquals(healed(500, 20, 1), core.getHealth(), "ядро владельца мастерской");
    }

    // Скорость регена зданий линейна и в тике: три мастерской лечат ядро втрое быстрее
    // одной, потому что тик берёт скорость из счётчика мастерских, а не из константы.
    @Test
    public void threeWorkshopsTripleBuildingRegenSpeed()
    {
        BuildingCore core = coreAt(0, 300, red);
        core.setHealth(500);
        GameWorld world = worldOf(core, workshopAt(0, 0), workshopAt(200, 0), workshopAt(400, 0));
        for (PlacedObject object : world.GetUnits())
        {
            if (object instanceof BuildingEngineersWorkshop)
            {
                ((BuildingEngineersWorkshop) object).Capture(red);
            }
        }
        world.setGameSpeed(60f);

        for (int tick = 0; tick < 10; tick++)
        {
            core.Update(world);
        }

        assertEquals(healed(500, 10, 3), core.getHealth(), "ядро при трёх мастерских");
    }

    // Фракция без мастерских здания не лечит: без инженерной мастерской прочность здания
    // восстанавливать вообще нечем.
    @Test
    public void buildingOfFractionWithoutWorkshopDoesNotRegen()
    {
        BuildingCore core = coreAt(0, 300, blue);
        core.setHealth(500);
        GameWorld world = worldOf(core, workshopAt(0, 0));
        world.setGameSpeed(60f);

        for (int tick = 0; tick < 20; tick++)
        {
            core.Update(world);
        }

        assertEquals(500, core.getHealth(), "ядро фракции без мастерских");
    }

    // Нейтральная мастерская зданий не чинит: реген просыпается вместе с владельцем.
    @Test
    public void neutralWorkshopHealsNoBuildings()
    {
        BuildingCore core = coreAt(0, 300, red);
        core.setHealth(500);
        GameWorld world = worldOf(core, workshopAt(0, 0));
        world.setGameSpeed(60f);

        for (int tick = 0; tick < 20; tick++)
        {
            core.Update(world);
        }

        assertEquals(500, core.getHealth(), "ядро при нейтральной мастерской");
    }

    // Оверхила нет: целое здание остаётся при своём максимуме, реген не копит «запас
    // прочности» сверх потолка.
    @Test
    public void regenNeverHealsAboveMaxHealth()
    {
        BuildingEngineersWorkshop workshop = workshopAt(0, 0);
        workshop.Capture(red);
        BuildingTower tower = towerAt(0, 200, red);
        GameWorld world = worldOf(tower, workshop);
        world.setGameSpeed(60f);

        for (int tick = 0; tick < 50; tick++)
        {
            tower.Update(world);
        }

        assertEquals(BuildingTower.DEFAULT_MAX_HEALTH, tower.getHealth(),
                "здоровая башня не набирает прочность выше потолка");
    }

    // Разрушенное мастерскими не воскресает: ноль здоровья остаётся нулём, и башня
    // возвращается в строй только по своему RESPAWN_TIME, а ядро по-прежнему мертво.
    @Test
    public void destroyedBuildingDoesNotReviveByRegen()
    {
        BuildingEngineersWorkshop workshop = workshopAt(0, 0);
        workshop.Capture(red);
        BuildingTower tower = towerAt(0, 200, red);
        tower.setHealth(0);
        // Ядро рядом: иначе башня не могла бы возродиться в принципе, и тест проверял бы
        // только то, что чужой RESPAWN_TIME не сработал.
        GameWorld world = worldOf(tower, coreAt(0, 400, red), workshop);
        world.setGameSpeed(60f);

        for (int tick = 0; tick < 50; tick++)
        {
            tower.Update(world);
        }

        assertTrue(tower.IsDead(), "разрушенная башня не восстановилась регеном");
    }

    // Лечатся все здания владельца, а не только ядро: башня, захваченная шахта и сама
    // мастерская получают тот же реген.
    @Test
    public void everyBuildingOfTheOwnerRegens()
    {
        BuildingEngineersWorkshop workshop = workshopAt(0, 0);
        workshop.Capture(red);
        BuildingTower tower = towerAt(0, 200, red);
        tower.setHealth(100);
        BuildingGoldMine mine = new BuildingGoldMine(0, 400);
        mine.Capture(red);
        mine.setHealth(100);
        workshop.setHealth(100);
        GameWorld world = worldOf(tower, mine, workshop);
        world.setGameSpeed(60f);

        for (int tick = 0; tick < 20; tick++)
        {
            tower.Update(world);
            mine.Update(world);
            workshop.Update(world);
        }

        assertEquals(healed(100, 20, 1), tower.getHealth(), "башня владельца");
        assertEquals(healed(100, 20, 1), mine.getHealth(), "захваченная шахта владельца");
        assertEquals(healed(100, 20, 1), workshop.getHealth(), "мастерская лечит и себя");
    }

    // Мастерская участвует в общем цикле мира: world.Update() сам доводит реген до здания,
    // а не только прямой вызов его Update — иначе в бою здания стояли бы лечеными лишь на
    // бумаге. Мёртвое ядро при этом остаётся мёртвым.
    @Test
    public void buildingsRegenThroughWorldUpdateLoop()
    {
        BuildingEngineersWorkshop workshop = workshopAt(0, 0);
        workshop.Capture(red);
        BuildingCore core = coreAt(0, 300, red);
        core.setHealth(500);
        BuildingTower tower = towerAt(0, 200, red);
        tower.setHealth(100);
        GameWorld world = worldOf(core, tower, workshop);
        world.setGameSpeed(60f);

        for (int tick = 0; tick < 10; tick++)
        {
            world.Update();
        }

        assertEquals(healed(500, 10, 1), core.getHealth(), "мир сам крутит реген ядра");
        assertEquals(healed(100, 10, 1), tower.getHealth(), "мир сам крутит реген башни");
    }

    // Здоровье через ticks игровых секунд регена по workshops мастерских: (int) в тике
    // здания означает, что дробный остаток не превращается в «потерянное» лечение,
    // поэтому на целых игровых секундах итог ровно целочисленный.
    private int healed(int startHealth, int ticks, int workshops)
    {
        return (int) (startHealth + ticks * workshops
                * BuildingEngineersWorkshop.BUILDING_REGEN_PER_WORKSHOP);
    }

    private BuildingEngineersWorkshop workshopAt(int x, int y)
    {
        BuildingEngineersWorkshop workshop = new BuildingEngineersWorkshop(x, y);
        workshop.setFraction(GameWorld.NEUTRAL_FRACTION);
        return workshop;
    }

    private BuildingCore coreAt(int x, int y, Fraction fraction)
    {
        BuildingCore core = new BuildingCore(x, y);
        core.setFraction(fraction);
        return core;
    }

    private BuildingTower towerAt(int x, int y, Fraction fraction)
    {
        BuildingTower tower = new BuildingTower(x, y);
        tower.setFraction(fraction);
        return tower;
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
