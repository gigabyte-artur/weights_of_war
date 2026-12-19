package ru.gigabyteartur.weights_of_war.chronicle;

import com.badlogic.gdx.graphics.Color;
import org.junit.jupiter.api.Test;
import ru.gigabyteartur.weights_of_war.Fraction;
import ru.gigabyteartur.weights_of_war.GameWorld;
import ru.gigabyteartur.weights_of_war.HeadlessGdxTest;
import ru.gigabyteartur.weights_of_war.PlacedObject;
import ru.gigabyteartur.weights_of_war.buildings.BuildingGoldMine;
import ru.gigabyteartur.weights_of_war.buildings.BuildingTower;

import java.util.ArrayList;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Летопись пишет смену владельца здания и только её: нейтральное здание стало чужим —
 * это захват, здание уже чужой фракции — переподчинение с указанием, у кого отняли.
 * Летопись строится по переходам состояния между сканами, поэтому два скана подряд на
 * неизменном мире не должны добавить ни строки.
 */
public class ChronicleCaptureTest extends HeadlessGdxTest
{
    private final Fraction red = new Fraction("Red", Color.RED, null);
    private final Fraction blue = new Fraction("Blue", Color.BLUE, null);

    private static ArrayList<PlacedObject> UnitsOf(PlacedObject... objects)
    {
        ArrayList<PlacedObject> units = new ArrayList<PlacedObject>();
        for (PlacedObject object : objects)
        {
            units.add(object);
        }
        return units;
    }

    // Первый скан только открывает летопись: здания ещё никто не трогал, и «захват»
    // на старте означал бы, что летопись путает расстановку с боем.
    @Test
    public void firstScanOnlyOpensTheChronicle()
    {
        BuildingGoldMine mine = new BuildingGoldMine(100, 100);
        mine.setFraction(GameWorld.NEUTRAL_FRACTION);
        BattleChronicle chronicle = new BattleChronicle();

        chronicle.Scan(UnitsOf(mine), 0f);

        assertEquals(1, chronicle.GetEvents().size());
        assertEquals(ChronicleEvent.Kind.BATTLE_OPENED, chronicle.GetEvents().get(0).GetKind());
    }

    // Нейтральное здание перешло к фракции: событие «захвачено», с названием здания,
    // новым владельцем и временем, в котором переход заметили.
    @Test
    public void neutralBuildingBecomesOwnedWritesCapturedEvent()
    {
        BuildingGoldMine mine = new BuildingGoldMine(100, 200);
        mine.setFraction(GameWorld.NEUTRAL_FRACTION);
        ArrayList<PlacedObject> units = UnitsOf(mine);
        BattleChronicle chronicle = new BattleChronicle();
        chronicle.Scan(units, 0f);

        mine.Capture(red);
        chronicle.Scan(units, 84f);

        ChronicleEvent event = chronicle.GetEvents().get(chronicle.GetEvents().size() - 1);
        assertEquals(ChronicleEvent.Kind.BUILDING_CAPTURED, event.GetKind());
        assertEquals("Золотая шахта", event.GetBuildingName());
        assertEquals(84f, event.GetGameSeconds(), 0.001f);
        assertSame(red, event.GetActor());
        assertEquals(240, event.GetY());
    }

    // Здание уже чьё-то: это отбитая точка, и без «у кого» строка бесполезна для
    // разбора боя — не понять, кто держал её до штурма.
    @Test
    public void buildingTakenFromAnotherFractionWritesSeizedEventWithPreviousOwner()
    {
        BuildingGoldMine mine = new BuildingGoldMine(0, 0);
        mine.setFraction(red);
        ArrayList<PlacedObject> units = UnitsOf(mine);
        BattleChronicle chronicle = new BattleChronicle();
        chronicle.Scan(units, 0f);

        mine.Capture(blue);
        chronicle.Scan(units, 30f);

        ChronicleEvent event = chronicle.GetEvents().get(1);
        assertEquals(ChronicleEvent.Kind.BUILDING_SEIZED, event.GetKind());
        assertSame(red, event.GetVictim());
        assertSame(blue, event.GetActor());
    }

    // Скан ничего не меняет: повторный обход того же мира не должен плодить строки,
    // иначе лента растёт каждый тик и в ней тонут настоящие события.
    @Test
    public void rescanOfUnchangedWorldWritesNothing()
    {
        BuildingGoldMine mine = new BuildingGoldMine(0, 0);
        mine.setFraction(red);
        BuildingTower tower = new BuildingTower(500, 500);
        tower.setFraction(blue);
        ArrayList<PlacedObject> units = UnitsOf(mine, tower);
        BattleChronicle chronicle = new BattleChronicle();
        chronicle.Scan(units, 0f);
        int afterFirst = chronicle.GetEvents().size();

        chronicle.Scan(units, 1f);
        chronicle.Scan(units, 2f);

        assertEquals(afterFirst, chronicle.GetEvents().size());
    }
}
