package ru.gigabyteartur.weights_of_war.Sensors;

import ru.gigabyteartur.weights_of_war.BattleObject;
import ru.gigabyteartur.weights_of_war.buildings.BuildingBarbarianCamp;

// Сенсор: цель — барбарский лагерь, он остаётся нейтральным и потому не попадает ни
// во «вражеское здание», ни в «союзное».
public class SensorTargetBarbarianCamp extends SensorTargetBuildingType
{
    @Override
    public String GetName()
    {
        return "Цель - барбарский лагерь";
    }

    @Override
    protected boolean IsTargetType(BattleObject target)
    {
        return target instanceof BuildingBarbarianCamp;
    }
}
