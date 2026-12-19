package ru.gigabyteartur.weights_of_war.chronicle;

import org.w3c.dom.Document;
import org.w3c.dom.Element;

import ru.gigabyteartur.weights_of_war.Fraction;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import java.io.File;
import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Date;

// Экспорт летописи на диск: XML-таблица событий в ~/.WeightsOfWar/chronicles.
//
// Файл пишет и GUI-партия, и headless-гонка: разбор обучения идёт по летописям,
// а в памяти они живут только до конца процесса. Время события пишется целыми
// секундами — событий на тик не бывает, а дробная часть только шумит в колонке.
public final class ChronicleWriter
{
    // Сколько летописей оставлять. Батч на сотни партий иначе складывает файлы,
    // которые никто не открывал после первого разбора.
    public final static int KEEP_COUNT = 100;

    // Версия формата файла: по ней понимают, какие колонки в ней лежат, если таблица
    // когда-нибудь изменится.
    public final static String FORMAT_VERSION = "1";

    // Каталог летописей, подменённый тестом (null — обычный ~/.WeightsOfWar/chronicles).
    private static String directoryOverride = null;

    private ChronicleWriter()
    {
    }

    // Подменяет каталог летописей: тесты не должны писать в прогресс игрока.
    static void SetDirectoryForTests(String path)
    {
        directoryOverride = path;
    }

    private static String Directory()
    {
        if (directoryOverride != null)
        {
            return directoryOverride;
        }
        return System.getProperty("user.home") + File.separator + ".WeightsOfWar"
                + File.separator + "chronicles";
    }

    // Записывает летопись и возвращает полный путь файла, либо null, если файл не
    // получился. Исключение не выпускается наружу никогда: летопись — отчёт, и
    // отказ диска не имеет права превращаться в вылет посреди партии.
    public static String Write(BattleChronicle chronicle, int gameNumber)
    {
        try
        {
            File dir = new File(Directory());
            if (!dir.exists() && !dir.mkdirs())
            {
                System.out.println("Chronicle: directory unavailable " + dir.getAbsolutePath());
                return null;
            }
            String stamp = new SimpleDateFormat("yyyy-MM-dd_HH-mm-ss").format(new Date());
            File file = new File(dir, stamp + "_game-" + gameNumber + ".xml");
            Transformer transformer = TransformerFactory.newInstance().newTransformer();
            transformer.setOutputProperty(OutputKeys.ENCODING, "UTF-8");
            transformer.setOutputProperty(OutputKeys.INDENT, "yes");
            transformer.transform(new DOMSource(Build(chronicle)), new StreamResult(file));
            Cleanup();
            return file.getAbsolutePath();
        }
        catch (Exception e)
        {
            System.out.println("Chronicle: export failed: " + e);
            return null;
        }
    }

    // Удаляет старые файлы, оставляя KEEP_COUNT самых свежих.
    public static void Cleanup()
    {
        File dir = new File(Directory());
        if (!dir.isDirectory())
        {
            return;
        }
        File[] files = dir.listFiles();
        if (files == null || files.length <= KEEP_COUNT)
        {
            return;
        }
        Arrays.sort(files, new Comparator<File>()
        {
            @Override
            public int compare(File first, File second)
            {
                return Long.compare(first.lastModified(), second.lastModified());
            }
        });
        for (int i = 0; i < files.length - KEEP_COUNT; i++)
        {
            files[i].delete();
        }
    }

    // Таблица событий: у строки те же колонки, что у записи летописи. Человекочитаемая
    // формулировка в файл не идёт — она выводится из этих колонок и нужна только экрану.
    private static Document Build(BattleChronicle chronicle) throws Exception
    {
        DocumentBuilder builder = DocumentBuilderFactory.newInstance().newDocumentBuilder();
        Document document = builder.newDocument();
        Element root = document.createElement("chronicle");
        root.setAttribute("version", FORMAT_VERSION);
        root.setAttribute("suppressed", String.valueOf(chronicle.GetSuppressedCount()));
        document.appendChild(root);

        for (ChronicleEvent event : chronicle.GetEvents())
        {
            Element node = document.createElement("event");
            node.setAttribute("kind", event.GetKind().name());
            node.setAttribute("t", String.valueOf((int) event.GetGameSeconds()));
            Set(document, node, "building", event.GetBuildingName());
            Set(document, node, "actor", Name(event.GetActor()));
            Set(document, node, "victim", Name(event.GetVictim()));
            Set(document, node, "attacker", event.GetAttackerClass());
            Set(document, node, "team", event.GetTeamName());
            node.setAttribute("x", String.valueOf(event.GetX()));
            node.setAttribute("y", String.valueOf(event.GetY()));
            root.appendChild(node);
        }
        return document;
    }

    private static void Set(Document document, Element parent, String name, String value)
    {
        if (value != null)
        {
            parent.setAttribute(name, value);
        }
    }

    private static String Name(Fraction fraction)
    {
        return fraction == null ? null : fraction.getName();
    }
}
