package ru.gigabyteartur.weights_of_war.Sensors;

import ru.gigabyteartur.weights_of_war.BattleObject;
import ru.gigabyteartur.weights_of_war.GameWorld;
import ru.gigabyteartur.weights_of_war.units.BattleUnitCommon;

// Сенсор: цель в радиусе атаки — мягкая шкала близости к цели относительно собственного
// радиуса атаки: 100 впритык, линейно до 0 на границе радиуса и за ней.
// За основу берётся тот же зазор, что проверяет реальная атака (CommandAttackTarget.CheckGap):
// gap = max(gapX, gapY); удар проходит ровно тогда, когда gap < attackRange, то есть когда
// сенсор ещё не нулевой.
public class SensorTargetInRange extends SensorCommon
{
    @Override
    public String GetName()
    {
        return "Цель в радиусе атаки";
    }

    @Override
    public int CheckSensor(BattleObject Object_in, GameWorld world)
    {
        if (!(Object_in instanceof BattleUnitCommon))
        {
            return 0;
        }
        BattleUnitCommon unit = (BattleUnitCommon) Object_in;
        BattleObject target = unit.getVisibleTargetObject(world);
        if (target == null)
        {
            return 0;
        }
        int attackRange = unit.getAttackRange();
        if (attackRange <= 0)
        {
            return 0;
        }
        int gap = Math.max(unit.GetGapX(target), unit.GetGapY(target));
        if (gap >= attackRange)
        {
            return 0;
        }
        return Math.round(100f * (attackRange - gap) / attackRange);
    }
}
