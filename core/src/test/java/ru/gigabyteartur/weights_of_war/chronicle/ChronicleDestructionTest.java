package ru.gigabyteartur.weights_of_war.chronicle;

import com.badlogic.gdx.graphics.Color;
import org.junit.jupiter.api.Test;
import ru.gigabyteartur.weights_of_war.Fraction;
import ru.gigabyteartur.weights_of_war.GameWorld;
import ru.gigabyteartur.weights_of_war.HeadlessGdxTest;
import ru.gigabyteartur.weights_of_war.PlacedObject;
import ru.gigabyteartur.weights_of_war.Team;
import ru.gigabyteartur.weights_of_war.buildings.BuildingBarbarianCamp;
import ru.gigabyteartur.weights_of_war.buildings.BuildingCore;
import ru.gigabyteartur.weights_of_war.buildings.BuildingGoldMine;
import ru.gigabyteartur.weights_of_war.buildings.BuildingTower;

import java.util.ArrayList;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Разрушения и выбывание: летопись пишет гибель здания, а если это ядро — следом и
 * выбывание фракции (и команды, когда фракция играла за команду). Виновник берётся из
 * отметки последнего удара, потому что скан видит только итог тика, а не кто бил.
 */
public class ChronicleDestructionTest extends HeadlessGdxTest
{
    private final Fraction green = new Fraction("Green", Color.FOREST, null);
    private final Fraction cyan = new Fraction("Cyan", Color.CYAN, null);
    private final Fraction yellow = new Fraction("Yellow", Color.YELLOW, null);

    private static ArrayList<PlacedObject> UnitsOf(PlacedObject... objects)
    {
        ArrayList<PlacedObject> units = new ArrayList<PlacedObject>();
        for (PlacedObject object : objects)
        {
            units.add(object);
        }
        return units;
    }

    private static ChronicleEvent Last(BattleChronicle chronicle)
    {
        ArrayList<ChronicleEvent> events = chronicle.GetEvents();
        return events.get(events.size() - 1);
    }

    private static int CountOf(BattleChronicle chronicle, ChronicleEvent.Kind kind)
    {
        int count = 0;
        for (ChronicleEvent event : chronicle.GetEvents())
        {
            if (event.GetKind() == kind)
            {
                count++;
            }
        }
        return count;
    }

    private static BuildingCore CoreAt(int x, int y, Fraction fraction)
    {
        BuildingCore core = new BuildingCore(x, y);
        core.setFraction(fraction);
        return core;
    }

    // Башня разрушена: важно не только «упала», но и чья волна дошла — без виновника
    // постмортем боя не отвечает на вопрос, кто эту точку снял.
    @Test
    public void destroyedTowerIsWrittenWithOwnerAndAttacker()
    {
        BuildingTower tower = new BuildingTower(300, 300);
        tower.setFraction(cyan);
        ArrayList<PlacedObject> units = UnitsOf(tower);
        BattleChronicle chronicle = new BattleChronicle();
        chronicle.Scan(units, 0f);

        tower.RecordAttacker(green, "Лучник");
        tower.setHealth(0);
        chronicle.Scan(units, 187f);

        ChronicleEvent event = Last(chronicle);
        assertEquals(ChronicleEvent.Kind.BUILDING_DESTROYED, event.GetKind());
        assertEquals("Сторожевая башня", event.GetBuildingName());
        assertSame(cyan, event.GetVictim());
        assertSame(green, event.GetActor());
        assertEquals("Лучник", event.GetAttackerClass());
        assertEquals(330, event.GetY());
    }

    // Башня возрождается (RESPAWN_TIME) — летопись обязана это сказать, иначе «башня
    // разрушена» висит последней строкой над живой башней на карте.
    @Test
    public void rebuiltTowerIsWrittenAfterDestruction()
    {
        BuildingTower tower = new BuildingTower(0, 0);
        tower.setFraction(cyan);
        ArrayList<PlacedObject> units = UnitsOf(tower);
        BattleChronicle chronicle = new BattleChronicle();
        chronicle.Scan(units, 0f);

        tower.setHealth(0);
        chronicle.Scan(units, 10f);
        tower.setHealth(tower.getMaxHealth());
        chronicle.Scan(units, 190f);

        ChronicleEvent event = Last(chronicle);
        assertEquals(ChronicleEvent.Kind.TOWER_REBUILT, event.GetKind());
        assertSame(cyan, event.GetActor());
        assertEquals(1, CountOf(chronicle, ChronicleEvent.Kind.BUILDING_DESTROYED));
    }

    // Гибель ядра — два события подряд: здание разрушено и фракция выбыла. Порядок
    // важен: читая ленту сверху вниз, причина должна стоять раньше следствия.
    @Test
    public void destroyedCoreWritesEliminationRightAfterDestruction()
    {
        BuildingCore core = CoreAt(100, 100, yellow);
        ArrayList<PlacedObject> units = UnitsOf(core);
        BattleChronicle chronicle = new BattleChronicle();
        chronicle.Scan(units, 0f);

        core.RecordAttacker(green, "Мечник");
        core.setHealth(0);
        chronicle.Scan(units, 571f);

        int first = chronicle.GetEvents().size() - 2;
        assertEquals(ChronicleEvent.Kind.BUILDING_DESTROYED, chronicle.GetEvents().get(first).GetKind());
        ChronicleEvent elimination = chronicle.GetEvents().get(first + 1);
        assertEquals(ChronicleEvent.Kind.FACTION_ELIMINATED, elimination.GetKind());
        assertSame(yellow, elimination.GetVictim());
    }

    // Фракция выбывает один раз: мёртвое ядро остаётся в списке объектов, и без
    // снимка живых сторон каждое следующее сканирование писало бы «выбыла» заново.
    @Test
    public void eliminationIsWrittenOnlyOnce()
    {
        BuildingCore core = CoreAt(0, 0, yellow);
        ArrayList<PlacedObject> units = UnitsOf(core);
        BattleChronicle chronicle = new BattleChronicle();
        chronicle.Scan(units, 0f);

        core.setHealth(0);
        chronicle.Scan(units, 10f);
        chronicle.Scan(units, 20f);
        chronicle.Scan(units, 30f);

        assertEquals(1, CountOf(chronicle, ChronicleEvent.Kind.FACTION_ELIMINATED));
    }

    // Команда — отдельная сторона: условие победы считается по командам, поэтому
    // выбывание команды пишется только когда падает её последнее ядро.
    @Test
    public void teamLeavesChronicleWhenItsLastFractionFalls()
    {
        Team team = new Team("A");
        Fraction first = new Fraction("Red", Color.RED, team);
        Fraction second = new Fraction("Crimson", Color.RED, team);
        BuildingCore firstCore = CoreAt(0, 0, first);
        BuildingCore secondCore = CoreAt(2000, 0, second);
        ArrayList<PlacedObject> units = UnitsOf(firstCore, secondCore);
        BattleChronicle chronicle = new BattleChronicle();
        chronicle.Scan(units, 0f);

        firstCore.setHealth(0);
        chronicle.Scan(units, 10f);
        assertEquals(0, CountOf(chronicle, ChronicleEvent.Kind.TEAM_ELIMINATED));

        secondCore.setHealth(0);
        chronicle.Scan(units, 20f);
        ChronicleEvent event = Last(chronicle);
        assertEquals(ChronicleEvent.Kind.TEAM_ELIMINATED, event.GetKind());
        assertEquals("A", event.GetTeamName());
    }

    // Ядро появилось в ходе боя (выросло из лагеря): новая сторона на карте — событие
    // того же уровня, что и чужое выбывание.
    @Test
    public void newlyBuiltCoreRisesInChronicle()
    {
        BuildingCore core = CoreAt(0, 0, yellow);
        ArrayList<PlacedObject> units = UnitsOf(core);
        BattleChronicle chronicle = new BattleChronicle();
        chronicle.Scan(units, 0f);

        Fraction barbarians = new Fraction("Barbarians", Color.BROWN, null);
        units.add(CoreAt(1500, 1500, barbarians));
        chronicle.Scan(units, 475f);

        ChronicleEvent event = Last(chronicle);
        assertEquals(ChronicleEvent.Kind.FACTION_RISEN, event.GetKind());
        assertSame(barbarians, event.GetActor());
    }

    // Спавн лагеря и его превращение приходят из мира явными вызовами: состав списка
    // зданий меняется, а состояние существующего — нет, и по диффу это не видно.
    @Test
    public void campSpawnAndTransformComeFromWorldCalls()
    {
        BuildingBarbarianCamp camp = new BuildingBarbarianCamp(640, 210);
        camp.setFraction(GameWorld.NEUTRAL_FRACTION);
        BattleChronicle chronicle = new BattleChronicle();
        chronicle.Scan(UnitsOf(camp), 0f);

        chronicle.CampSpawned(camp, 200f);

        BuildingCore core = CoreAt(640, 210, new Fraction("Barbarians", Color.BROWN, null));
        chronicle.CampBecameCore(camp, core, 560f);

        assertEquals(ChronicleEvent.Kind.CAMP_SPAWNED, chronicle.GetEvents().get(1).GetKind());
        ChronicleEvent transform = chronicle.GetEvents().get(2);
        assertEquals(ChronicleEvent.Kind.CAMP_BECAME_CORE, transform.GetKind());
        assertSame(core.getFraction(), transform.GetActor());
        assertEquals("Лагерь варваров", transform.GetBuildingName());
    }

    // Захват обнуляет прочность и тут же поднимает её: скан в середине тика увидел бы
    // разрушение там, где бойцы просто сменили флаг.
    @Test
    public void zeroedHealthAndCaptureInOneTickWritesCaptureOnly()
    {
        BuildingGoldMine mine = new BuildingGoldMine(0, 0);
        mine.setFraction(GameWorld.NEUTRAL_FRACTION);
        ArrayList<PlacedObject> units = UnitsOf(mine);
        BattleChronicle chronicle = new BattleChronicle();
        chronicle.Scan(units, 0f);

        mine.setHealth(0);
        mine.Capture(green);
        chronicle.Scan(units, 60f);

        assertEquals(0, CountOf(chronicle, ChronicleEvent.Kind.BUILDING_DESTROYED));
        assertEquals(1, CountOf(chronicle, ChronicleEvent.Kind.BUILDING_CAPTURED));
    }

    // Итог боя приходит из мира, а не из диффа состояния: победителя знает проверка
    // условия победы. Ничейный конец записывается так же — бой обрывается по лимиту
    // поколений, и пустая строка в ленте это скрывала бы.
    @Test
    public void closingWritesWinnerOrDraw()
    {
        BuildingGoldMine mine = new BuildingGoldMine(0, 0);
        mine.setFraction(green);
        ArrayList<PlacedObject> units = UnitsOf(mine);
        BattleChronicle chronicle = new BattleChronicle();
        chronicle.Scan(units, 0f);

        chronicle.Close(green, 900f);

        ChronicleEvent win = Last(chronicle);
        assertEquals(ChronicleEvent.Kind.BATTLE_CLOSED, win.GetKind());
        assertSame(green, win.GetActor());

        BattleChronicle draw = new BattleChronicle();
        draw.Scan(units, 0f);
        draw.Close(null, 100f);
        assertEquals(ChronicleEvent.Kind.BATTLE_CLOSED, Last(draw).GetKind());
        assertNull(Last(draw).GetActor());
    }
}
