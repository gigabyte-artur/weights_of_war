package ru.gigabyteartur.weights_of_war.world;

import com.badlogic.gdx.graphics.Color;
import ru.gigabyteartur.weights_of_war.buildings.BuildingCore;
import ru.gigabyteartur.weights_of_war.training.TrainingProfile;
import java.util.Arrays;
import java.util.List;

public final class WorldScenarios
{
    private WorldScenarios() {}

    public static WorldScenario Duel()
    {
        return new WorldScenario("duel", "Дуэль", Arrays.asList(
                new WorldScenario.CoreSpec("Red", "Red", Color.RED, 0.475f, 0.5f),
                new WorldScenario.CoreSpec("Cyan", "Cyan", Color.CYAN, 0.525f, 0.5f)),
                WorldRules.Standard().WithTowers(false).WithBarbarians(false)
                        .WithNeutralCounts(0, 0, 0, 0, 0, 0, 0), null, false, 0f);
    }

    // Дуэль на уменьшенной карте: ядра в противоположных углах, башни фракций на месте,
    // варваров и нейтральных строений нет. Золотых шахт здесь тоже нет, поэтому задан
    // пассивный доход 100 золота в минуту: если юниты не успевают подраться, экономика
    // не встанет и волны продолжат выходить.
    public static WorldScenario DuelCorners()
    {
        return new WorldScenario("duel-corners", "Дуэль в углах", Arrays.asList(
                new WorldScenario.CoreSpec("Red", "Red", Color.RED, 0f, 0f),
                new WorldScenario.CoreSpec("Cyan", "Cyan", Color.CYAN, 1f, 1f)),
                WorldRules.Standard().WithBarbarians(false).WithNeutralCounts(0, 0, 0, 0, 0, 0, 0)
                        .WithGoldIncome(100f / 60f),
                null, false, 0f).WithMapSize(4000, 4000);
    }

    public static WorldScenario Small()
    {
        return new WorldScenario("small", "Небольшой мир", TeamCores().subList(0, 4),
                WorldRules.Standard(), null, true, 0f).UseStandardSaves();
    }

    public static WorldScenario Large()
    {
        return new WorldScenario("large", "Большой мир", TeamCores(), WorldRules.Standard(), null, true, 0f).UseStandardSaves();
    }

    public static WorldScenario WithBarbarians(WorldScenario base)
    {
        return new WorldScenario(base.getId() + "-barbarians", base.getName() + " с варварами",
                base.getCores(), base.getRules().WithBarbarians(true), base.getTraining(),
                base.isRandomCores(), base.getTimeLimitSeconds());
    }

    public static WorldScenario RetreatExperiment()
    {
        WorldScenario duel = Duel();
        // Реген 5 HP/сек вместо 1: у раненого юнита (<20 HP) смерть под ударом
        // наступает за ~2.5 с, а путь к боеспособности при регене 1 занимает ~60 с —
        // отход невыполним физически. При регене 5 долечивание (~12 с) короче волны
        // и короче пути к одному убийству: «оторвался → долечился → вернулся»
        // перестаёт быть проигрышем и должно начать отбираться.
        //
        // Штраф за смерть 0.5: без него «драться до конца» строго выгодно — мёртвый
        // убийца унаследовал бы весь свой фит в пул чемпионов, а отступивший терял
        // бы будущие убийства. Половинный дисконт делает цену смерти реальной:
        // выживший, продолживший убивать, обгоняет погибшего с тем же накопленным
        // фитом. Чистый отбор — данные юнита и команды сети не меняются.
        //
        // Приказы не сгорают от угрозы: в плотном бою OrderTracker сжигал приказ
        // «отойти/к ядру» при первом же ударе и при враге в радиусе атаки — решение
        // сети физически не успевало исполниться (75–84% hold у критической корзины).
        // Здесь приказ живёт 5–10 секунд независимо от боя; решение по-прежнему
        // принимает только сеть — механика лишь перестаёт отменять её выбор.
        //
        // Режим 10 — цена раненого «держать бой» и выполнимость побега:
        // реген ÷3 под атакой (5→1.67 HP/с): чистый урон в плотном бою 6.3 HP/с вместо 3 —
        // критическое состояние за ~3 с становится смертным приговором, а дезэнгейдж
        // (сигнал «под атакой» затухает) возвращает полный реген;
        // скорость раненого <20% HP ×1.5: побег впервые реально рвёт контакт с тем
        // же по скорости преследователем — «отход → долечился → вернулся»
        // становится физически выполнимой стратегией. Ни одно правило не даёт сети
        // новых данных и не подменяет её решения — это правила боя.
        return new WorldScenario("retreat", "Стенд отступления", duel.getCores(),
                duel.getRules().WithCoreHealth(20000)
                        .WithWaveCounts(BuildingCore.SWORDMEN_COUNT, 0, 0, 0, 0)
                        .WithEconomy(BuildingCore.START_GOLD, 10f, BuildingCore.PRODUCTION_COOLDOWN)
                        .WithHealthRegen(5f)
                        .WithOrderInterrupts(false)
                        .WithAttackedRegenDivisor(3f)
                        .WithWoundedSpeed(1.5f),
                TrainingProfile.KillsOnly().WithDeathPenalty(0.5f), false, 20000f);
    }

    public static WorldScenario Legacy()
    {
        return new WorldScenario("legacy", "Четыре фракции без команд", Arrays.asList(
                new WorldScenario.CoreSpec("Red", null, Color.RED, 1f, 1f),
                new WorldScenario.CoreSpec("Blue", null, Color.BLUE, 0f, 0f),
                new WorldScenario.CoreSpec("Yellow", null, Color.YELLOW, 1f, 0f),
                new WorldScenario.CoreSpec("Green", null, Color.FOREST, 0f, 1f)),
                WorldRules.Standard(), null, false, 0f).UseStandardSaves();
    }

    // Все миры в порядке показа окном выбора: duel первым, дефолт по таймеру — small.
    public static List<WorldScenario> All()
    {
        return Arrays.asList(Duel(), DuelCorners(), Small(), Large(), WithBarbarians(Small()), RetreatExperiment(), Legacy());
    }

    public static WorldScenario Find(String id)
    {
        switch (id)
        {
            case "duel": return Duel();
            case "duel-corners": return DuelCorners();
            case "small": return Small();
            case "large": return Large();
            case "barbarians": return WithBarbarians(Small());
            case "retreat": return RetreatExperiment();
            case "legacy": return Legacy();
            default: throw new IllegalArgumentException("Unknown scenario: " + id
                    + ". Available: duel, duel-corners, small, large, barbarians, retreat, legacy");
        }
    }

    private static List<WorldScenario.CoreSpec> TeamCores()
    {
        return Arrays.asList(
                new WorldScenario.CoreSpec("Red", "Red", Color.RED, 0f, 0f),
                new WorldScenario.CoreSpec("Cyan", "Cyan", Color.CYAN, 0.5f, 0f),
                new WorldScenario.CoreSpec("Blue", "Blue", Color.BLUE, 1f, 0f),
                new WorldScenario.CoreSpec("Orange", "Orange", Color.ORANGE, 0.25f, 0.33f),
                new WorldScenario.CoreSpec("Purple", "Purple", Color.PURPLE, 0.75f, 0.33f),
                new WorldScenario.CoreSpec("Green", "Green", Color.FOREST, 0.25f, 0.66f),
                new WorldScenario.CoreSpec("Gray", "Gray", Color.GRAY, 0.75f, 0.66f),
                new WorldScenario.CoreSpec("Yellow", "Yellow", Color.YELLOW, 0f, 1f),
                new WorldScenario.CoreSpec("White", "White", Color.WHITE, 0.5f, 1f),
                new WorldScenario.CoreSpec("Magenta", "Magenta", Color.MAGENTA, 1f, 1f));
    }
}
