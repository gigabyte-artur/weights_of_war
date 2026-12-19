package ru.gigabyteartur.weights_of_war.Sensors;

import ru.gigabyteartur.weights_of_war.BattleObject;
import ru.gigabyteartur.weights_of_war.GameWorld;
import ru.gigabyteartur.weights_of_war.units.BattleUnitCommon;

// Базовый класс сенсора «цель — здание конкретного назначения». Значение даёт только
// живая и видимая цель: мёртвая или скрывшаяся за туманом не должна склонять выбор.
public abstract class SensorTargetBuildingType extends SensorCommon
{
    // Относится ли цель к зданию этого назначения.
    protected abstract boolean IsTargetType(BattleObject target);

    @Override
    public int CheckSensor(BattleObject Object_in, GameWorld world)
    {
        if (!(Object_in instanceof BattleUnitCommon))
        {
            return 0;
        }
        BattleObject target = ((BattleUnitCommon) Object_in).getVisibleTargetObject(world);
        if (target == null)
        {
            return 0;
        }
        return IsTargetType(target) ? 100 : 0;
    }
}
