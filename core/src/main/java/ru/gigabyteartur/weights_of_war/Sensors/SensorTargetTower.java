package ru.gigabyteartur.weights_of_war.Sensors;

import ru.gigabyteartur.weights_of_war.BattleObject;
import ru.gigabyteartur.weights_of_war.buildings.BuildingTower;

// Сенсор: цель — башня, единственная постройка фракции, бьющая по юнитам издалека.
public class SensorTargetTower extends SensorTargetBuildingType
{
    @Override
    public String GetName()
    {
        return "Цель - башня";
    }

    @Override
    protected boolean IsTargetType(BattleObject target)
    {
        return target instanceof BuildingTower;
    }
}
