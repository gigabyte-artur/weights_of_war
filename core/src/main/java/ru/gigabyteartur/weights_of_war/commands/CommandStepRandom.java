package ru.gigabyteartur.weights_of_war.commands;

import ru.gigabyteartur.weights_of_war.GameWorld;
import ru.gigabyteartur.weights_of_war.units.BattleUnitCommon;

import java.util.Random;

// Шаг в случайном направлении — действие, которое выбирает сама сеть (выход 11).
//
// Точка шага фиксируется на первом кадре и не уезжает вместе с юнитом: иначе команда
// никогда не завершилась бы, и направление менялось бы только по истечении срока приказа.
// Дошёл до точки — живой приказ тут же переиздаёт шаг, уже в другую случайную сторону,
// поэтому юнит бродит, а не стоит столбом после одного рывка.
public class CommandStepRandom extends CommandUnit
{
    // Длина шага, px. Та же, что у перемещений по осям (CommandMoveDown и остальные).
    public final static int STEP_PX = 30;

    private final Random random;    // источник случайности: в тестах фиксируется снаружи
    private boolean initialized = false;
    private int dx = 0;             // выбранный вектор шага
    private int dy = 0;
    private int targetX = 0;        // фиксированная точка, к которой юнит идёт
    private int targetY = 0;

    public CommandStepRandom()
    {
        this(new Random());
    }

    public CommandStepRandom(Random random)
    {
        this.random = random;
    }

    // Вектор выбранного шага (0, пока шаг не начался).
    public int getDx()
    {
        return dx;
    }

    public int getDy()
    {
        return dy;
    }

    @Override
    public boolean Execute(BattleUnitCommon unit, GameWorld world)
    {
        if (!initialized)
        {
            int[] direction = PickDirection(unit, world, random);
            dx = direction[0];
            dy = direction[1];
            targetX = unit.getX() + dx;
            targetY = unit.getY() + dy;
            initialized = true;
        }

        // Идём штатным MoveToTarget: он сам обходит препятствия скольжением по осям.
        unit.setTarget(targetX, targetY);
        unit.MoveToTarget(world);
        return unit.getX() == targetX && unit.getY() == targetY;
    }

    @Override
    public boolean IsPersistentOrder()
    {
        // Без приказа сеть спрашивается не чаще DECISION_INTERVAL_SEC, и между шагами
        // возникала бы пауза простоя; приказ держит блуждание непрерывным.
        return true;
    }

    // Одно из четырёх направлений, не выводящее юнита за край карты.
    // Если все упираются в границу (юнит в углу), берётся первое из выбранных.
    public static int[] PickDirection(BattleUnitCommon unit, GameWorld world, Random random)
    {
        int[][] directions = {{0, STEP_PX}, {0, -STEP_PX}, {-STEP_PX, 0}, {STEP_PX, 0}};
        int first = random.nextInt(directions.length);
        for (int attempt = 0; attempt < directions.length; attempt++)
        {
            int[] candidate = directions[(first + attempt) % directions.length];
            if (IsInsideWorld(world, unit, candidate[0], candidate[1]))
            {
                return candidate;
            }
        }
        return directions[first];
    }

    // Проверка, что шаг оставляет юнита внутри мира. Мир без границ
    // (world == null) не ограничивает направление.
    public static boolean IsInsideWorld(GameWorld world, BattleUnitCommon unit, int dx, int dy)
    {
        if (world == null)
        {
            return true;
        }
        int x = unit.getX() + dx;
        int y = unit.getY() + dy;
        return x >= world.getWorldLeft() && x + unit.getWidth() <= world.getWorldRight()
                && y >= world.getWorldBottom() && y + unit.getHeight() <= world.getWorldTop();
    }

    @Override
    public String GetName()
    {
        return "Случайный шаг";
    }
}
