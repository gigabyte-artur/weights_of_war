package ru.gigabyteartur.weights_of_war.chronicle;

import ru.gigabyteartur.weights_of_war.Fraction;

// Одна запись летописи боя: переход, который меняет карту сил. Запись неизменяема —
// летопись это история, а не текущее состояние, и задним числом переписывать её нельзя.
public final class ChronicleEvent
{
    // Виды событий. Захват и переподчинение разделены намеренно: первую точку берёт
    // тот, кто вообще начал её держать, а вторая означает, что удерживать не дали.
    public enum Kind
    {
        BATTLE_OPENED,
        BUILDING_CAPTURED,
        BUILDING_SEIZED,
        BUILDING_DESTROYED,
        TOWER_REBUILT,
        CAMP_SPAWNED,
        CAMP_BECAME_CORE,
        FACTION_RISEN,
        FACTION_ELIMINATED,
        TEAM_ELIMINATED,
        BATTLE_CLOSED
    }

    private final Kind kind;                    // что случилось.
    private final float gameSeconds;            // игровое время события, сек.
    private final String buildingName;          // название здания по его классу, null — не здание.
    private final Fraction actor;               // кто совершил: захватчик, виновник, новая сторона.
    private final Fraction victim;              // кого лишили: прежний владелец, выбывшая фракция.
    private final String attackerClass;         // класс виновника («Лучник»), null — не удар.
    private final String teamName;              // имя выбывшей команды, null — команда не при чём.
    private final int x;                        // центр события по X, мировые единицы.
    private final int y;                        // центр события по Y, мировые единицы.

    ChronicleEvent(Kind kind, float gameSeconds, String buildingName, Fraction actor,
                   Fraction victim, String attackerClass, String teamName, int x, int y)
    {
        this.kind = kind;
        this.gameSeconds = gameSeconds;
        this.buildingName = buildingName;
        this.actor = actor;
        this.victim = victim;
        this.attackerClass = attackerClass;
        this.teamName = teamName;
        this.x = x;
        this.y = y;
    }

    public Kind GetKind()
    {
        return kind;
    }

    public float GetGameSeconds()
    {
        return gameSeconds;
    }

    public String GetBuildingName()
    {
        return buildingName;
    }

    public Fraction GetActor()
    {
        return actor;
    }

    public Fraction GetVictim()
    {
        return victim;
    }

    public String GetAttackerClass()
    {
        return attackerClass;
    }

    public String GetTeamName()
    {
        return teamName;
    }

    public int GetX()
    {
        return x;
    }

    public int GetY()
    {
        return y;
    }

    // Фракция, цветом которой рисуется строка: действующее лицо, а если его нет —
    // тот, кого лишили. У выбывания команды своего цвета нет, и строка остаётся серой.
    public Fraction GetTintFraction()
    {
        return actor != null ? actor : victim;
    }

    // Строка события для человека: сначала объект, потом что с ним случилось. Форма
    // «объект: существительное» держится на любых названиях зданий — причастие
    // («разрушена» / «разрушен») для трети из них было бы ошибкой в роде.
    public String Describe()
    {
        switch (kind)
        {
            case BATTLE_OPENED:
                return "Бой начался";
            case BATTLE_CLOSED:
                return actor == null ? "Бой окончен. Ничья" : "Бой окончен. Победа: " + actor.getName();
            case BUILDING_CAPTURED:
                return buildingName + ": захват";
            case BUILDING_SEIZED:
                return buildingName + ": отбит у " + SideName(victim);
            case BUILDING_DESTROYED:
                return buildingName + ": разрушено"
                        + (attackerClass == null ? "" : " (" + attackerClass + ")");
            case TOWER_REBUILT:
                return buildingName + ": возрождение";
            case CAMP_SPAWNED:
                return buildingName + ": появление";
            case CAMP_BECAME_CORE:
                return buildingName + ": стал ядром";
            case FACTION_RISEN:
                return SideName(actor) + ": появилась";
            case FACTION_ELIMINATED:
                return SideName(victim) + ": выбыла";
            case TEAM_ELIMINATED:
                return "Команда " + teamName + ": выбыла";
            default:
                return kind.name();
        }
    }

    // Игровое время в виде «мм:сс», а с часа — «ч:мм:сс». Минутный формат без часов
    // врёт о длине боя ровно там, где бой стал долгим и его идут читать.
    public static String FormatTime(float gameSeconds)
    {
        int total = (int) gameSeconds;
        int hours = total / 3600;
        int minutes = (total % 3600) / 60;
        int seconds = total % 60;
        if (hours > 0)
        {
            return String.format("%d:%02d:%02d", hours, minutes, seconds);
        }
        return String.format("%02d:%02d", minutes, seconds);
    }

    private static String SideName(Fraction fraction)
    {
        return fraction == null ? "неизвестно" : fraction.getName();
    }
}
