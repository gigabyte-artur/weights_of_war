package ru.gigabyteartur.weights_of_war.Sensors;

import ru.gigabyteartur.weights_of_war.BattleObject;
import ru.gigabyteartur.weights_of_war.buildings.BuildingMedicalTent;

// Сенсор: цель — медицинская палатка, она ускоряет восстановление здоровья юнитов.
public class SensorTargetMedicalTent extends SensorTargetBuildingType
{
    @Override
    public String GetName()
    {
        return "Цель - медицинская палатка";
    }

    @Override
    protected boolean IsTargetType(BattleObject target)
    {
        return target instanceof BuildingMedicalTent;
    }
}
