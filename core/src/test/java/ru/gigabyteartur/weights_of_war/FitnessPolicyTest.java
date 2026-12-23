package ru.gigabyteartur.weights_of_war;

import org.junit.jupiter.api.Test;
import ru.gigabyteartur.weights_of_war.training.FitnessPolicy;
import ru.gigabyteartur.weights_of_war.training.KillsOnlyFitness;
import ru.gigabyteartur.weights_of_war.training.StandardFitness;
import ru.gigabyteartur.weights_of_war.training.TrainingProfile;
import ru.gigabyteartur.weights_of_war.world.RunOptions;
import ru.gigabyteartur.weights_of_war.world.WorldFactory;
import ru.gigabyteartur.weights_of_war.world.WorldScenarios;
import ru.gigabyteartur.weights_of_war.units.*;

import static org.junit.jupiter.api.Assertions.*;

class FitnessPolicyTest extends HeadlessGdxTest
{
    @Test
    void standardPolicyPreservesEveryUnitEventAndRounding()
    {
        BattleUnitCommon[] units = {new UnitSwordman(), new UnitArcher(), new UnitShieldman(),
                new UnitPriest(), new UnitScout()};
        int[][] expected = {{3, 15, 0, 0, 3, 3, 0, -3, 0, 0}, {3, 15, 0, 0, 3, 3, 0, -3, 0, 0},
                {2, 15, 5, 0, 3, 3, 0, -3, 0, 0}, {0, 0, 0, 3, 0, 0, 0, -3, 3, 0},
                {0, 15, 0, 0, 0, 3, 3, -3, 0, 3}};
        FitnessPolicy policy = new StandardFitness();
        for (int i = 0; i < units.length; i++)
            for (BattleUnitCommon.FitType type : BattleUnitCommon.FitType.values())
                assertEquals(expected[i][type.ordinal()], policy.Calculate(units[i], null, 3, type),
                        units[i].getClass().getSimpleName() + "/" + type);
    }

    @Test
    void killsOnlyPolicyIgnoresDamageAndPenaltiesForAllTypes()
    {
        FitnessPolicy policy = new KillsOnlyFitness();
        UnitSwordman unit = new UnitSwordman();
        for (BattleUnitCommon.FitType type : BattleUnitCommon.FitType.values())
            assertEquals(type == BattleUnitCommon.FitType.KILLED_ENEMY_UNIT ? 100 : 0,
                    policy.Calculate(unit, null, 100, type));
    }

    @Test
    void customPolicyReceivesOwningWorldAndSurvivesReuse()
    {
        FitnessPolicy policy = (unit, world, amount, type) -> world.GetUnits().size() * amount;
        TrainingProfile profile = new TrainingProfile(policy, false, 50, 4, 8);
        GameWorld world = WorldFactory.Create(WorldScenarios.Duel(), new RunOptions()
                .WithTraining(profile).WithNetworkLoading(false).WithNetworkSaving(false));
        UnitSwordman unit = new UnitSwordman();
        world.AddUnit(unit);
        unit.IncreaseFit(2, BattleUnitCommon.FitType.DAMAGE_TO_UNITS);
        assertEquals(6, unit.getFit());
        unit.setHealth(0);
        unit.Reset(100, 100);
        unit.ResetUnitState();
        unit.IncreaseFit(2, BattleUnitCommon.FitType.DAMAGE_TO_UNITS);
        assertEquals(6, unit.getFit());
    }

    @Test
    void penaltyDoesNotMakeFitnessNegative()
    {
        UnitSwordman unit = new UnitSwordman();
        unit.setFit(2);
        unit.IncreaseFit(3, BattleUnitCommon.FitType.STUCK_PENALTY);
        assertEquals(0, unit.getFit());
    }
}
