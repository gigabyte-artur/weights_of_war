package ru.gigabyteartur.weights_of_war.training;

import ru.gigabyteartur.weights_of_war.GameWorld;
import ru.gigabyteartur.weights_of_war.units.*;

public final class StandardFitness implements FitnessPolicy
{
    @Override
    public int Calculate(BattleUnitCommon unit, GameWorld world, int value, BattleUnitCommon.FitType type)
    {
        int score;
        if (type == BattleUnitCommon.FitType.STUCK_PENALTY) score = -value;
        else if (unit instanceof UnitPriest) score = PriestScore(value, type);
        else if (unit instanceof UnitScout) score = ScoutScore(value, type);
        else score = CommonScore(unit, value, type);
        return score;
    }

    // Жрец кормится только лечением и близостью к раненым: за урон и захват его учить бессмысленно.
    private static int PriestScore(int value, BattleUnitCommon.FitType type)
    {
        int score = 0;
        if (type == BattleUnitCommon.FitType.HEALED_ALLIES) score = value;
        else if (type == BattleUnitCommon.FitType.NEAR_WOUNDED) score = value;
        return score;
    }

    // Разведчик живёт картой, а не боем; здания ему считаются как остальным.
    private static int ScoutScore(int value, BattleUnitCommon.FitType type)
    {
        int score = 0;
        if (type == BattleUnitCommon.FitType.DAMAGE_TO_BUILDINGS) score = value * 5;
        else if (type == BattleUnitCommon.FitType.SCOUTING) score = value;
        else if (type == BattleUnitCommon.FitType.SCOUTING_COMBAT) score = value;
        else if (type == BattleUnitCommon.FitType.CAPTURED_BUILDING) score = value;
        return score;
    }

    private static int CommonScore(BattleUnitCommon unit, int value, BattleUnitCommon.FitType type)
    {
        int score = 0;
        if (type == BattleUnitCommon.FitType.DAMAGE_TO_BUILDINGS) score = value * 5;
        else if (type == BattleUnitCommon.FitType.DAMAGE_TO_UNITS) score = DamageToUnitsScore(unit, value);
        else if (type == BattleUnitCommon.FitType.BLOCKED_ENEMY_DAMAGE) score = BlockedDamageScore(unit, value);
        else if (type == BattleUnitCommon.FitType.KILLED_ENEMY_UNIT) score = value;
        else if (type == BattleUnitCommon.FitType.CAPTURED_BUILDING) score = value;
        return score;
    }

    // Урон щитоносца стоит половину фита за очко, у остальных типов — очко в очко.
    private static int DamageToUnitsScore(BattleUnitCommon unit, int value)
    {
        int score = value;
        if (unit instanceof UnitShieldman) score = (int) Math.ceil(0.5 * value);
        return score;
    }

    // Блок оплачивается в полтора раза дороже и только щитоносцу: остальным он не даёт ничего.
    private static int BlockedDamageScore(BattleUnitCommon unit, int value)
    {
        int score = 0;
        if (unit instanceof UnitShieldman) score = (int) Math.ceil(1.5 * value);
        return score;
    }
}
