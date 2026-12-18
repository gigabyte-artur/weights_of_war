package ru.gigabyteartur.weights_of_war.buildings;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ru.gigabyteartur.weights_of_war.Fraction;
import ru.gigabyteartur.weights_of_war.GameWorld;
import ru.gigabyteartur.weights_of_war.HeadlessGdxTest;
import ru.gigabyteartur.weights_of_war.PlacedObject;
import ru.gigabyteartur.weights_of_war.units.UnitSwordman;

import java.lang.reflect.Proxy;

import static org.junit.jupiter.api.Assertions.*;

// Медицинская палатка: захват стандартный (BuildingCapturableNeutral), а польза от неё
// не локальная, как у колодца, а фракционная — все юниты владельца лечатся быстрее.
public class BuildingMedicalTentTest extends HeadlessGdxTest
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

    // Нейтральная палатка бонума не даёт: сила просыпается вместе с владельцем.
    @Test
    public void neutralTentGivesNoRegenBonus()
    {
        GameWorld world = worldOf(coreAt(0, 300, red), tentAt(0, 0));

        assertEquals(0, world.CountOwnedMedicalTents(red));
        assertEquals(1f, world.GetFactionRegenMultiplier(red), 0f);
    }

    // Одна палатка владельца поднимает множитель регена ровно на REGEN_BONUS_PER_TENT.
    @Test
    public void oneOwnedTentRaisesRegenMultiplier()
    {
        BuildingMedicalTent tent = tentAt(0, 0);
        tent.Capture(red);
        GameWorld world = worldOf(coreAt(0, 300, red), tent);

        assertEquals(1, world.CountOwnedMedicalTents(red));
        assertEquals(1f + BuildingMedicalTent.REGEN_BONUS_PER_TENT,
                world.GetFactionRegenMultiplier(red), 1e-6);
    }

    // Чужая фракция бонума чужой палатки не получает: иначе варвары лечились бы
    // от палатки, которую сами же и потеряли.
    @Test
    public void otherFractionGetsNoBonusFromForeignTent()
    {
        BuildingMedicalTent tent = tentAt(0, 0);
        tent.Capture(red);
        GameWorld world = worldOf(coreAt(0, 300, red), tent);

        assertEquals(0, world.CountOwnedMedicalTents(blue));
        assertEquals(1f, world.GetFactionRegenMultiplier(blue), 0f);
    }

    // Бонус линейный: каждая палатка добавляет свою треть стандартной регенерации,
    // а не умножает накопленный итог.
    @Test
    public void threeTentsStackLinearly()
    {
        BuildingMedicalTent first = tentAt(0, 0);
        BuildingMedicalTent second = tentAt(200, 0);
        BuildingMedicalTent third = tentAt(400, 0);
        first.Capture(red);
        second.Capture(red);
        third.Capture(red);
        GameWorld world = worldOf(coreAt(0, 300, red), first, second, third);

        assertEquals(3, world.CountOwnedMedicalTents(red));
        assertEquals(1f + 3 * BuildingMedicalTent.REGEN_BONUS_PER_TENT,
                world.GetFactionRegenMultiplier(red), 1e-6);
    }

    // Перехват палатки переносит бонус: у прежнего владельца он исчезает, у нового —
    // появляется, иначе отряженный штурм давал бы реген обеим сторонам.
    @Test
    public void captureMovesTheBonusToTheNewOwner()
    {
        BuildingMedicalTent tent = tentAt(0, 0);
        tent.Capture(red);
        GameWorld world = worldOf(coreAt(0, 300, red), tent);

        tent.Capture(blue);

        assertEquals(0, world.CountOwnedMedicalTents(red));
        assertEquals(1f, world.GetFactionRegenMultiplier(red), 0f);
        assertEquals(1, world.CountOwnedMedicalTents(blue));
        assertEquals(1f + BuildingMedicalTent.REGEN_BONUS_PER_TENT,
                world.GetFactionRegenMultiplier(blue), 1e-6);
    }

    // Бонус доходит до регена: раненый юнит владельца палатки восстанавливает здоровье
    // быстрее, чем такой же юнит фракции без палаток. Скорость 60 при DT 1/60 даёт
    // ровно одну игровую секунду на тик, поэтому 20 тиков — 20 игровых секунд.
    @Test
    public void ownedTentSpeedsUpUnitHealthRegen()
    {
        BuildingMedicalTent tent = tentAt(0, 0);
        tent.Capture(red);
        GameWorld world = worldOf(coreAt(0, 300, red), tent);
        world.setGameSpeed(60f);

        UnitSwordman withTent = woundedAt(100, 0, red);
        UnitSwordman withoutTent = woundedAt(200, 0, blue);
        world.AddUnit(withTent);
        world.AddUnit(withoutTent);

        for (int tick = 0; tick < 20; tick++)
        {
            withTent.Update(world);
            withoutTent.Update(world);
        }

        int healedWithTent = withTent.getHealth() - 10;
        int healedWithoutTent = withoutTent.getHealth() - 10;
        assertTrue(healedWithTent >= healedWithoutTent * 1.2f,
                "юнит владельца палатки вылечился на " + healedWithTent + " HP, "
                        + "юнит фракции без палаток — на " + healedWithoutTent + " HP");
    }

    // Раненый мечник: здоровье 10 при максимуме 100 — есть куда регенерировать
    // и до потолка не упереться.
    private UnitSwordman woundedAt(int x, int y, Fraction fraction)
    {
        UnitSwordman unit = new UnitSwordman(x, y);
        unit.setFraction(fraction);
        unit.setHealth(10);
        return unit;
    }

    private BuildingMedicalTent tentAt(int x, int y)
    {
        BuildingMedicalTent tent = new BuildingMedicalTent(x, y);
        tent.setFraction(GameWorld.NEUTRAL_FRACTION);
        return tent;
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