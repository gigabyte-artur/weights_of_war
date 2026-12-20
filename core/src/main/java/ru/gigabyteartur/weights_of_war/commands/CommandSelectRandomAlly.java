package ru.gigabyteartur.weights_of_war.commands;

import ru.gigabyteartur.weights_of_war.GameWorld;
import ru.gigabyteartur.weights_of_war.units.BattleUnitCommon;

import java.util.ArrayList;
import java.util.Random;

// Выбор случайного союзного юнита в поле зрения — действие, которое выбирает сама
// сеть (выход 12).
//
// Команда разовая: цель ставится на один кадр и приказом не становится, иначе юнит
// «обязался» бы выбирать союзника на десять секунд и просто стоял. Что делать с
// выбранной целью, решает следующая команда сети — «К цели», «Атакует цель»,
// «Лечит союзника».
public class CommandSelectRandomAlly extends CommandUnit
{
    private final Random random;    // источник случайности: в тестах фиксируется снаружи

    public CommandSelectRandomAlly()
    {
        this(new Random());
    }

    public CommandSelectRandomAlly(Random random)
    {
        this.random = random;
    }

    @Override
    public boolean Execute(BattleUnitCommon unit, GameWorld world)
    {
        ArrayList<BattleUnitCommon> allies = world.FindAlliesInRange(unit, unit.getSightRange());
        if (allies.isEmpty())
        {
            return true; // союзников в поле зрения нет — цель не ставим, команда завершена.
        }

        BattleUnitCommon chosen = allies.get(random.nextInt(allies.size()));
        unit.setTargetObject(chosen);
        unit.setTarget(chosen.getX(), chosen.getY());
        return true;
    }

    // Название команды.
    @Override
    public String GetName()
    {
        return "Выбирает случайного союзника";
    }
}