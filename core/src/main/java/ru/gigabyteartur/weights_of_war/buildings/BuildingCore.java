package ru.gigabyteartur.weights_of_war.buildings;

import java.util.ArrayList;
import java.util.Random;

import com.badlogic.gdx.Gdx;
import ru.gigabyteartur.weights_of_war.GameWorld;
import ru.gigabyteartur.weights_of_war.TextureCache;
import ru.gigabyteartur.weights_of_war.brains.ScriptedBrain;
import ru.gigabyteartur.weights_of_war.brains.UnitBrain;
import ru.gigabyteartur.weights_of_war.commands.CommandThink;
import ru.gigabyteartur.weights_of_war.evo.Evolution;
import ru.gigabyteartur.weights_of_war.neuro_net.NeuroNet;
import ru.gigabyteartur.weights_of_war.units.BattleUnitCommon;
import ru.gigabyteartur.weights_of_war.units.UnitArcher;
import ru.gigabyteartur.weights_of_war.units.UnitPriest;
import ru.gigabyteartur.weights_of_war.units.UnitScout;
import ru.gigabyteartur.weights_of_war.units.UnitShieldman;
import ru.gigabyteartur.weights_of_war.units.UnitSwordman;

// Ядро фракции: производит юнитов.
public class BuildingCore extends BattleBuildingCommon
{
    public final static int DEFAULT_WIDTH = 100;         // Ширина ядра по умолчанию.
    public final static int DEFAULT_HEIGHT = 100;        // Высота ядра по умолчанию.
    public final static int DEFAULT_MAX_HEALTH = 1000;   // Максимальное здоровье ядра.
    public final static int DEFAULT_SIGHT_RANGE = 400;   // Радиус обзора ядра, px.
    public final static float PRODUCTION_INTERVAL = 60f; // Временная база регена маны жреца (см. UnitPriest.MANA_REGEN_PER_SECOND); на производство волн больше не влияет.
    public final static int SWORDMEN_COUNT = 10;          // Мечников за один раз.
    public final static int ARCHERS_COUNT = 10;           // Лучников за один раз.
    public final static int SHIELDMEN_COUNT = 10;         // Щитовиков за один раз.
    public final static int PRIESTS_COUNT = 10;           // Жрецов за один раз.
    public final static int SCOUTS_COUNT = 10;            // Разведчиков за один раз.
    public final static int SPAWN_RADIUS = 400;           // Радиус случайного спавна юнитов от ядра, px.
    public final static int CENTER_SPAWN_RADIUS = 500;    // Радиус спавна юнитов от центра карты, px.
    public final static double CENTER_SPAWN_RATE = 0.0;   // Доля юнитов, спавнящихся в центре карты.
    public final static double ENEMY_GENE_TRANSFER_RATE = 0.03; // Вероятность переноса генов лучшего врага в следующее поколение.
    public final static double TOWER_DESTROYED_SKIP_RATE = 0.3;  // Вероятность пропуска генерации юнитов при разрушенной башне.
    public final static int LIMIT_BEST_UNITS = 5;                // Лимит лучших юнитов в пуле.
    public final static int START_GOLD = 1500;               // Стартовое золото ядра.
    public final static int WAVE_COST = 1000;                // Базовое золото за произведённую волну; фактическую цену задают ступени ниже.
    // Балансные ступени цены волны по численности юнитов фракции — см. GameWorld.GetWaveCost.
    // Разрыв цен держим небольшим: при −50% к базе отстающий выкатывал волну вдвое
    // дешевле лидерской, и численности фракций расходились сильнее, чем до патча.
    public final static int WAVE_COST_DISCOUNT_LAST = WAVE_COST * 8 / 10;      // −20% самой малочисленной фракции.
    public final static int WAVE_COST_DISCOUNT_SECOND_LAST = WAVE_COST * 90 / 100; // −10% второй с конца.
    public final static int WAVE_COST_PENALTY_SECOND_TOP = WAVE_COST * 5 / 4;    // +25% второй сверху.
    public final static int WAVE_COST_PENALTY_TOP = WAVE_COST * 3 / 2;           // +50% самой многочисленной фракции.
    public final static float PRODUCTION_COOLDOWN = 10f;     // Минимальный интервал между волнами одного ядра, сек.
    public final static int GOLD_REWARD_UNIT = 30;           // Золото ядру за уничтожение вражеского юнита.
    public final static int GOLD_REWARD_TOWER = 1000;        // Золото ядру за разрушение вражеской башни.
    public final static int GOLD_REWARD_CORE = 3000;         // Золото ядру за разрушение вражеского ядра.
    public final static float GOLD_INCOME_PER_MINUTE = 100f; // Пассивный доход ядра в минуту во всех мирах: подстраховка, чтобы экономика не вставала, когда юниты не успевают подраться и золото с убийств не приходит.

    private int gold = START_GOLD;                       // Текущее золото ядра.
    private float incomeRemainder = 0f;
    private float productionCooldown = 0f;               // Отсчёт до следующей возможной волны, сек.
    private int GenerationNumber = 0;                    // Номер генерации.
    private ArrayList<NeuroNet> NetSwordmen = new ArrayList<>();    // Пул лучших нейросетей мечников (до трёх чемпионов).
    private ArrayList<NeuroNet> NetArchers = new ArrayList<>();     // Пул лучших нейросетей лучников.
    private ArrayList<NeuroNet> NetShieldmen = new ArrayList<>();   // Пул лучших нейросетей щитовиков.
    private ArrayList<NeuroNet> NetPriests = new ArrayList<>();     // Пул лучших нейросетей жрецов.
    private ArrayList<NeuroNet> NetScouts = new ArrayList<>();      // Пул лучших нейросетей разведчиков.
    private ArrayList<Integer> NetSwordmenFits = new ArrayList<>(); // Фиты чемпионов мечников (по убыванию).
    private ArrayList<Integer> NetArchersFits = new ArrayList<>();  // Фиты чемпионов лучников.
    private ArrayList<Integer> NetShieldmenFits = new ArrayList<>();// Фиты чемпионов щитовиков.
    private ArrayList<Integer> NetPriestsFits = new ArrayList<>();  // Фиты чемпионов жрецов.
    private ArrayList<Integer> NetScoutsFits = new ArrayList<>();   // Фиты чемпионов разведчиков.
    private Random random = new Random();                // Генератор случайных чисел.
    private Evolution evolutionAlgo = new Evolution();                     // Эволюционные алгоритмы.
    // Играет ли это ядро по вписанной стратегии вместо эволюции. Флаг принадлежит
    // ядру, а не фракции: включённый на одном из четырёх ядер, он не задевает три
    // остальных, и те продолжают учиться как раньше.
    private boolean scripted = false;
    private UnitBrain scriptedBrain = new ScriptedBrain();

    public BuildingCore()
    {
        super();
        SetDefaultSize();
    }

    public BuildingCore(int x, int y)
    {
        super(x, y);
        SetDefaultSize();
    }

    @Override
    public void SetMainTexture()
    {
        mainTexture = TextureCache.GetTexture("core.png");
    }

    // Название класса.
    @Override
    public String GetClassName()
    {
        return "Ядро";
    }

    @Override
    public void Update(GameWorld world)
    {
        // Реген прочности от мастерских инженера — в базовом классе здания.
        super.Update(world);

        // Разрушенное ядро не производит юнитов.
        if (IsDead())
        {
            return;
        }

        float dt = Gdx.graphics.getDeltaTime() * world.getGameSpeed();
        if (productionCooldown > 0f)
        {
            productionCooldown = Math.max(0f, productionCooldown - dt);
        }

        incomeRemainder += world.getRules().getGoldPerSecond() * dt;
        int whole = (int) incomeRemainder;
        if (whole > 0)
        {
            gold += whole;
            incomeRemainder -= whole;
        }

        // Волна произойдёт, когда накопится цена следующей волны и спадёт кулдаун.
        // Цена динамическая (см. GameWorld.GetWaveCost): лидер по числу юнитов копит
        // дороже и потому задерживает выпуск, отстающий — дешевле.
        // Золото списывается только за успешный выпуск: если ProduceUnits пропустил
        // волну из-за разрушенной башни (вернул false), золото остаётся нетронутым,
        // но кулдаун взводится — иначе ядро крутило бы бросок пропуска каждый кадр.
        int waveCost = world.GetWaveCost(getFraction());
        if (gold >= waveCost && productionCooldown <= 0f)
        {
            if (ProduceUnits(world))
            {
                gold -= waveCost;
            }
            productionCooldown = world.getRules().getProductionCooldown();
        }
    }

    // Производит отряд юнитов рядом с ядром и отправляет их в бой.
    // Для нового юнита сначала переиспользуется мёртвый объект того же класса.
    // public, потому что режим ядра (эволюция или вписанная стратегия) проверяется
    // тестами: им нужен один цикл выпуска напрямую. Возвращает true, если волна
    // произведена, и false, если пропущена из-за разрушенной башни (в этом случае
    // золото ядра не тратится — см. Update).
    public boolean ProduceUnits(GameWorld world)
    {
        int swordmenCount = world.getRules().getWaveCount(0);
        int archersCount = world.getRules().getWaveCount(1);
        int shieldmenCount = world.getRules().getWaveCount(2);
        int priestsCount = world.getRules().getWaveCount(3);
        int scoutsCount = world.getRules().getWaveCount(4);
        // Если сторожевая башня фракции разрушена, с вероятностью TOWER_DESTROYED_SKIP_RATE
        // пропускаем генерацию нового поколения юнитов.
        if (world.IsTowerDestroyed(getFraction()) && random.nextDouble() < TOWER_DESTROYED_SKIP_RATE)
        {
            return false;
        }

        // Якорь волны: точка спавна всей волны выбирается один раз — случайным образом
        // между ядром и всеми аванпостами фракции. Отдельный бросок на юнита размазал
        // бы волну по карте, и «случайная точка спавна» перестала бы читаться как выбор
        // места выпуска отряда.
        BattleBuildingCommon anchor = FindSpawnAnchor(world);

        GenerationNumber++;
        // При первой генерации создаём нейросети для каждого типа юнитов,
        // если они ещё не загружены из сохранения. Вписанному ядру сети не нужны:
        // оно не учится и не хранит чемпионов.
        if (GenerationNumber == 1 && !scripted)
        {
            if (swordmenCount > 0 && NetSwordmen.isEmpty())
            {
                NetSwordmen.add(BattleUnitCommon.CreateNeuroNetUnit());
                NetSwordmenFits.add(0);
            }
            if (archersCount > 0 && NetArchers.isEmpty())
            {
                NetArchers.add(BattleUnitCommon.CreateNeuroNetUnit());
                NetArchersFits.add(0);
            }
            if (shieldmenCount > 0 && NetShieldmen.isEmpty())
            {
                NetShieldmen.add(BattleUnitCommon.CreateNeuroNetUnit());
                NetShieldmenFits.add(0);
            }
            if (priestsCount > 0 && NetPriests.isEmpty())
            {
                NetPriests.add(UnitPriest.CreateNeuroNetPriest());
                NetPriestsFits.add(0);
            }
            if (scoutsCount > 0 && NetScouts.isEmpty())
            {
                NetScouts.add(BattleUnitCommon.CreateNeuroNetUnit());
                NetScoutsFits.add(0);
            }
        }

        // Шаг мутации подстраивается под прогресс: растёт лучший фит — шлифуем,
        // застой — расширяем поиск. Считаем по лучшему фиту среди всех типов.
        ArrayList<NeuroNet> swordmenOffspring;
        ArrayList<NeuroNet> archersOffspring;
        ArrayList<NeuroNet> shieldmenOffspring;
        ArrayList<NeuroNet> priestsOffspring;
        ArrayList<NeuroNet> scoutsOffspring;
        if (scripted)
        {
            // Вписанное ядро не отбирает и не скрещивает: юниты не несут генов,
            // и любое обновление пула чемпионов здесь отравило бы эволюцию
            // остальных ядер, которые учатся на общем сохранении.
            swordmenOffspring = BlankOffspring(swordmenCount);
            archersOffspring = BlankOffspring(archersCount);
            shieldmenOffspring = BlankOffspring(shieldmenCount);
            priestsOffspring = BlankOffspring(priestsCount);
            scoutsOffspring = BlankOffspring(scoutsCount);
        }
        else
        {
            evolutionAlgo.AdaptSigma(world.GetBestFractionFit(getFraction()));
            swordmenOffspring = null;
            archersOffspring = null;
            shieldmenOffspring = null;
            priestsOffspring = null;
            scoutsOffspring = null;
        }

        if (!scripted && swordmenCount > 0)
        {
            ArrayList<UnitSwordman> topSwordmen = world.GetTopAliveUnits(UnitSwordman.class, LIMIT_BEST_UNITS, getFraction());
            UnitSwordman enemySwordman = (random.nextDouble() < ENEMY_GENE_TRANSFER_RATE) ? world.GetBestEnemyUnit(UnitSwordman.class, getFraction()) : null;
            swordmenOffspring = evolutionAlgo.GenerateOffspring(topSwordmen, NetSwordmen, NetSwordmenFits, swordmenCount, enemySwordman);
            evolutionAlgo.UpdateCoreNets(topSwordmen, NetSwordmen, NetSwordmenFits);
        }

        for (int i = 0; i < swordmenCount; i++)
        {
            int[] position = FindSpawnPosition(world, anchor, UnitSwordman.DEFAULT_WIDTH, UnitSwordman.DEFAULT_HEIGHT);
            UnitSwordman unit = world.FindDeadUnit(UnitSwordman.class);
            if (unit == null)
            {
                unit = new UnitSwordman(position[0], position[1]);
                world.AddUnit(unit);
            }
            else
            {
                unit.Reset(position[0], position[1]);
            }
            unit.setFraction(getFraction());
            unit.setGenerationNumber(GenerationNumber);
            unit.ResetUnitState();
            unit.AttachToWorld(world);
            PrepareUnit(unit, swordmenOffspring.get(i));
        }

        // Эволюция для лучников.
        if (!scripted && archersCount > 0)
        {
            ArrayList<UnitArcher> topArchers = world.GetTopAliveUnits(UnitArcher.class, LIMIT_BEST_UNITS, getFraction());
            UnitArcher enemyArcher = (random.nextDouble() < ENEMY_GENE_TRANSFER_RATE) ? world.GetBestEnemyUnit(UnitArcher.class, getFraction()) : null;
            archersOffspring = evolutionAlgo.GenerateOffspring(topArchers, NetArchers, NetArchersFits, archersCount, enemyArcher);
            evolutionAlgo.UpdateCoreNets(topArchers, NetArchers, NetArchersFits);
        }

        for (int i = 0; i < archersCount; i++)
        {
            int[] position = FindSpawnPosition(world, anchor, UnitArcher.DEFAULT_WIDTH, UnitArcher.DEFAULT_HEIGHT);
            UnitArcher unit = world.FindDeadUnit(UnitArcher.class);
            if (unit == null)
            {
                unit = new UnitArcher(position[0], position[1]);
                world.AddUnit(unit);
            }
            else
            {
                unit.Reset(position[0], position[1]);
            }
            unit.setFraction(getFraction());
            unit.setGenerationNumber(GenerationNumber);
            unit.ResetUnitState();
            unit.AttachToWorld(world);
            PrepareUnit(unit, archersOffspring.get(i));
        }

        // Эволюция для щитовиков.
        if (!scripted && shieldmenCount > 0)
        {
            ArrayList<UnitShieldman> topShieldmen = world.GetTopAliveUnits(UnitShieldman.class, LIMIT_BEST_UNITS, getFraction());
            UnitShieldman enemyShieldman = (random.nextDouble() < ENEMY_GENE_TRANSFER_RATE) ? world.GetBestEnemyUnit(UnitShieldman.class, getFraction()) : null;
            shieldmenOffspring = evolutionAlgo.GenerateOffspring(topShieldmen, NetShieldmen, NetShieldmenFits, shieldmenCount, enemyShieldman);
            evolutionAlgo.UpdateCoreNets(topShieldmen, NetShieldmen, NetShieldmenFits);
        }

        for (int i = 0; i < shieldmenCount; i++)
        {
            int[] position = FindSpawnPosition(world, anchor, UnitShieldman.DEFAULT_WIDTH, UnitShieldman.DEFAULT_HEIGHT);
            UnitShieldman unit = world.FindDeadUnit(UnitShieldman.class);
            if (unit == null)
            {
                unit = new UnitShieldman(position[0], position[1]);
                world.AddUnit(unit);
            }
            else
            {
                unit.Reset(position[0], position[1]);
            }
            unit.setFraction(getFraction());
            unit.setGenerationNumber(GenerationNumber);
            unit.ResetUnitState();
            unit.AttachToWorld(world);
            PrepareUnit(unit, shieldmenOffspring.get(i));
        }

        // Эволюция для жрецов.
        if (!scripted && priestsCount > 0)
        {
            ArrayList<UnitPriest> topPriests = world.GetTopAliveUnits(UnitPriest.class, LIMIT_BEST_UNITS, getFraction());
            UnitPriest enemyPriest = (random.nextDouble() < ENEMY_GENE_TRANSFER_RATE) ? world.GetBestEnemyUnit(UnitPriest.class, getFraction()) : null;
            priestsOffspring = evolutionAlgo.GenerateOffspring(topPriests, NetPriests, NetPriestsFits, priestsCount, enemyPriest);
            evolutionAlgo.UpdateCoreNets(topPriests, NetPriests, NetPriestsFits);
        }

        for (int i = 0; i < priestsCount; i++)
        {
            int[] position = FindSpawnPosition(world, anchor, UnitPriest.DEFAULT_WIDTH, UnitPriest.DEFAULT_HEIGHT);
            UnitPriest unit = world.FindDeadUnit(UnitPriest.class);
            if (unit == null)
            {
                unit = new UnitPriest(position[0], position[1]);
                world.AddUnit(unit);
            }
            else
            {
                unit.Reset(position[0], position[1]);
            }
            unit.setFraction(getFraction());
            unit.setGenerationNumber(GenerationNumber);
            unit.ResetUnitState();
            unit.AttachToWorld(world);
            PrepareUnit(unit, priestsOffspring.get(i));
        }

        // Эволюция для разведчиков.
        if (!scripted && scoutsCount > 0)
        {
            ArrayList<UnitScout> topScouts = world.GetTopAliveUnits(UnitScout.class, LIMIT_BEST_UNITS, getFraction());
            UnitScout enemyScout = (random.nextDouble() < ENEMY_GENE_TRANSFER_RATE) ? world.GetBestEnemyUnit(UnitScout.class, getFraction()) : null;
            scoutsOffspring = evolutionAlgo.GenerateOffspring(topScouts, NetScouts, NetScoutsFits, scoutsCount, enemyScout);
            evolutionAlgo.UpdateCoreNets(topScouts, NetScouts, NetScoutsFits);
        }

        for (int i = 0; i < scoutsCount; i++)
        {
            int[] position = FindSpawnPosition(world, anchor, UnitScout.DEFAULT_WIDTH, UnitScout.DEFAULT_HEIGHT);
            UnitScout unit = world.FindDeadUnit(UnitScout.class);
            if (unit == null)
            {
                unit = new UnitScout(position[0], position[1]);
                world.AddUnit(unit);
            }
            else
            {
                unit.Reset(position[0], position[1]);
            }
            unit.setFraction(getFraction());
            unit.setGenerationNumber(GenerationNumber);
            unit.ResetUnitState();
            unit.AttachToWorld(world);
            PrepareUnit(unit, scoutsOffspring.get(i));
        }
        return true;
    }

    // Список заглушек вместо потомков: вписанному ядру сети не нужны, но цикл
    // выпуска юнитов общий для обоих режимов, и ему нужен список той же длины.
    private static ArrayList<NeuroNet> BlankOffspring(int count)
    {
        ArrayList<NeuroNet> offspring = new ArrayList<NeuroNet>();
        for (int i = 0; i < count; i++)
        {
            offspring.add(null);
        }
        return offspring;
    }

    // Якорь волны: случайное здание среди ядра и всех аванпостов фракции. Пакетная
    // видимость — тестам нужен якорь напрямую: бросок внутри ProduceUnits не отделить
    // от эволюции и бросков спавна.
    BattleBuildingCommon FindSpawnAnchor(GameWorld world)
    {
        ArrayList<BattleBuildingCommon> anchors = new ArrayList<BattleBuildingCommon>();
        anchors.add(this);
        anchors.addAll(world.GetOwnedOutposts(getFraction()));
        return anchors.get(random.nextInt(anchors.size()));
    }

    // Генерирует случайную свободную позицию для юнита: точка в радиусе SPAWN_RADIUS
    // от якоря волны (ядро или один из аванпостов фракции).
    private int[] FindSpawnPosition(GameWorld world, BattleBuildingCommon anchor, int width, int height)
    {
        if (random.nextDouble() < CENTER_SPAWN_RATE)
        {
            return FindSpawnAtMapCenter(world, width, height);
        }
        return FindSpawnAtBuilding(world, anchor, width, height);
    }

    // Случайная позиция в радиусе CENTER_SPAWN_RADIUS от центра игровой области.
    private int[] FindSpawnAtMapCenter(GameWorld world, int width, int height)
    {
        double angle = random.nextDouble() * 2.0 * Math.PI;
        double radius = CENTER_SPAWN_RADIUS * Math.sqrt(random.nextDouble());
        int centerX = (world.getWorldLeft() + world.getWorldRight()) / 2;
        int centerY = (world.getWorldBottom() + world.getWorldTop()) / 2;
        int spawnX = centerX + (int) Math.round(radius * Math.cos(angle));
        int spawnY = centerY + (int) Math.round(radius * Math.sin(angle));
        return world.FindFreePosition(spawnX, spawnY, width, height);
    }

    // Случайная позиция в радиусе SPAWN_RADIUS от центра здания-якоря.
    private int[] FindSpawnAtBuilding(GameWorld world, BattleBuildingCommon anchor, int width, int height)
    {
        double angle = random.nextDouble() * 2.0 * Math.PI;
        double radius = SPAWN_RADIUS * Math.sqrt(random.nextDouble());
        int centerX = anchor.getX() + anchor.getWidth() / 2;
        int centerY = anchor.getY() + anchor.getHeight() / 2;
        int spawnX = centerX + (int) Math.round(radius * Math.cos(angle));
        int spawnY = centerY + (int) Math.round(radius * Math.sin(angle));
        return world.FindFreePosition(spawnX, spawnY, width, height);
    }

    // Установка размеров и здоровья по умолчанию.
    private void SetDefaultSize()
    {
        this.setWidthHeight(DEFAULT_WIDTH, DEFAULT_HEIGHT);
        this.setMaxHealth(DEFAULT_MAX_HEALTH);
        this.setInitialHealth(DEFAULT_MAX_HEALTH);
        this.setSightRange(DEFAULT_SIGHT_RANGE);
    }

    // Играет ли ядро по вписанной стратегии вместо эволюции.
    public boolean isScripted()
    {
        return scripted;
    }

    // Включает вписанную стратегию: все юниты, произведённые этим ядром с этого
    // момента, решают по правилам, а не сетью. Уже выпущенные юниты не меняются —
    // они остаются тем, чем были.
    public void setScripted(boolean scripted)
    {
        this.scripted = scripted;
    }

    // Вписанная стратегия этого ядра (null, если ядро эволюционное).
    public UnitBrain getScriptedBrain()
    {
        return scripted ? scriptedBrain : null;
    }

    // Заменяет вписанную стратегию (например, в тестах с фиксированным Random).
    public void setScriptedBrain(UnitBrain brain)
    {
        this.scriptedBrain = brain;
    }

    // Создаёт юнита нужного типа: либо эволюционного (сеть + CommandThink),
    // либо играющего по вписанной стратегии. Обе ветки пишут одно и то же
    // состояние юнита, поэтому дальше движку всё равно, кто перед ним.
    private <T extends BattleUnitCommon> T PrepareUnit(T unit, NeuroNet offspring)
    {
        if (scripted)
        {
            // Сети у юнита нет вовсе: иначе он остался бы кандидатом в отбор
            // и его фит потащил бы за собой чужую линию генов.
            unit.setNeuroNet(null);
            unit.setBrain(scriptedBrain != null ? scriptedBrain : new ScriptedBrain());
        }
        else
        {
            unit.setNeuroNet(offspring);
            unit.setBrain(null);
            unit.AddCommand(new CommandThink(unit.CreateSensors()));
        }
        return unit;
    }

    // Устанавливает нейросети для всех типов юнитов (для загрузки из сохранения).
    // Каждая переданная сеть становится первым (пока единственным) чемпионом своего пула.
    // Пул сетей-чемпионов этого ядра для заданного класса юнитов.
    private ArrayList<NeuroNet> ChampionNets(Class<? extends BattleUnitCommon> unitClass)
    {
        if (unitClass == UnitSwordman.class) return NetSwordmen;
        if (unitClass == UnitArcher.class) return NetArchers;
        if (unitClass == UnitShieldman.class) return NetShieldmen;
        if (unitClass == UnitPriest.class) return NetPriests;
        if (unitClass == UnitScout.class) return NetScouts;
        return null;
    }

    // Фиты чемпионов того же пула (индексы совпадают с ChampionNets).
    private ArrayList<Integer> ChampionFits(Class<? extends BattleUnitCommon> unitClass)
    {
        if (unitClass == UnitSwordman.class) return NetSwordmenFits;
        if (unitClass == UnitArcher.class) return NetArchersFits;
        if (unitClass == UnitShieldman.class) return NetShieldmenFits;
        if (unitClass == UnitPriest.class) return NetPriestsFits;
        if (unitClass == UnitScout.class) return NetScoutsFits;
        return null;
    }

    public void RecordCompletedUnit(BattleUnitCommon unit)
    {
        if (scripted || unit.getNeuroNet() == null) return;
        ArrayList<NeuroNet> nets = ChampionNets(unit.getClass());
        ArrayList<Integer> fits = ChampionFits(unit.getClass());
        if (nets == null) return;
        ArrayList<BattleUnitCommon> completed = new ArrayList<>();
        completed.add(unit);
        evolutionAlgo.UpdateCoreNets(completed, nets, fits);
    }

    // Индекс лучшего чемпиона в пуле класса (-1, если пула нет или он пуст).
    // Сравнение по фиту: пул отсортирован ядром, но перепроверяем, чтобы результат
    // не зависел от того, кто и в каком порядке его наполнял.
    private int BestChampionIndex(Class<? extends BattleUnitCommon> unitClass)
    {
        ArrayList<Integer> fits = ChampionFits(unitClass);
        if (fits == null || fits.isEmpty())
        {
            return -1;
        }
        int bestIdx = 0;
        for (int i = 1; i < fits.size(); i++)
        {
            if (fits.get(i) > fits.get(bestIdx))
            {
                bestIdx = i;
            }
        }
        return bestIdx;
    }

    // Лучшая сеть пула чемпионов этого ядра для класса юнитов (null — пул пуст).
    // Пул живёт дольше юнитов и дольше самого ядра, поэтому он и есть носитель
    // прогресса, который сохраняется между партиями.
    public NeuroNet GetChampionNet(Class<? extends BattleUnitCommon> unitClass)
    {
        int idx = BestChampionIndex(unitClass);
        if (idx < 0)
        {
            return null;
        }
        ArrayList<NeuroNet> nets = ChampionNets(unitClass);
        return nets != null && idx < nets.size() ? nets.get(idx) : null;
    }

    // Фит лучшего чемпиона пула этого ядра для класса юнитов (0 — пул пуст).
    public int GetChampionFit(Class<? extends BattleUnitCommon> unitClass)
    {
        int idx = BestChampionIndex(unitClass);
        return idx < 0 ? 0 : ChampionFits(unitClass).get(idx);
    }

    public void SetNeuroNets(NeuroNet swordman_in, NeuroNet archer_in, NeuroNet shieldman_in, NeuroNet priest_in, NeuroNet scout_in)
    {
        SetNetPool(NetSwordmen, NetSwordmenFits, swordman_in);
        SetNetPool(NetArchers, NetArchersFits, archer_in);
        SetNetPool(NetShieldmen, NetShieldmenFits, shieldman_in);
        SetNetPool(NetPriests, NetPriestsFits, priest_in);
        SetNetPool(NetScouts, NetScoutsFits, scout_in);
    }

    // Кладёт нейросеть в пул чемпионов (если она не null), сбрасывая прежнее содержимое.
    private void SetNetPool(ArrayList<NeuroNet> nets, ArrayList<Integer> fits, NeuroNet net)
    {
        nets.clear();
        fits.clear();
        if (net != null)
        {
            nets.add(net);
            fits.add(0);
        }
    }

    // Возвращает количество потомков-поколений произведённого типа (для тестов эволюции).
    public Evolution getEvolutionAlgo()
    {
        return evolutionAlgo;
    }

    public int getGenerationNumber()
    {
        return GenerationNumber;
    }

    // Текущее золото ядра.
    public int getGold()
    {
        return gold;
    }

    // Начисляет золото ядру (награда за уничтожение вражеских объектов).
    public void addGold(int amount)
    {
        gold += amount;
    }

    // Задаёт золото ядра: так ядро, выросшее из лагеря, стартует со своим
    // стартовым капиталом, а не с START_GOLD.
    public void setGold(int gold)
    {
        this.gold = gold;
    }

    // Отсчёт до следующей возможной волны (<= 0 — кулдаун истёк).
    public float getProductionCooldown()
    {
        return productionCooldown;
    }

    // Фитнесс лучшей сохранённой в ядре нейросети мечников.
    public int getNetSwordmanFit()
    {
        return NetSwordmenFits.isEmpty() ? 0 : NetSwordmenFits.get(0);
    }

    // Фитнесс лучшей сохранённой в ядре нейросети лучников.
    public int getNetArcherFit()
    {
        return NetArchersFits.isEmpty() ? 0 : NetArchersFits.get(0);
    }

    // Фитнесс лучшей сохранённой в ядре нейросети щитовиков.
    public int getNetShieldmanFit()
    {
        return NetShieldmenFits.isEmpty() ? 0 : NetShieldmenFits.get(0);
    }

    // Фитнесс лучшей сохранённой в ядре нейросети жрецов.
    public int getNetPriestFit()
    {
        return NetPriestsFits.isEmpty() ? 0 : NetPriestsFits.get(0);
    }

    // Фитнесс лучшей сохранённой в ядре нейросети разведчиков.
    public int getNetScoutFit()
    {
        return NetScoutsFits.isEmpty() ? 0 : NetScoutsFits.get(0);
    }
}
