package ru.gigabyteartur.weights_of_war.Sensors;

import ru.gigabyteartur.weights_of_war.BattleObject;
import ru.gigabyteartur.weights_of_war.buildings.BuildingOutpost;

// Сенсор: цель — аванпост, захваченный он становится точкой спавна новых волн.
public class SensorTargetOutpost extends SensorTargetBuildingType
{
    @Override
    public String GetName()
    {
        return "Цель - аванпост";
    }

    @Override
    protected boolean IsTargetType(BattleObject target)
    {
        return target instanceof BuildingOutpost;
    }
}
