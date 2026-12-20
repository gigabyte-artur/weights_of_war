package ru.gigabyteartur.weights_of_war.units;

import org.junit.jupiter.api.Test;
import ru.gigabyteartur.weights_of_war.HeadlessGdxTest;
import ru.gigabyteartur.weights_of_war.testutil.TestUnit;

import static org.junit.jupiter.api.Assertions.*;

// Штраф за застревание: базовый класс копит секунды, силу штрафа и ноль снизу
// задаёт фитнесс-функция каждого типа юнитов.
public class StuckPenaltyTest extends HeadlessGdxTest
{
    @Test
    public void threeStuckSecondsCostTwoFitness()
    {
        TestUnit unit = new TestUnit(0, 0);
        unit.setFit(10);

        unit.AccumulateStuck(3.0f);

        assertEquals(8, unit.getFit());
    }

    // Дробные секунды не теряются: остаток доживает до целого штрафа.
    @Test
    public void fractionalSecondsAccumulateUntilCharged()
    {
        TestUnit unit = new TestUnit(0, 0);
        unit.setFit(10);

        for (int i = 0; i < 5; i++)
        {
            unit.AccumulateStuck(0.25f);
            assertEquals(10, unit.getFit(), "до полутора секунд штраф ещё не списывается");
        }

        unit.AccumulateStuck(0.25f);
        assertEquals(9, unit.getFit(), "полторы секунды должны стоить один штраф");

        for (int i = 0; i < 6; i++)
        {
            unit.AccumulateStuck(0.25f);
        }
        assertEquals(8, unit.getFit());
    }

    // Фитнесс не уходит ниже нуля: штраф сперва съедает заработанное.
    @Test
    public void penaltyNeverDrivesFitnessBelowZero()
    {
        TestUnit idle = new TestUnit(0, 0);
        idle.AccumulateStuck(5.0f);
        assertEquals(0, idle.getFit(), "заработать минус юнит не может");

        TestUnit poor = new TestUnit(0, 0);
        poor.setFit(1);
        poor.AccumulateStuck(5.0f);
        assertEquals(0, poor.getFit(), "штраф больше заработанного — остаётся ноль");
    }

    // Каждый тип юнитов считает штраф в своей фитнесс-функции и держит ноль снизу.
    @Test
    public void everyUnitTypeHandlesStuckPenalty()
    {
        BattleUnitCommon[] units =
        {
                new UnitSwordman(0, 0),
                new UnitArcher(0, 0),
                new UnitShieldman(0, 0),
                new UnitPriest(0, 0),
                new UnitScout(0, 0),
        };

        for (BattleUnitCommon unit : units)
        {
            unit.setFit(10);
            unit.IncreaseFit(3, BattleUnitCommon.FitType.STUCK_PENALTY);
            assertEquals(7, unit.getFit(), unit.GetClassName() + ": штраф за застревание не применён");

            unit.setFit(2);
            unit.IncreaseFit(5, BattleUnitCommon.FitType.STUCK_PENALTY);
            assertEquals(0, unit.getFit(), unit.GetClassName() + ": фитнесс ушёл в минус");

            unit.setFit(10);
            unit.AccumulateStuck(3.0f);
            assertEquals(8, unit.getFit(), unit.GetClassName() + ": три секунды должны стоить два штрафа");
        }
    }

    // Переиспользованный юнит не уносит остаток штрафа в новое поколение.
    @Test
    public void resetUnitStateClearsStuckAccount()
    {
        TestUnit unit = new TestUnit(0, 0);
        unit.AccumulateStuck(1.25f);
        unit.ResetUnitState();
        assertEquals(0f, unit.getStuck(), "таймер застревания обязан обнулиться");
        unit.setFit(1);

        unit.AccumulateStuck(0.5f);

        assertEquals(1, unit.getFit(), "остаток прошлого поколения применился к новому");
    }
}
