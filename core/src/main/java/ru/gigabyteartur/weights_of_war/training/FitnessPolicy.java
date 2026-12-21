package ru.gigabyteartur.weights_of_war.training;

import ru.gigabyteartur.weights_of_war.GameWorld;
import ru.gigabyteartur.weights_of_war.units.BattleUnitCommon;

@FunctionalInterface
public interface FitnessPolicy
{
    int Calculate(BattleUnitCommon unit, GameWorld world, int value, BattleUnitCommon.FitType type);
}
