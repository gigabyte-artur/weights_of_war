package ru.gigabyteartur.weights_of_war.training;

import ru.gigabyteartur.weights_of_war.GameWorld;
import ru.gigabyteartur.weights_of_war.units.BattleUnitCommon;

public final class KillsOnlyFitness implements FitnessPolicy
{
    @Override
    public int Calculate(BattleUnitCommon unit, GameWorld world, int value, BattleUnitCommon.FitType type)
    {
        int score = 0;
        if (type == BattleUnitCommon.FitType.KILLED_ENEMY_UNIT) score = value;
        return score;
    }
}
