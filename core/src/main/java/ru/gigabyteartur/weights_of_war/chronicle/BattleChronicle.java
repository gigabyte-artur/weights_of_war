package ru.gigabyteartur.weights_of_war.chronicle;

import ru.gigabyteartur.weights_of_war.Fraction;
import ru.gigabyteartur.weights_of_war.GameWorld;
import ru.gigabyteartur.weights_of_war.PlacedObject;
import ru.gigabyteartur.weights_of_war.Team;
import ru.gigabyteartur.weights_of_war.buildings.BattleBuildingCommon;
import ru.gigabyteartur.weights_of_war.buildings.BuildingCore;
import ru.gigabyteartur.weights_of_war.buildings.BuildingTower;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;

// Летопись боя: лента важных событий — кто что захватил, что разрушено, кто выбыл.
//
// События берутся из переходов состояния, а не из точек урона: здоровье в мире
// меняется в нескольких местах, объекты при гибели не удаляются (мёртвое здание
// остаётся в списке, а труп юнита переиспользуется ядром), и любое событие,
// привязанное к одному применителю урона, молча пропадёт, когда появится новый.
// Поэтому скан раз в тик сравнивает снимок зданий с предыдущим.
public class BattleChronicle
{
    // Потолок ленты. Переходов за бой десятки-сотни даже в длинной партии, так что
    // упирается в него только бесконечный прогон обучения — для него важнее не
    // пустой список, чем последние тысячи строк.
    public final static int MAX_EVENTS = 10000;

    private final ArrayList<ChronicleEvent> events = new ArrayList<ChronicleEvent>();
    private int suppressed = 0;   // сколько событий не попали в ленту из-за потолка.
    private final HashMap<PlacedObject, Snapshot> snapshots = new HashMap<PlacedObject, Snapshot>();
    private final HashSet<PlacedObject> seen = new HashSet<PlacedObject>();   // здания текущего скана, для чистки снимков.
    private final HashSet<Fraction> livingFactions = new HashSet<Fraction>(); // стороны с живым ядром на прошлый скан.
    private final HashSet<Object> livingTeams = new HashSet<Object>();        // ключи команд с живым ядром на прошлый скан.
    private boolean seeded = false;                                 // первый скан только запоминаает расстановку.

    // Что о здании известно на прошлый скан: владелец и живость.
    private static final class Snapshot
    {
        private Fraction owner;
        private boolean alive;
    }

    // Обходит здания мира и дописывает события замеченных переходов. Вызывать после
    // того, как все объекты отработали тик: захват поднимает прочность с нуля до
    // максимума в том же тике, и скан в середине цикла увидел бы несуществующее
    // разрушение.
    public void Scan(ArrayList<PlacedObject> units, float gameSeconds)
    {
        seen.clear();
        for (PlacedObject object : units)
        {
            if (!(object instanceof BattleBuildingCommon))
            {
                continue;
            }
            seen.add(object);
            Snapshot previous = snapshots.get(object);
            if (previous == null)
            {
                Remember(object);
                continue;
            }
            Fraction owner = OwnerOf(object);
            boolean alive = !object.IsDead();
            if (owner != previous.owner)
            {
                // Смена флага важнее живости: при захвате прочность падает и сразу
                // восстанавливается, и «разрушено» в том же тике было бы выдумкой.
                RecordOwnership(object, previous.owner, gameSeconds);
            }
            else if (previous.alive && !alive)
            {
                RecordDestruction(object, gameSeconds);
            }
            else if (!previous.alive && alive && object instanceof BuildingTower)
            {
                RecordTowerRebuilt(object, owner, gameSeconds);
            }
            previous.owner = owner;
            previous.alive = alive;
        }
        DropVanished();

        if (!seeded)
        {
            seeded = true;
            Add(new ChronicleEvent(ChronicleEvent.Kind.BATTLE_OPENED, gameSeconds,
                    null, null, null, null, null, 0, 0));
            RememberSides(units);
            return;
        }
        DiffSides(units, gameSeconds);
    }

    // Смена владельца: нейтральное здание взяли впервые, чужое — отбили. Разные виды
    // потому что «взяли из ничьих рук» и «отняли у державшего» — разная цена события.
    private void RecordOwnership(PlacedObject object, Fraction previousOwner, float gameSeconds)
    {
        Fraction newOwner = OwnerOf(object);
        ChronicleEvent.Kind kind = previousOwner == null || previousOwner == GameWorld.NEUTRAL_FRACTION
                ? ChronicleEvent.Kind.BUILDING_CAPTURED
                : ChronicleEvent.Kind.BUILDING_SEIZED;
        Add(new ChronicleEvent(kind, gameSeconds, NameOf(object), newOwner, previousOwner,
                null, null, CenterX(object), CenterY(object)));
    }

    // Разрушение: виновник берётся из отметки последнего удара, которую оставляет
    // атакующая команда. Отметка живёт на объекте, а не в событии, потому что между
    // ударом и итогом тика их может быть несколько — важен последний.
    private void RecordDestruction(PlacedObject object, float gameSeconds)
    {
        BattleBuildingCommon building = (BattleBuildingCommon) object;
        Add(new ChronicleEvent(ChronicleEvent.Kind.BUILDING_DESTROYED, gameSeconds, NameOf(object),
                building.GetLastAttackerFraction(), building.getFraction(),
                building.GetLastAttackerClass(), null, CenterX(object), CenterY(object)));
    }

    // Башня воскресла: без этой строки последней над живой башней висело бы её же
    // разрушение. Ядро не возрождается, поэтому событие только про башню.
    private void RecordTowerRebuilt(PlacedObject object, Fraction owner, float gameSeconds)
    {
        Add(new ChronicleEvent(ChronicleEvent.Kind.TOWER_REBUILT, gameSeconds, NameOf(object),
                owner, null, null, null, CenterX(object), CenterY(object)));
    }

    // Лагерь появился в ходе боя: состава зданий в снимке раньше не было, дифф не
    // может отличить спавн лагеря от любой другой новой постройки, поэтому мир
    // говорит об этом явно.
    public void CampSpawned(BattleBuildingCommon camp, float gameSeconds)
    {
        Remember(camp);
        Add(new ChronicleEvent(ChronicleEvent.Kind.CAMP_SPAWNED, gameSeconds, camp.GetClassName(),
                camp.getFraction(), null, null, null, CenterX(camp), CenterY(camp)));
    }

    // Лагерь стал ядром: на карте появилась новая держащая сторона, и это тоже
    // приходит из мира, потому что старое здание при этом исчезает из списка.
    public void CampBecameCore(BattleBuildingCommon camp, BuildingCore core, float gameSeconds)
    {
        snapshots.remove(camp);
        Remember(core);
        Fraction owner = core.getFraction();
        Add(new ChronicleEvent(ChronicleEvent.Kind.CAMP_BECAME_CORE, gameSeconds, camp.GetClassName(),
                owner, null, null, null, CenterX(core), CenterY(core)));
        // Сторона уже засчитана этим событием: иначе следующий скан посчитал бы её
        // newly risen, и появление фракции попало бы в ленту дважды.
        if (owner != null && owner != GameWorld.NEUTRAL_FRACTION && livingFactions.add(owner))
        {
            Object key = Team.KeyOf(owner);
            if (key != null)
            {
                livingTeams.add(key);
            }
        }
    }

    // Кто держит живые ядра. Это тот же критерий, по которому игра считает победу,
    // поэтому и выбывание стороны лететопись обязана писать по нему, а не по
    // количеству юнитов: фракция без юнитов, но с ядром ещё в бою.
    private void DiffSides(ArrayList<PlacedObject> units, float gameSeconds)
    {
        HashSet<Fraction> factions = new HashSet<Fraction>();
        HashSet<Object> teams = new HashSet<Object>();
        for (PlacedObject object : units)
        {
            if (!(object instanceof BuildingCore) || object.IsDead())
            {
                continue;
            }
            Fraction owner = ((BuildingCore) object).getFraction();
            if (owner == null || owner == GameWorld.NEUTRAL_FRACTION)
            {
                continue;
            }
            factions.add(owner);
            teams.add(Team.KeyOf(owner));
        }

        for (Iterator<Fraction> it = livingFactions.iterator(); it.hasNext(); )
        {
            Fraction gone = it.next();
            if (factions.contains(gone))
            {
                continue;
            }
            it.remove();
            PlacedObject grave = LastCoreOf(units, gone);
            Add(new ChronicleEvent(ChronicleEvent.Kind.FACTION_ELIMINATED, gameSeconds, null,
                    null, gone, null, null,
                    grave != null ? CenterX(grave) : 0, grave != null ? CenterY(grave) : 0));
        }
        for (Iterator<Object> it = livingTeams.iterator(); it.hasNext(); )
        {
            Object gone = it.next();
            if (teams.contains(gone))
            {
                continue;
            }
            it.remove();
            if (!(gone instanceof Team))
            {
                continue;
            }
            Team team = (Team) gone;
            Add(new ChronicleEvent(ChronicleEvent.Kind.TEAM_ELIMINATED, gameSeconds, null,
                    null, null, null, team.getName(), 0, 0));
        }
        for (Fraction arrived : factions)
        {
            if (livingFactions.contains(arrived))
            {
                continue;
            }
            Add(new ChronicleEvent(ChronicleEvent.Kind.FACTION_RISEN, gameSeconds, null,
                    arrived, null, null, null, 0, 0));
        }
        livingFactions.retainAll(factions);
        livingFactions.addAll(factions);
        livingTeams.retainAll(teams);
        livingTeams.addAll(teams);
    }

    private void RememberSides(ArrayList<PlacedObject> units)
    {
        for (PlacedObject object : units)
        {
            if (!(object instanceof BuildingCore) || object.IsDead())
            {
                continue;
            }
            Fraction owner = ((BuildingCore) object).getFraction();
            if (owner == null || owner == GameWorld.NEUTRAL_FRACTION)
            {
                continue;
            }
            livingFactions.add(owner);
            livingTeams.add(Team.KeyOf(owner));
        }
    }

    // Снимки зданий, исчезнувших из списка (превращённый лагерь), больше не нужны:
    // без чистки карта снимков растёт весь бой и держит мёртвые объекты.
    private void DropVanished()
    {
        for (Iterator<Map.Entry<PlacedObject, Snapshot>> it = snapshots.entrySet().iterator(); it.hasNext(); )
        {
            if (!seen.contains(it.next().getKey()))
            {
                it.remove();
            }
        }
    }

    private void Remember(PlacedObject object)
    {
        if (!(object instanceof BattleBuildingCommon))
        {
            return;
        }
        Snapshot snapshot = new Snapshot();
        snapshot.owner = OwnerOf(object);
        snapshot.alive = !object.IsDead();
        snapshots.put(object, snapshot);
    }

    private static Fraction OwnerOf(PlacedObject object)
    {
        return ((BattleBuildingCommon) object).getFraction();
    }

    private static String NameOf(PlacedObject object)
    {
        return ((BattleBuildingCommon) object).GetClassName();
    }

    private static int CenterX(PlacedObject object)
    {
        return object.getX() + object.getWidth() / 2;
    }

    private static int CenterY(PlacedObject object)
    {
        return object.getY() + object.getHeight() / 2;
    }

    // Гибель фракции привязывается к месту её последнего ядра: без координат клик по
    // строке выбывания некуда вести камеру.
    private static PlacedObject LastCoreOf(ArrayList<PlacedObject> units, Fraction gone)
    {
        PlacedObject found = null;
        for (PlacedObject object : units)
        {
            if (object instanceof BuildingCore && ((BuildingCore) object).getFraction() == gone)
            {
                found = object;
            }
        }
        return found;
    }

    // Итог боя: победитель или ничья. Приходит из мира, а не из диффа, — условие
    // победы считает проверка игры, и скан зданий мог бы никогда не увидеть момент,
    // когда оно выполнилось (последнее ядро гибнет в том же тике, что и бой кончается).
    public void Close(Fraction winner, float gameSeconds)
    {
        Add(new ChronicleEvent(ChronicleEvent.Kind.BATTLE_CLOSED, gameSeconds, null,
                winner, null, null, null, 0, 0));
    }

    // Единая точка вставки: потолок ленты должен действовать на все виды событий,
    // а не только на те, что пришли из диффа состояния.
    private void Add(ChronicleEvent event)
    {
        if (events.size() < MAX_EVENTS)
        {
            events.add(event);
        }
        else
        {
            suppressed++;
        }
    }

    // Лента от первого события к последнему: так её читают и панель, и экспорт.
    public ArrayList<ChronicleEvent> GetEvents()
    {
        return events;
    }

    // Сколько событий лента не вместила. Ноль означает, что лента полная, и экспорт
    // пишет это отдельным атрибутом: обрезанная летопись читается иначе.
    public int GetSuppressedCount()
    {
        return suppressed;
    }
}
