package ru.gigabyteartur.weights_of_war.Sensors;

import ru.gigabyteartur.weights_of_war.BattleObject;
import ru.gigabyteartur.weights_of_war.buildings.BuildingCore;

// Сенсор: цель — ядро, потеря которого заканчивает партию за фракцию.
public class SensorTargetCore extends SensorTargetBuildingType
{
    @Override
    public String GetName()
    {
        return "Цель - ядро";
    }

    @Override
    protected boolean IsTargetType(BattleObject target)
    {
        return target instanceof BuildingCore;
    }
}
