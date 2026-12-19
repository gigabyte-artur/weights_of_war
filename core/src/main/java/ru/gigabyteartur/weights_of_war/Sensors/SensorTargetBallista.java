package ru.gigabyteartur.weights_of_war.Sensors;

import ru.gigabyteartur.weights_of_war.BattleObject;
import ru.gigabyteartur.weights_of_war.buildings.BuildingBallista;

// Сенсор: цель — баллиста, захватываемое здание, обстреливающее юнитов как башня.
public class SensorTargetBallista extends SensorTargetBuildingType
{
    @Override
    public String GetName()
    {
        return "Цель - баллиста";
    }

    @Override
    protected boolean IsTargetType(BattleObject target)
    {
        return target instanceof BuildingBallista;
    }
}
