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
    private final float deathFitPenalty;

    public TrainingProfile(FitnessPolicy fitness, boolean includeCompletedUnits,
                           int fitPerWave, int stagnationBaseWaves, int stagnationExtraWaves)
    {
        this(fitness, includeCompletedUnits, fitPerWave, stagnationBaseWaves, stagnationExtraWaves, 1f);
    }

    public TrainingProfile(FitnessPolicy fitness, boolean includeCompletedUnits,
                           int fitPerWave, int stagnationBaseWaves, int stagnationExtraWaves,
                           float deathFitPenalty)
    {
        this.fitness = Objects.requireNonNull(fitness);
        this.includeCompletedUnits = includeCompletedUnits;
        this.fitPerWave = fitPerWave;
        this.stagnationBaseWaves = stagnationBaseWaves;
        this.stagnationExtraWaves = stagnationExtraWaves;
        this.deathFitPenalty = deathFitPenalty;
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

    // Штраф за смерть: дисконт фита мёртвого юнита при отборе (1 — без штрафа).
    // Смерть перестаёт быть бесплатной: выживший, продолживший убивать, обгоняет
    // погибшего с тем же накопленным фитом, и «драться до конца» теряет смысл.
    public TrainingProfile WithDeathPenalty(float penalty)
    {
        return new TrainingProfile(fitness, includeCompletedUnits, fitPerWave,
                stagnationBaseWaves, stagnationExtraWaves, penalty);
    }

    public FitnessPolicy getFitness() { return fitness; }
    public boolean isIncludeCompletedUnits() { return includeCompletedUnits; }
    public int getFitPerWave() { return fitPerWave; }
    public int getStagnationBaseWaves() { return stagnationBaseWaves; }
    public int getStagnationExtraWaves() { return stagnationExtraWaves; }
    public float getDeathFitPenalty() { return deathFitPenalty; }
}
