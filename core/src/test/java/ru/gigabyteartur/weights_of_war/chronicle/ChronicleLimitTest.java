package ru.gigabyteartur.weights_of_war.chronicle;

import org.junit.jupiter.api.Test;
import ru.gigabyteartur.weights_of_war.Fraction;
import ru.gigabyteartur.weights_of_war.GameWorld;
import ru.gigabyteartur.weights_of_war.HeadlessGdxTest;
import ru.gigabyteartur.weights_of_war.PlacedObject;
import ru.gigabyteartur.weights_of_war.buildings.BuildingGoldMine;

import java.util.ArrayList;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Лента конечна: прогон обучения идёт часами и без потолка съел бы память, а хвост
 * ленты всё равно никто не читает построчно.
 */
public class ChronicleLimitTest extends HeadlessGdxTest
{
    private final Fraction red = new Fraction("Red", null);
    private final Fraction blue = new Fraction("Blue", null);

    // Подавленные события не исчезают молча: без счётчика обрезанная лента выглядела
    // бы полной, и постмортем судил бы о бое по его первой части.
    @Test
    public void pastLimitChronicleStopsGrowingAndCountsSuppressedEvents()
    {
        BuildingGoldMine mine = new BuildingGoldMine(0, 0);
        mine.setFraction(GameWorld.NEUTRAL_FRACTION);
        ArrayList<PlacedObject> units = new ArrayList<PlacedObject>();
        units.add(mine);
        BattleChronicle chronicle = new BattleChronicle();
        chronicle.Scan(units, 0f);

        for (int step = 0; step < BattleChronicle.MAX_EVENTS + 50; step++)
        {
            mine.Capture(step % 2 == 0 ? red : blue);
            chronicle.Scan(units, step);
        }

        assertEquals(BattleChronicle.MAX_EVENTS, chronicle.GetEvents().size());
        assertTrue(chronicle.GetSuppressedCount() > 0, "подавленные события посчитаны");
    }
}
