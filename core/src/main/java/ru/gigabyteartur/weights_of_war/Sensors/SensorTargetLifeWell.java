package ru.gigabyteartur.weights_of_war.Sensors;

import ru.gigabyteartur.weights_of_war.BattleObject;
import ru.gigabyteartur.weights_of_war.buildings.BuildingLifeWell;

// Сенсор: цель — колодец жизни, он лечит союзников вокруг себя.
public class SensorTargetLifeWell extends SensorTargetBuildingType
{
    @Override
    public String GetName()
    {
        return "Цель - колодец жизни";
    }

    @Override
    protected boolean IsTargetType(BattleObject target)
    {
        return target instanceof BuildingLifeWell;
    }
}
