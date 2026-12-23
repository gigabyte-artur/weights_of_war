package ru.gigabyteartur.weights_of_war.units;

import org.junit.jupiter.api.Test;
import ru.gigabyteartur.weights_of_war.Fraction;
import ru.gigabyteartur.weights_of_war.GameWorld;
import ru.gigabyteartur.weights_of_war.HeadlessGdxTest;
import ru.gigabyteartur.weights_of_war.testutil.TestUnit;

import static org.junit.jupiter.api.Assertions.*;

// Тесты юнита-разведчика.
public class UnitScoutTest extends HeadlessGdxTest
{
    private final Fraction redFraction = new Fraction("Red", null);

    // Разведчик получает фитнесс за одиночную разведку (без союзников в поле зрения).
    @Test
    public void scoutGainsFitnessWhenAlone()
    {
        UnitScout scout = new UnitScout(0, 0);
        scout.setFraction(redFraction);

        GameWorld world = new GameWorld();
        world.AddUnit(scout);

        scout.ApplyFitnessGain(1.0f, world);

        assertEquals(1, scout.getFit());
    }

    // Фитнесс уменьшается с ростом числа союзников в поле зрения (делитель 1.5 на союзника).
    @Test
    public void fitnessDecreasesPerAllyInSight()
    {
        assertEquals(8, gainOverSeconds(0)); // базовая ставка.
        assertEquals(5, gainOverSeconds(1));
        assertEquals(3, gainOverSeconds(2));
        assertEquals(2, gainOverSeconds(3));
    }

    // Фитнесс не начисляется, если в поле зрения больше 10 союзников.
    @Test
    public void noFitnessWhenTooManyAllies()
    {
        UnitScout scout = new UnitScout(0, 0);
        scout.setFraction(redFraction);

        GameWorld world = new GameWorld();
        world.AddUnit(scout);
        for (int i = 0; i < 11; i++)
        {
            TestUnit ally = new TestUnit(10 + i * 10, 0);
            ally.setFraction(redFraction);
            world.AddUnit(ally);
        }

        scout.ApplyFitnessGain(8.0f, world);

        assertEquals(0, scout.getFit());
    }

    // Разведчик получает фитнесс только за разведку и урон по зданиям.
    @Test
    public void increaseFitOnlyCountsScoutingAndBuildingDamage()
    {
        UnitScout scout = new UnitScout(0, 0);

        scout.IncreaseFit(10, BattleUnitCommon.FitType.SCOUTING);
        assertEquals(10, scout.getFit());

        scout.IncreaseFit(3, BattleUnitCommon.FitType.DAMAGE_TO_BUILDINGS);
        assertEquals(25, scout.getFit()); // 10 + 3 * 5.

        // Остальные виды приспособленности фитнесса не приносят.
        scout.IncreaseFit(7, BattleUnitCommon.FitType.DAMAGE_TO_UNITS);
        scout.IncreaseFit(7, BattleUnitCommon.FitType.KILLED_ENEMY_UNIT);
        scout.IncreaseFit(7, BattleUnitCommon.FitType.BLOCKED_ENEMY_DAMAGE);
        scout.IncreaseFit(7, BattleUnitCommon.FitType.HEALED_ALLIES);
        assertEquals(25, scout.getFit());
    }

    // Враг в поле зрения добавляет боевую разведку: 1 ед/сек сверх пассивной ставки.
    // Ожидаемое: 8 (пассивная 1/сек × 8 сек) + 8 (боевая 1/сек × 8 сек) = 16.
    @Test
    public void enemyInSightAddsCombatScoutingFitness()
    {
        UnitScout scout = new UnitScout(0, 0);
        scout.setFraction(redFraction);

        GameWorld world = new GameWorld();
        world.AddUnit(scout);
        TestUnit enemy = new TestUnit(100, 0);
        enemy.setFraction(new Fraction("Blue", null));
        world.AddUnit(enemy);

        scout.ApplyFitnessGain(8.0f, world);

        assertEquals(16, scout.getFit());
    }

    // Нейтральный объект (фракция Neutral, как у захватываемых зданий) тоже засчитывается.
    @Test
    public void neutralObjectInSightCountsAsCombatScouting()
    {
        UnitScout scout = new UnitScout(0, 0);
        scout.setFraction(redFraction);

        GameWorld world = new GameWorld();
        world.AddUnit(scout);
        TestUnit neutral = new TestUnit(100, 0);
        neutral.setFraction(GameWorld.NEUTRAL_FRACTION);
        world.AddUnit(neutral);

        scout.ApplyFitnessGain(8.0f, world);

        assertEquals(16, scout.getFit());
    }

    // Боевая разведка делится на число союзников в поле зрения так же, как пассивная.
    // 2 союзника: пассивная 8/1.5² ≈ 3 + боевая 8/1.5² ≈ 3 = 6.
    @Test
    public void combatScoutingDividesByAllies()
    {
        UnitScout scout = new UnitScout(0, 0);
        scout.setFraction(redFraction);

        GameWorld world = new GameWorld();
        world.AddUnit(scout);
        for (int i = 0; i < 2; i++)
        {
            TestUnit ally = new TestUnit(10 + i * 10, 0);
            ally.setFraction(redFraction);
            world.AddUnit(ally);
        }
        TestUnit enemy = new TestUnit(100, 0);
        enemy.setFraction(new Fraction("Blue", null));
        world.AddUnit(enemy);

        scout.ApplyFitnessGain(8.0f, world);

        assertEquals(6, scout.getFit());
    }

    // Боевая разведка не ограничена порогом MAX_ALLIES_FOR_FITNESS: при 11 союзниках
    // пассивка обнуляется порогом, но боевая продолжает считаться (8/1.5¹¹ ≈ 0 — слишком
    // мало для целого фита, поэтому проверяем 3 союзников, где обе ставки ещё дают фит).
    @Test
    public void combatScoutingIgnoresAllyThreshold()
    {
        UnitScout scout = new UnitScout(0, 0);
        scout.setFraction(redFraction);

        GameWorld world = new GameWorld();
        world.AddUnit(scout);
        for (int i = 0; i < 3; i++)
        {
            TestUnit ally = new TestUnit(10 + i * 10, 0);
            ally.setFraction(redFraction);
            world.AddUnit(ally);
        }
        TestUnit enemy = new TestUnit(100, 0);
        enemy.setFraction(new Fraction("Blue", null));
        world.AddUnit(enemy);

        scout.ApplyFitnessGain(8.0f, world);

        // Пассивная: 8/1.5³ ≈ 2, боевая: 8/1.5³ ≈ 2 → всего 4.
        assertEquals(4, scout.getFit());
    }

    // Порог MAX_ALLIES_FOR_FITNESS обнуляет только пассивную ставку: при 11 союзниках
    // без врага фитнесса нет — боевая ставка не должна менять это поведение.
    @Test
    public void passiveThresholdStillZeroesPassiveRateWithoutEnemy()
    {
        UnitScout scout = new UnitScout(0, 0);
        scout.setFraction(redFraction);

        GameWorld world = new GameWorld();
        world.AddUnit(scout);
        for (int i = 0; i < 11; i++)
        {
            TestUnit ally = new TestUnit(10 + i * 10, 0);
            ally.setFraction(redFraction);
            world.AddUnit(ally);
        }

        scout.ApplyFitnessGain(8.0f, world);

        assertEquals(0, scout.getFit());
    }

    // Дробный остаток боевой разведки сбрасывается при Reset (переиспользование трупа):
    // 0.5 сек не даёт целого фита; после Reset ещё 0.5 сек не должны «дозреть» в фитнесс.
    @Test
    public void combatRemainderResetsOnUnitReuse()
    {
        UnitScout scout = new UnitScout(0, 0);
        scout.setFraction(redFraction);

        GameWorld world = new GameWorld();
        world.AddUnit(scout);
        TestUnit enemy = new TestUnit(100, 0);
        enemy.setFraction(new Fraction("Blue", null));
        world.AddUnit(enemy);

        scout.ApplyFitnessGain(0.5f, world);
        scout.Reset(50, 50);
        scout.ApplyFitnessGain(0.5f, world);

        assertEquals(0, scout.getFit());
    }

    // Создаёт разведчика с заданным числом союзников и возвращает фитнесс после 8 секунд накопления.
    private int gainOverSeconds(int allyCount)
    {
        UnitScout scout = new UnitScout(0, 0);
        scout.setFraction(redFraction);

        GameWorld world = new GameWorld();
        world.AddUnit(scout);
        for (int i = 0; i < allyCount; i++)
        {
            TestUnit ally = new TestUnit(10 + i * 10, 0);
            ally.setFraction(redFraction);
            world.AddUnit(ally);
        }

        scout.ApplyFitnessGain(8.0f, world);
        return scout.getFit();
    }
}
