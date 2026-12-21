package ru.gigabyteartur.weights_of_war.training;

import ru.gigabyteartur.weights_of_war.units.BattleUnitCommon;
import java.util.Objects;

public final class TrainingProfile
{
    private final FitnessPolicy fitness;
    private final boolean includeCompletedUnits;
    private final int fitPerWave;
    private final int stagnationBaseWaves;
    private final int stagnationExtraWaves;

    public TrainingProfile(FitnessPolicy fitness, boolean includeCompletedUnits,
                           int fitPerWave, int stagnationBaseWaves, int stagnationExtraWaves)
    {
        this.fitness = Objects.requireNonNull(fitness);
        this.includeCompletedUnits = includeCompletedUnits;
        this.fitPerWave = fitPerWave;
        this.stagnationBaseWaves = stagnationBaseWaves;
        this.stagnationExtraWaves = stagnationExtraWaves;
    }

    public static TrainingProfile Standard()
    {
        return new TrainingProfile(new StandardFitness(), false, BattleUnitCommon.STAGNATION_FIT_PER_WAVE,
                BattleUnitCommon.STAGNATION_BASE_WAVES, BattleUnitCommon.STAGNATION_MAX_EXTRA_WAVES);
    }

    public static TrainingProfile KillsOnly()
    {
        return new TrainingProfile(new KillsOnlyFitness(), true, BattleUnitCommon.STAGNATION_FIT_PER_WAVE,
                BattleUnitCommon.STAGNATION_BASE_WAVES, BattleUnitCommon.STAGNATION_MAX_EXTRA_WAVES);
    }

    public FitnessPolicy getFitness() { return fitness; }
    public boolean isIncludeCompletedUnits() { return includeCompletedUnits; }
    public int getFitPerWave() { return fitPerWave; }
    public int getStagnationBaseWaves() { return stagnationBaseWaves; }
    public int getStagnationExtraWaves() { return stagnationExtraWaves; }
}
