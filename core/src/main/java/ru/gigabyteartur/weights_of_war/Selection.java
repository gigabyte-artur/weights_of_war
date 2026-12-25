package ru.gigabyteartur.weights_of_war;

import com.badlogic.gdx.math.Rectangle;
import ru.gigabyteartur.weights_of_war.units.BattleUnitCommon;

import java.util.ArrayList;
import java.util.HashMap;

// Выборка юнитов рамкой: что попадает в прямоугольник и что в нём остаётся, когда
// внутри оказались разные фракции. Логика вынесена из Main, где она не проверяема —
// обработчик ввода живёт вместе с GL-контекстом.
public final class Selection
{
    private Selection()
    {
    }

    // Возвращает живых юнитов, чей центр оказался внутри рамки, в порядке мира.
    // Здания пропускаются: приказ по точке для них бессмыслен, а выделение базы рамкой
    // ещё и отбирало бы выборку у стоящих рядом отрядов.
    public static ArrayList<BattleUnitCommon> UnitsInBox(ArrayList<PlacedObject> objects, Rectangle box)
    {
        ArrayList<BattleUnitCommon> picked = new ArrayList<BattleUnitCommon>();
        for (PlacedObject object : objects)
        {
            if (CenterInside(object, box))
            {
                picked.add((BattleUnitCommon) object);
            }
        }
        return picked;
    }

    // Оставляет фракцию с наибольшим числом юнитов: правой кнопкой приказ уходит всем
    // выбранным, и смешанный отряд означал бы, что половина групп получила чужой приказ.
    // При равных количествах берётся первая по порядку мира — ответ не должен зависеть от
    // обхода map.
    public static ArrayList<BattleUnitCommon> DominantFraction(ArrayList<BattleUnitCommon> units)
    {
        Fraction winner = MostNumerous(units);
        ArrayList<BattleUnitCommon> kept = new ArrayList<BattleUnitCommon>();
        for (BattleUnitCommon unit : units)
        {
            if (unit.getFraction() == winner)
            {
                kept.add(unit);
            }
        }
        return kept;
    }

    // Двойной клик по юниту собирает однородный отряд по всему миру: все живые юниты
    // того же класса той же фракции, в порядке мира. Тип — GetClassName, то самое имя,
    // которое игрок видит в карточке панели, поэтому группа совпадает с тем, что он
    // просил выделить. Здания пропускаются, как и рамка: приказ по точке для них пуст.
    public static ArrayList<BattleUnitCommon> UnitsOfSameKind(ArrayList<PlacedObject> objects,
                                                              BattleUnitCommon clicked)
    {
        ArrayList<BattleUnitCommon> group = new ArrayList<BattleUnitCommon>();
        for (PlacedObject object : objects)
        {
            if (object instanceof BattleUnitCommon && !object.IsDead() &&
                SameKindAndFraction((BattleUnitCommon) object, clicked))
            {
                group.add((BattleUnitCommon) object);
            }
        }
        return group;
    }

    // Обводит всю выборку: рамку рисует сам объект по флагу в BattleObject.Show, поэтому
    // флаг нужен каждому юниту группы, а не только главному. Отдельный шаг, а не скрытая
    // запись внутри DominantFraction: список берут и для приказов, где объекты менять нельзя.
    public static void ApplyFrame(ArrayList<BattleUnitCommon> units)
    {
        for (BattleUnitCommon unit : units)
        {
            unit.setSelected(true);
        }
    }

    // Центр, а не пересечение спрайта: рамка, остановленная в паре пикселей от строя,
    // иначе забирала бы юнита, которого игрок явно обвёл снаружи.
    private static boolean CenterInside(PlacedObject object, Rectangle box)
    {
        boolean inside = false;
        if (object instanceof BattleUnitCommon && !object.IsDead())
        {
            float centerX = object.getX() + object.getWidth() / 2f;
            float centerY = object.getY() + object.getHeight() / 2f;
            inside = centerX >= box.x && centerX <= box.x + box.width &&
                     centerY >= box.y && centerY <= box.y + box.height;
        }
        return inside;
    }

    // Фракция сравнивается по объекту, а не по имени: одноимённые фракции в мире — разные
    // армии, и приказ ушёл бы соседу.
    private static boolean SameKindAndFraction(BattleUnitCommon unit, BattleUnitCommon clicked)
    {
        return unit.getFraction() == clicked.getFraction() &&
               unit.GetClassName().equals(clicked.GetClassName());
    }

    // Самая многочисленная фракция выборки. Порядок первой встречи задаёт очередь
    // сравнения, поэтому строгое «больше» оставляет победителем ту фракцию, что раньше
    // идёт в списке мира.
    private static Fraction MostNumerous(ArrayList<BattleUnitCommon> units)
    {
        ArrayList<Fraction> order = new ArrayList<Fraction>();
        HashMap<Fraction, Integer> counts = new HashMap<Fraction, Integer>();
        for (BattleUnitCommon unit : units)
        {
            Fraction fraction = unit.getFraction();
            Integer count = counts.get(fraction);
            if (count == null)
            {
                order.add(fraction);
                count = 0;
            }
            counts.put(fraction, count + 1);
        }

        Fraction winner = null;
        int best = 0;
        for (Fraction fraction : order)
        {
            int count = counts.get(fraction);
            if (count > best)
            {
                best = count;
                winner = fraction;
            }
        }
        return winner;
    }
}
