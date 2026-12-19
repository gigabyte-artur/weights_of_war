package ru.gigabyteartur.weights_of_war.chronicle;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;
import ru.gigabyteartur.weights_of_war.Fraction;
import ru.gigabyteartur.weights_of_war.GameWorld;
import ru.gigabyteartur.weights_of_war.HeadlessGdxTest;
import ru.gigabyteartur.weights_of_war.PlacedObject;
import ru.gigabyteartur.weights_of_war.buildings.BuildingGoldMine;
import ru.gigabyteartur.weights_of_war.buildings.BuildingTower;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Летопись уходит на диск таблицей событий: разбор боя делают скрипты headless-гонок,
 * и им нужен файл со структурой, а не пересказ строками интерфейса.
 */
public class ChronicleExportTest extends HeadlessGdxTest
{
    private final Fraction red = new Fraction("Red", null);
    private final Fraction blue = new Fraction("Blue", null);
    private File chroniclesDir;

    @BeforeEach
    public void useTempChroniclesDirectory() throws Exception
    {
        chroniclesDir = Files.createTempDirectory("wow-chronicles-test").toFile();
        ChronicleWriter.SetDirectoryForTests(chroniclesDir.getAbsolutePath());
    }

    @AfterEach
    public void restoreChroniclesDirectory()
    {
        // Обратный путь — не null, а общий тестовый каталог: null вернул бы запись
        // в домашний каталог пользователя для всех классов, идущих следом.
        ChronicleWriter.SetDirectoryForTests(GetChroniclesDirForTests());
        DeleteRecursively(chroniclesDir);
        chroniclesDir.delete();
    }

    // Файл читается как таблица: вид, время, здание и стороны у каждого события — свои
    // атрибуты. Строка описания в файл не идёт: её назначение — глаза игрока, а разбор
    // делает запрос по колонке.
    @Test
    public void exportWritesEveryEventWithItsOwnColumns() throws Exception
    {
        BuildingGoldMine mine = new BuildingGoldMine(0, 0);
        mine.setFraction(GameWorld.NEUTRAL_FRACTION);
        BuildingTower tower = new BuildingTower(500, 500);
        tower.setFraction(blue);
        ArrayList<PlacedObject> units = new ArrayList<PlacedObject>();
        units.add(mine);
        units.add(tower);
        BattleChronicle chronicle = new BattleChronicle();
        chronicle.Scan(units, 0f);
        mine.Capture(red);
        chronicle.Scan(units, 40f);
        tower.RecordAttacker(red, "Лучник");
        tower.setHealth(0);
        chronicle.Scan(units, 130f);

        String path = ChronicleWriter.Write(chronicle, 7);

        assertNotNull(path, "файл создан");
        assertTrue(new File(path).exists());
        Document document = Parse(path);
        Element root = document.getDocumentElement();
        assertEquals("chronicle", root.getTagName());
        assertEquals("1", root.getAttribute("version"));
        NodeList events = document.getElementsByTagName("event");
        assertEquals(chronicle.GetEvents().size(), events.getLength(), "каждое событие в файле");
        Element capture = (Element) events.item(1);
        assertEquals("BUILDING_CAPTURED", capture.getAttribute("kind"));
        assertEquals("Золотая шахта", capture.getAttribute("building"));
        assertEquals("Red", capture.getAttribute("actor"));
        assertEquals("40", capture.getAttribute("t"));
        Element destroyed = (Element) events.item(2);
        assertEquals("BUILDING_DESTROYED", destroyed.getAttribute("kind"));
        assertEquals("Blue", destroyed.getAttribute("victim"));
        assertEquals("Лучник", destroyed.getAttribute("attacker"));
    }

    // Имя файла содержит метку времени и номер партии: в батче гонки идут одна за
    // другой в пределах секунды, и без номера следующая партия затёрла бы летопись
    // предыдущей.
    @Test
    public void exportNamesFileByTimeAndGameNumber()
    {
        BattleChronicle chronicle = new BattleChronicle();
        chronicle.Scan(new ArrayList<PlacedObject>(), 0f);

        String path = ChronicleWriter.Write(chronicle, 3);

        assertNotNull(path);
        assertTrue(new File(path).getName().matches("\\d{4}-\\d{2}-\\d{2}_\\d{2}-\\d{2}-\\d{2}_game-3\\.xml"),
                "имя файла: дата_время_game-N.xml, было: " + new File(path).getName());
    }

    // Обрезанная лента помечена в файле: без счётчика разобранный бой выглядел бы
    // боем без событий в конце, а не боем с потерянным хвостом.
    @Test
    public void exportCarriesSuppressedEventCount() throws Exception
    {
        BuildingGoldMine mine = new BuildingGoldMine(0, 0);
        mine.setFraction(GameWorld.NEUTRAL_FRACTION);
        ArrayList<PlacedObject> units = new ArrayList<PlacedObject>();
        units.add(mine);
        BattleChronicle chronicle = new BattleChronicle();
        chronicle.Scan(units, 0f);
        for (int step = 0; step < BattleChronicle.MAX_EVENTS + 5; step++)
        {
            mine.Capture(step % 2 == 0 ? red : blue);
            chronicle.Scan(units, step);
        }
        assertTrue(chronicle.GetSuppressedCount() > 0);

        String path = ChronicleWriter.Write(chronicle, 1);

        Document document = Parse(path);
        assertEquals(String.valueOf(chronicle.GetSuppressedCount()),
                document.getDocumentElement().getAttribute("suppressed"));
    }

    // Старые летописи удаляются: батч на сотни игр иначе оставит гигабайты файлов,
    // которые никто не открывал после первого разбора.
    @Test
    public void cleanupKeepsNewestChroniclesOnly() throws Exception
    {
        for (int i = 0; i < ChronicleWriter.KEEP_COUNT + 5; i++)
        {
            File file = new File(chroniclesDir, "old_" + i + ".xml");
            assertTrue(file.createNewFile());
            file.setLastModified(System.currentTimeMillis() - (ChronicleWriter.KEEP_COUNT + 5 - i) * 1000L);
        }

        ChronicleWriter.Cleanup();

        File[] left = chroniclesDir.listFiles();
        assertNotNull(left);
        assertEquals(ChronicleWriter.KEEP_COUNT, left.length, "остались самые свежие");
        assertFalse(new File(chroniclesDir, "old_0.xml").exists(), "самый старый удалён");
        assertTrue(new File(chroniclesDir, "old_" + (ChronicleWriter.KEEP_COUNT + 4) + ".xml").exists());
    }

    // Запись не должна ронять бой: летопись — отчёт, а не часть правил, и отказ диска
    // не имеет права превращаться в вылет посреди партии.
    @Test
    public void unwritableDirectoryReturnsNullInsteadOfThrowing() throws Exception
    {
        File blocker = new File(chroniclesDir, "blocker");
        assertTrue(blocker.createNewFile());
        ChronicleWriter.SetDirectoryForTests(new File(blocker, "nested").getAbsolutePath());
        BattleChronicle chronicle = new BattleChronicle();
        chronicle.Scan(new ArrayList<PlacedObject>(), 0f);

        assertNull(ChronicleWriter.Write(chronicle, 1));
    }

    private static Document Parse(String path) throws Exception
    {
        DocumentBuilder builder = DocumentBuilderFactory.newInstance().newDocumentBuilder();
        return builder.parse(new File(path));
    }

    private static void DeleteRecursively(File file)
    {
        File[] children = file.listFiles();
        if (children != null)
        {
            for (File child : children)
            {
                DeleteRecursively(child);
            }
        }
    }
}
