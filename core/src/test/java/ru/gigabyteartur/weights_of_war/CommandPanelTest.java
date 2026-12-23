package ru.gigabyteartur.weights_of_war;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.math.Rectangle;
import org.junit.jupiter.api.Test;
import ru.gigabyteartur.weights_of_war.buildings.BuildingGoldMine;
import ru.gigabyteartur.weights_of_war.testutil.TestUnit;
import ru.gigabyteartur.weights_of_war.units.BattleUnitCommon;
import ru.gigabyteartur.weights_of_war.world.WorldScenario;
import ru.gigabyteartur.weights_of_war.world.WorldScenarios;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Командная панель: кроме строки «Фракция» она показывает и имя команды (Team),
 * за которую фракция играет. Проверяется ровно тот текст, который панель рисует
 * (CommandPanel.FractionLine / CommandPanel.TeamLine / CommandPanel.FactionLabel /
 * CommandPanel.GoldLine);
 * сама отрисовка в тестах не поднимается — BitmapFont и SpriteBatch требуют GL-контекста.
 */
public class CommandPanelTest extends HeadlessGdxTest
{
    private static BattleUnitCommon UnitOf(String name, Color color, Team team)
    {
        BattleUnitCommon unit = new TestUnit(0, 0);
        unit.setFraction(new Fraction(name, color, team));
        return unit;
    }

    @Test
    public void networkButtonOnlyExistsForLivingUnitWithNetwork()
    {
        setScreenSize(1280, 720);
        CommandPanel panel = new CommandPanel();
        BattleUnitCommon unit = new TestUnit(0, 0);
        assertNull(panel.GetNeuroNetBounds(null));
        assertNull(panel.GetNeuroNetBounds(unit));
        assertNull(panel.GetNeuroNetBounds(new BuildingGoldMine(0, 0)));
        unit.setNeuroNet(BattleUnitCommon.CreateNeuroNetUnit());
        Rectangle button = panel.GetNeuroNetBounds(unit);
        assertNotNull(button);
        assertTrue(button.x >= 0 && button.x + button.width <= GameWorld.COMMAND_PANEL_WIDTH);
        assertTrue(button.y >= 0 && button.y + button.height <= 720);
        assertFalse(button.overlaps(panel.GetChronicleBounds()));
        unit.setHealth(0);
        assertNull(panel.GetNeuroNetBounds(unit));
    }

    // Фракция в команде: рядом со строкой «Фракция» появляется строка «Команда».
    @Test
    public void panelShowsFactionAndItsTeam()
    {
        BattleUnitCommon unit = UnitOf("Red", Color.RED, new Team("A"));

        assertEquals("Фракция: Red", CommandPanel.FractionLine(unit));
        assertEquals("Команда: A", CommandPanel.TeamLine(unit));
    }

    // Команда берётся у фракции, а не выдумывается панелью: у двух фракций одной
    // команды подпись одна и та же, у фракций разных команд — разная. Смена команды
    // видна панели сразу: подпись не закеширована.
    @Test
    public void teamLineUsesTheFactionsOwnTeam()
    {
        Team teamA = new Team("A");
        BattleUnitCommon red = UnitOf("Red", Color.RED, teamA);
        BattleUnitCommon blue = UnitOf("Blue", Color.BLUE, teamA);
        BattleUnitCommon cyan = UnitOf("Cyan", Color.CYAN, new Team("B"));

        assertEquals("Команда: A", CommandPanel.TeamLine(red));
        assertEquals("Команда: A", CommandPanel.TeamLine(blue));
        assertEquals("Команда: B", CommandPanel.TeamLine(cyan));

        cyan.getFraction().setTeam(teamA);
        assertEquals("Команда: A", CommandPanel.TeamLine(cyan));
    }

    // Фракция без команды играет сама за себя (Team.SameTeam). Панель говорит это
    // прямо: по пустому месту нельзя отличить «команды нет» от «панель молчит».
    @Test
    public void teamLineSaysWhenThereIsNoTeam()
    {
        assertEquals("Команда: нет", CommandPanel.TeamLine(UnitOf("Red", Color.RED, null)));
    }

    // Объект без фракции: прежний ответ по фракции — «Нет», команды взяться неоткуда.
    @Test
    public void teamLineHandlesObjectWithoutFraction()
    {
        BattleUnitCommon unit = new TestUnit(0, 0);
        unit.setFraction(null);

        assertEquals("Фракция: Нет", CommandPanel.FractionLine(unit));
        assertEquals("Команда: нет", CommandPanel.TeamLine(unit));
    }

    // Строка золота ядра называет и цену следующей волны: цена динамическая, и без
    // неё панель врёт лидеру, которому на волну нужно 2000, а не базовая тысяча.
    @Test
    public void goldLineShowsAccumulatedAndWaveCost()
    {
        assertEquals("1500 / 2000", CommandPanel.GoldLine(1500, 2000));
        assertEquals("500 / 500", CommandPanel.GoldLine(500, 500));
    }

    // Название команды стоит в скобках рядом с названием фракции: это та подпись,
    // которую панель рисует в заголовке карточки и в строке сводки по фракциям.
    @Test
    public void factionLabelPutsTeamNameInParentheses()
    {
        assertEquals("Red (A)", CommandPanel.FactionLabel(UnitOf("Red", Color.RED, new Team("A"))));
        assertEquals("Cyan (B)", CommandPanel.FactionLabel(UnitOf("Cyan", Color.CYAN, new Team("B"))));
    }

    // Команда, названная как фракция, в скобках не повторяется, а без команды скобок
    // нет вовсе — об отсутствии команды говорит отдельная строка «Команда: нет».
    @Test
    public void factionLabelSkipsRepeatedOrMissingTeam()
    {
        assertEquals("Green", CommandPanel.FactionLabel(UnitOf("Green", Color.FOREST, new Team("Green"))));
        assertEquals("Red", CommandPanel.FactionLabel(UnitOf("Red", Color.RED, null)));
    }

    // Нейтральное здание выделяется курсором, поэтому карточка обязана называть
    // владельца словом игрока, а не служебным именем фракции Neutral.
    @Test
    public void ownerLineSaysNeutralUntilCaptured()
    {
        BuildingGoldMine mine = new BuildingGoldMine(0, 0);
        mine.setFraction(GameWorld.NEUTRAL_FRACTION);
        assertEquals("нейтральное", CommandPanel.OwnerLine(mine));

        mine.Capture(new Fraction("Red", Color.RED, null));
        assertEquals("Red", CommandPanel.OwnerLine(mine));
    }

    // Остаток неуязвимости после захвата: без секундомера штурмующие юниты, которые
    // бьют по зданию без результата, выглядят зависшим приказом.
    @Test
    public void protectionLineNamesRemainingSeconds()
    {
        assertEquals("нет", CommandPanel.ProtectionLine(0f));
        assertEquals("12.4 c", CommandPanel.ProtectionLine(12.41f));
        assertEquals("1.5 мин", CommandPanel.ProtectionLine(90f));
    }

    // Нейтральная шахта золота не приносит (BuildingGoldMine.Update), и строка дохода
    // не должна обещать «+8 /сек» у здания без хозяина.
    @Test
    public void incomeLineDependsOnOwnership()
    {
        assertEquals("нет владельца", CommandPanel.IncomeLine(BuildingGoldMine.GOLD_PER_SECOND, false));
        assertEquals("+8 /сек", CommandPanel.IncomeLine(BuildingGoldMine.GOLD_PER_SECOND, true));
    }

    // Баллиста и колодец живут только у владельца: «спит» отличает неработающее
    // здание от работающего с пустой зоной поражения.
    @Test
    public void activationLineSaysWhetherTheBuildingWorks()
    {
        assertEquals("спит", CommandPanel.ActivationLine(false));
        assertEquals("работает", CommandPanel.ActivationLine(true));
    }

    // Лагерь превращается в ядро варваров: «0.0 c» осталось бы и в тот кадр, когда
    // превращение уже произошло, поэтому у нуля своя подпись.
    @Test
    public void transformLineAnnouncesImminentCore()
    {
        assertEquals("2.5 мин", CommandPanel.TransformLine(150f));
        assertEquals("0.0 c", CommandPanel.TransformLine(0.04f));
        assertEquals("превратится сейчас", CommandPanel.TransformLine(0f));
    }

    // Перезарядка пушки: ноль — выстрел уже в этом тике, и «0.0 c» скрыло бы наступивший
    // залп. Тот же смысл, что у превращения лагеря.
    @Test
    public void nextShotLineAnnouncesImminentVolley()
    {
        assertEquals("25.0 c", CommandPanel.NextShotLine(25f));
        assertEquals("1.5 мин", CommandPanel.NextShotLine(90f));
        assertEquals("выстрелит сейчас", CommandPanel.NextShotLine(0f));
    }

    // Темп в игровую секунду: целое значение пишется без дробного нуля, иначе «6.0 /сек»
    // выглядит заданнее, чем записано в константе.
    @Test
    public void perSecondKeepsOnlyMeaningfulDigits()
    {
        assertEquals("6 /сек", CommandPanel.PerSecond(6f));
        assertEquals("2.5 /сек", CommandPanel.PerSecond(2.5f));
    }

    // Палатка ускоряет реген на REGEN_BONUS_PER_TENT: карточка обязана называть ту же долю,
    // что стоит в константе здания, а не отдельный литерал «30», иначе ребаланс палатки
    // разойдётся с тем, что показывает панель.
    @Test
    public void regenBonusLineNamesTheTentShareAsPercent()
    {
        assertEquals("+30%", CommandPanel.RegenBonusLine());
    }

    // Мастерская даёт зданиям фиксированные HP в секунду, а не долю: строка карточки
    // обязана повторять BUILDING_REGEN_PER_WORKSHOP, а не литерал «+1», иначе ребаланс
    // мастерской разойдётся с панелью.
    @Test
    public void workshopRegenLineNamesTheWorkshopSharePerSecond()
    {
        assertEquals("+1 /сек", CommandPanel.WorkshopRegenLine());
    }

    // Каждая фракция боевой раскладки берётся из данных мира (WorldScenarios.Large), а не
    // из выдуманных тестом: имя фракции и имя её команды доходят до панели целиком.
    @Test
    public void panelShowsTeamOfEverySpecInTheRealLayout()
    {
        for (WorldScenario.CoreSpec spec : WorldScenarios.Large().getCores())
        {
            BattleUnitCommon unit = new TestUnit(0, 0);
            unit.setFraction(new Fraction(spec.getName(), spec.getColor(), new Team(spec.getTeamName())));

            assertEquals("Фракция: " + spec.getName(), CommandPanel.FractionLine(unit));
            assertEquals("Команда: " + spec.getTeamName(), CommandPanel.TeamLine(unit));
        }
    }

    // Кнопка летописи считает записи ленты: «Летопись» без числа — слепая кнопка,
    // по ней не понять, есть ли что читать. Число честно и нулевое: пустая лента
    // тоже ответ на вопрос «что уже случилось».
    @Test
    public void chronicleCaptionCountsChronicleRecords()
    {
        assertEquals("Летопись (0)", CommandPanel.ChronicleCaption(0));
        assertEquals("Летопись (7)", CommandPanel.ChronicleCaption(7));
    }

    // Ряды кнопок не наступают на соседние и не вылезают за панель: ряды растут вниз,
    // и пересечение прямоугольников — ровно та ошибка вёрстки, которую иначе видно
    // только глазами.
    @Test
    public void chronicleRowStaysInsidePanelBelowTheFirstOne()
    {
        setScreenSize(1280, 720);
        CommandPanel panel = new CommandPanel();
        Rectangle chronicle = panel.GetChronicleBounds();

        assertTrue(chronicle.x >= 0f && chronicle.x + chronicle.width <= GameWorld.COMMAND_PANEL_WIDTH,
                "кнопка внутри командной панели");
        assertFalse(chronicle.overlaps(panel.GetExitBounds()), "ряд не перекрыл «Выход»");
        assertFalse(chronicle.overlaps(panel.GetDebugBounds()), "ряд не перекрыл «Отладку»");
        assertTrue(chronicle.y < panel.GetDebugBounds().y, "второй ряд идёт под первым");
    }

    // «Пауза» встаёт в один ряд с «Летописью»: отдельный ряд стоил бы карточке
    // выбранного объекта 48 px, которых на 720p и так нет. Делить надо так, чтобы
    // ленте хватило места на четырёхзначный счётчик («Летопись (1024)» — 172 px
    // подписи плюс 16 px полей кнопки), а кнопке — на своё слово.
    @Test
    public void pauseButtonSharesTheChronicleRowInsidePanel()
    {
        setScreenSize(1280, 720);
        CommandPanel panel = new CommandPanel();
        Rectangle pause = panel.GetPauseBounds();
        Rectangle chronicle = panel.GetChronicleBounds();

        assertTrue(pause.x >= 0f && pause.x + pause.width <= GameWorld.COMMAND_PANEL_WIDTH,
                "кнопка внутри командной панели");
        assertFalse(pause.overlaps(panel.GetExitBounds()), "ряд не перекрыл «Выход»");
        assertFalse(pause.overlaps(panel.GetDebugBounds()), "ряд не перекрыл «Отладку»");
        assertFalse(pause.overlaps(chronicle), "пауза не наступила на летопись");
        assertEquals(pause.y, chronicle.y, 0.001f, "пауза и летопись стоят в одном ряду");
        assertTrue(pause.x < chronicle.x, "пауза слева от летописи");
        assertTrue(chronicle.width >= 188f, "ленте хватает места на счётчик, было " + chronicle.width);
        assertTrue(pause.width >= 77f, "кнопке хватает места под «Пауза», было " + pause.width);
    }
}
