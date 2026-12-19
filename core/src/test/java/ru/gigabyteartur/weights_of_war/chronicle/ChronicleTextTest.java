package ru.gigabyteartur.weights_of_war.chronicle;

import org.junit.jupiter.api.Test;
import ru.gigabyteartur.weights_of_war.Fraction;
import ru.gigabyteartur.weights_of_war.HeadlessGdxTest;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Строка летописи читается человеком: время в минутах и секундах, дальше — что
 * случилось с чем. Форма «объект: что» выбрана намеренно: названия зданий разного
 * рода, и причастие («разрушена», «разрушен») для части из них было бы ошибкой.
 */
public class ChronicleTextTest extends HeadlessGdxTest
{
    private final Fraction red = new Fraction("Red", null);
    private final Fraction yellow = new Fraction("Yellow", null);

    private static ChronicleEvent Event(ChronicleEvent.Kind kind, float seconds, String building,
                                        Fraction actor, Fraction victim, String attackerClass, String team)
    {
        return new ChronicleEvent(kind, seconds, building, actor, victim, attackerClass, team, 0, 0);
    }

    // До часа — минуты и секунды: бой редко длится дольше, и лишняя цифра в колонке
    // времени только мешает сравнить события по скорости.
    @Test
    public void timeUnderAnHourReadsAsMinutesAndSeconds()
    {
        assertEquals("00:00", ChronicleEvent.FormatTime(0f));
        assertEquals("01:24", ChronicleEvent.FormatTime(84f));
        assertEquals("59:59", ChronicleEvent.FormatTime(3599f));
    }

    // Час и больше — часы выходят вперёд: «61:00» читается как минуты и врёт о том,
    // сколько длился бой.
    @Test
    public void timeFromAnHourReadsWithHours()
    {
        assertEquals("1:00:00", ChronicleEvent.FormatTime(3600f));
        assertEquals("2:02:05", ChronicleEvent.FormatTime(7325f));
    }

    // Захват: название здания и слово «захват» — всего, что нужно строке, потому что
    // кто захватил, уже сказано цветом строки.
    @Test
    public void captureLineReadsBuildingThenEvent()
    {
        ChronicleEvent event = Event(ChronicleEvent.Kind.BUILDING_CAPTURED, 84f, "Золотая шахта",
                red, null, null, null);

        assertEquals("Золотая шахта: захват", event.Describe());
    }

    // Перехват называет прежнего владельца: без него непонятно, у кого отняли точку,
    // а это главный вопрос при разборе борьбы за шахту.
    @Test
    public void seizedLineNamesPreviousOwner()
    {
        ChronicleEvent event = Event(ChronicleEvent.Kind.BUILDING_SEIZED, 12f, "Аванпост",
                red, yellow, null, null);

        assertEquals("Аванпост: отбит у Yellow", event.Describe());
    }

    // Класс виновника — в скобках: «чем снесли башню» отличает баллисту от толпы
    // лучников, а без него строка ничего не говорит о тактике.
    @Test
    public void destructionLineNamesAttackerClassWhenKnown()
    {
        ChronicleEvent withClass = Event(ChronicleEvent.Kind.BUILDING_DESTROYED, 187f,
                "Сторожевая башня", red, yellow, "Лучник", null);
        ChronicleEvent withoutClass = Event(ChronicleEvent.Kind.BUILDING_DESTROYED, 187f,
                "Сторожевая башня", red, yellow, null, null);

        assertEquals("Сторожевая башня: разрушено (Лучник)", withClass.Describe());
        assertEquals("Сторожевая башня: разрушено", withoutClass.Describe());
    }

    // Выбывание фракции и команды читаются по имени стороны: это итоги боя, и их
    // сравнивают глазами со списком участников.
    @Test
    public void eliminationLinesNameTheSide()
    {
        assertEquals("Yellow: выбыла",
                Event(ChronicleEvent.Kind.FACTION_ELIMINATED, 571f, null, null, yellow, null, null).Describe());
        assertEquals("Команда A: выбыла",
                Event(ChronicleEvent.Kind.TEAM_ELIMINATED, 575f, null, null, null, null, "A").Describe());
        assertEquals("Yellow: появилась",
                Event(ChronicleEvent.Kind.FACTION_RISEN, 475f, null, yellow, null, null, null).Describe());
    }

    // Крайние строки ленты: начало и конец боя. У конца может не быть победителя
    // (бой прерван по лимиту поколений), и тогда в строке стоит ничья, а не
    // вымышленное имя.
    @Test
    public void openingAndClosingLinesHaveNoBuilding()
    {
        assertEquals("Бой начался", Event(ChronicleEvent.Kind.BATTLE_OPENED, 0f, null, null, null, null, null).Describe());
        assertEquals("Бой окончен. Ничья", Event(ChronicleEvent.Kind.BATTLE_CLOSED, 900f, null, null, null, null, null).Describe());
        assertEquals("Бой окончен. Победа: Red", Event(ChronicleEvent.Kind.BATTLE_CLOSED, 900f, null, red, null, null, null).Describe());
    }
}
