package ru.gigabyteartur.weights_of_war.Sensors;

import ru.gigabyteartur.weights_of_war.BattleObject;
import ru.gigabyteartur.weights_of_war.buildings.BuildingEngineersWorkshop;

// Сенсор: цель — мастерская инженера, захваченная она чинит здания своей фракции.
public class SensorTargetEngineersWorkshop extends SensorTargetBuildingType
{
    @Override
    public String GetName()
    {
        return "Цель - мастерская инженера";
    }

    @Override
    protected boolean IsTargetType(BattleObject target)
    {
        return target instanceof BuildingEngineersWorkshop;
    }
}
