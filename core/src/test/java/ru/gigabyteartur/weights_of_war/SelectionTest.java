package ru.gigabyteartur.weights_of_war;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.math.Rectangle;
import org.junit.jupiter.api.Test;
import ru.gigabyteartur.weights_of_war.testutil.TestBuilding;
import ru.gigabyteartur.weights_of_war.testutil.TestUnit;
import ru.gigabyteartur.weights_of_war.units.BattleUnitCommon;

import java.util.ArrayList;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Логика выделения мышью: какие объекты берутся рамкой и что остаётся, когда в рамку
 * попались разные фракции, и кого собирает двойной клик по юниту.
 * <p>
 * {@link TestUnit} занимает 10x10, поэтому центр юнита в (x, y) — точка (x+5, y+5).
 */
public class SelectionTest
{
    private static TestUnit UnitAt(Fraction fraction, int x, int y)
    {
        TestUnit unit = new TestUnit(x, y);
        unit.setFraction(fraction);
        return unit;
    }

    private static TestUnit UnitOf(Fraction fraction, String kind, int x, int y)
    {
        TestUnit unit = UnitAt(fraction, x, y);
        unit.setClassName(kind);
        return unit;
    }

    private static ArrayList<PlacedObject> WorldOf(PlacedObject... objects)
    {
        ArrayList<PlacedObject> world = new ArrayList<>();
        for (PlacedObject object : objects)
        {
            world.add(object);
        }
        return world;
    }

    // Юнит считается попавшим в рамку по центру, а не по пересечению спрайта: иначе
    // рамка, остановившаяся в паре пикселей от строя, забирала бы половину отряда.
    @Test
    public void takesUnitWhoseCenterInsideAndLeavesOutsideAndStraddling()
    {
        Fraction red = new Fraction("Red", Color.RED, null);
        TestUnit inside = UnitAt(red, 0, 0);          // центр (5, 5)
        TestUnit straddling = UnitAt(red, 20, 0);     // спрайт пересекает край, центр (25, 5) — снаружи
        TestUnit outside = UnitAt(red, 100, 100);

        ArrayList<BattleUnitCommon> picked = Selection.UnitsInBox(
                WorldOf(inside, straddling, outside), new Rectangle(-1, -1, 22, 22));

        assertEquals(1, picked.size());
        assertEquals(inside, picked.get(0));
    }

    // Рамка собирает отряд, а не базу: здания в приказе по точке бессмысленны, а
    // мёртвый юнит приказ не исполнит.
    @Test
    public void skipsBuildingsAndDeadUnits()
    {
        Fraction red = new Fraction("Red", Color.RED, null);
        TestBuilding building = new TestBuilding(0, 0);
        building.setFraction(red);
        TestUnit alive = UnitAt(red, 1, 1);
        TestUnit dead = UnitAt(red, 2, 2);
        dead.setHealth(0);

        ArrayList<BattleUnitCommon> picked = Selection.UnitsInBox(
                WorldOf(building, alive, dead), new Rectangle(0, 0, 40, 40));

        assertEquals(1, picked.size());
        assertEquals(alive, picked.get(0));
    }

    // Смешанная рамка оставляет самую многочисленную фракцию: приказ по правой кнопке
    // должен уйти тем, кого игрок хотел двинуть, а не случайной половине.
    @Test
    public void keepsMostNumerousFraction()
    {
        Fraction red = new Fraction("Red", Color.RED, null);
        Fraction blue = new Fraction("Blue", Color.BLUE, null);
        TestUnit redOne = UnitAt(red, 0, 0);
        TestUnit redTwo = UnitAt(red, 1, 1);
        TestUnit blueOne = UnitAt(blue, 2, 2);

        ArrayList<BattleUnitCommon> kept = Selection.DominantFraction(
                new ArrayList<>(java.util.Arrays.asList(blueOne, redOne, redTwo)));

        assertEquals(2, kept.size());
        assertEquals(redOne, kept.get(0));
        assertEquals(redTwo, kept.get(1));
    }

    // Равные по численности фракции: берётся та, что раньше стоит в списке мира. Правило
    // должно быть детерминированным, поэтому имена подобраны так, что алфавит и порядок
    // вставки в map дают другой ответ.
    @Test
    public void fractionTieGoesToTheOneFirstInWorldOrder()
    {
        Fraction zed = new Fraction("Zed", Color.GREEN, null);
        Fraction alpha = new Fraction("Alpha", Color.ORANGE, null);
        TestUnit zedUnit = UnitAt(zed, 0, 0);
        TestUnit alphaUnit = UnitAt(alpha, 1, 1);

        ArrayList<BattleUnitCommon> kept = Selection.DominantFraction(
                new ArrayList<>(java.util.Arrays.asList(zedUnit, alphaUnit)));

        assertEquals(1, kept.size());
        assertEquals(zedUnit, kept.get(0));
    }

    // Пустая выборка остаётся пустой — рамка по свободной траве не должна выделять «ничью» фракцию.
    @Test
    public void emptySelectionStaysEmpty()
    {
        ArrayList<BattleUnitCommon> kept = Selection.DominantFraction(new ArrayList<BattleUnitCommon>());

        assertTrue(kept.isEmpty());
    }

    // Рамку рисует сам юнит по своему флагу, поэтому обводить нужно всю группу: при
    // выделении мышью флаг ставился только кликнутому объекту, и отряд выглядел
    // невыделенным, хотя приказ по правой кнопке шли всем.
    @Test
    public void frameMarkCoversEveryUnitOfTheGroup()
    {
        Fraction red = new Fraction("Red", Color.RED, null);
        Fraction blue = new Fraction("Blue", Color.BLUE, null);
        TestUnit redOne = UnitAt(red, 0, 0);
        TestUnit redTwo = UnitAt(red, 1, 1);
        TestUnit redThree = UnitAt(red, 2, 2);
        TestUnit blueOne = UnitAt(blue, 3, 3);
        ArrayList<BattleUnitCommon> world = new ArrayList<>(
                java.util.Arrays.asList(blueOne, redOne, redTwo, redThree));

        ArrayList<BattleUnitCommon> group = Selection.DominantFraction(world);
        Selection.ApplyFrame(group);

        assertEquals(3, group.size());
        assertTrue(redOne.isSelected(), "первый юнит группы не обведён");
        assertTrue(redTwo.isSelected(), "второй юнит группы не обведён");
        assertTrue(redThree.isSelected(), "третий юнит группы не обведён");
        assertTrue(!blueOne.isSelected(), "фракция, вышедшая из выборки, осталась обведена");
    }

    // Двойной клик собирает однородный отряд: тот же класс и та же фракция. Чужой юнит
    // того же класса в группу не входит — иначе правый клик отдал бы приказ врагам.
    // Порядок — мировой, как в рамке: ответ не должен зависеть от того, по кому из двух
    // одинаковых юнитов кликнули.
    @Test
    public void sameKindTakesOnlyUnitsOfTypeAndFraction()
    {
        Fraction red = new Fraction("Red", Color.RED, null);
        Fraction blue = new Fraction("Blue", Color.BLUE, null);
        TestUnit archer = UnitOf(red, "Лучник", 0, 0);
        TestUnit scoutOne = UnitOf(red, "Разведчик", 1, 1);
        TestUnit scoutBlue = UnitOf(blue, "Разведчик", 2, 2);
        TestUnit scoutTwo = UnitOf(red, "Разведчик", 3, 3);

        ArrayList<BattleUnitCommon> group = Selection.UnitsOfSameKind(
                WorldOf(archer, scoutOne, scoutBlue, scoutTwo), scoutOne);

        assertEquals(2, group.size());
        assertEquals(scoutOne, group.get(0));
        assertEquals(scoutTwo, group.get(1));
    }

    // Мёртвый юнит приказ не исполнит, а здание двойной клик по строю вообще не просили:
    // в выборку берутся только живые юниты.
    @Test
    public void sameKindSkipsDeadUnitsAndBuildings()
    {
        Fraction red = new Fraction("Red", Color.RED, null);
        TestUnit alive = UnitOf(red, "Мечник", 0, 0);
        TestUnit dead = UnitOf(red, "Мечник", 1, 1);
        dead.setHealth(0);
        TestBuilding barracks = new TestBuilding(2, 2);
        barracks.setFraction(red);

        ArrayList<BattleUnitCommon> group = Selection.UnitsOfSameKind(
                WorldOf(barracks, alive, dead), alive);

        assertEquals(1, group.size());
        assertEquals(alive, group.get(0));
    }

    // «Та же фракция» — тот же объект Fraction, как при выделении рамкой: два отряда с
    // одноимёнными фракциями — разные армии, и приказ ушёл бы не туда.
    @Test
    public void sameKindNeedsTheSameFractionObjectNotJustTheSameName()
    {
        TestUnit own = UnitOf(new Fraction("Red", Color.RED, null), "Щитовик", 0, 0);
        TestUnit namesake = UnitOf(new Fraction("Red", Color.RED, null), "Щитовик", 1, 1);

        ArrayList<BattleUnitCommon> group = Selection.UnitsOfSameKind(WorldOf(own, namesake), own);

        assertEquals(1, group.size());
        assertEquals(own, group.get(0));
    }

    // Одиночный юнит после двойного клика остаётся выделенным один: группа из него одного
    // — корректный ответ, а не пустая выборка.
    @Test
    public void sameKindOfLoneUnitIsThatUnit()
    {
        Fraction red = new Fraction("Red", Color.RED, null);
        TestUnit lone = UnitOf(red, "Жрец", 0, 0);
        TestUnit neighbour = UnitOf(red, "Лучник", 1, 1);

        ArrayList<BattleUnitCommon> group = Selection.UnitsOfSameKind(WorldOf(lone, neighbour), lone);

        assertEquals(1, group.size());
        assertEquals(lone, group.get(0));
    }

    @Test
    public void emptyBoxSelectsNobody()
    {
        Fraction red = new Fraction("Red", Color.RED, null);

        ArrayList<BattleUnitCommon> picked = Selection.UnitsInBox(
                WorldOf(UnitAt(red, 50, 50)), new Rectangle(0, 0, 10, 10));

        assertTrue(picked.isEmpty());
    }
}
