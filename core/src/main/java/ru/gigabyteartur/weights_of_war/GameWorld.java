package ru.gigabyteartur.weights_of_war;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import ru.gigabyteartur.weights_of_war.buildings.BattleBuildingCommon;
import ru.gigabyteartur.weights_of_war.buildings.BuildingBarbarianCamp;
import ru.gigabyteartur.weights_of_war.buildings.BuildingCapturableNeutral;
import ru.gigabyteartur.weights_of_war.buildings.BuildingCannon;
import ru.gigabyteartur.weights_of_war.buildings.BuildingCore;
import ru.gigabyteartur.weights_of_war.buildings.BuildingEngineersWorkshop;
import ru.gigabyteartur.weights_of_war.buildings.BuildingBallista;
import ru.gigabyteartur.weights_of_war.buildings.BuildingGoldMine;
import ru.gigabyteartur.weights_of_war.buildings.BuildingLifeWell;
import ru.gigabyteartur.weights_of_war.buildings.BuildingMedicalTent;
import ru.gigabyteartur.weights_of_war.buildings.BuildingOutpost;
import ru.gigabyteartur.weights_of_war.buildings.BuildingTower;
import ru.gigabyteartur.weights_of_war.Sensors.SensorCommon;
import ru.gigabyteartur.weights_of_war.chronicle.BattleChronicle;
import ru.gigabyteartur.weights_of_war.chronicle.ChronicleWriter;
import ru.gigabyteartur.weights_of_war.commands.CommandThink;
import ru.gigabyteartur.weights_of_war.neuro_net.NeuroNet;
import ru.gigabyteartur.weights_of_war.training.TrainingProfile;
import ru.gigabyteartur.weights_of_war.units.BattleUnitCommon;
import ru.gigabyteartur.weights_of_war.units.UnitArcher;
import ru.gigabyteartur.weights_of_war.units.UnitPriest;
import ru.gigabyteartur.weights_of_war.units.UnitScout;
import ru.gigabyteartur.weights_of_war.units.UnitShieldman;
import ru.gigabyteartur.weights_of_war.units.UnitSwordman;
import ru.gigabyteartur.weights_of_war.world.RunOptions;
import ru.gigabyteartur.weights_of_war.world.WorldRules;
import ru.gigabyteartur.weights_of_war.world.WorldScenario;
import ru.gigabyteartur.weights_of_war.world.WorldScenarios;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Random;

// Игровой мир: хранит и обновляет все размещённые объекты.
public class GameWorld {

    public final static int COMMAND_PANEL_WIDTH = 300;                      // Ширина командной панели слева, px.
    // Размер карты — одна точка правды: границы мира, доли карты в CoreSpec, рамка поля боя
    // и масштаб мини-карты считаются отсюда. Увеличена вдвое (4000×4000 -> 8000×8000), чтобы
    // фракциям стало просторнее. Под новую карту НЕ перенастроены: спавн-диск
    // (BuildingCore.SPAWN_RADIUS=400px, CENTER_SPAWN_RADIUS=500px), расстояния раскладки
    // (MIN_CORE_DISTANCE, GOLD_MINE_BUILDING_DISTANCE) и число нейтральных зданий — все они
    // абсолютные пиксели, а площадь выросла вчетверо, поэтому ядра и точки спора разрезились.
    public final static int MAP_WIDTH = 8000;                               // Ширина игрового мира (поле боя), мировые единицы.
    public final static int MAP_HEIGHT = 8000;                              // Высота игрового мира (поле боя), мировые единицы.
    public final static float FOG_UPDATE_INTERVAL = 0.1f;                   // Период обновления тумана войны, сек.
    public final static float NEURO_LOG_INTERVAL = 10f;                     // Период логирования нейросети, сек.
    // Минимальное расстояние между центрами ядер при случайной раскладке, px.
    public final static int MIN_CORE_DISTANCE = 400;
    // Максимальное расстояние от центра башни до центра своего ядра, px: башня
    // должна защищать ядро, а не стоять в стороне.
    public final static int MAX_TOWER_CORE_DISTANCE = 500;
    // Число попыток найти точку, удовлетворяющую MIN_CORE_DISTANCE; дальше — прежняя позиция из CoreSpec.
    private final static int MAX_CORE_PLACEMENT_ATTEMPTS = 200;
    // Радиус, на котором башня не может стоять рядом с чужим зданием, px (радиус атаки башни).
    private final static int TOWER_BUILDING_CLEARANCE = BuildingTower.ATTACK_RANGE;
    // Сколько золотых шахт появляется в мире.
    public final static int GOLD_MINE_COUNT = 5;
    // Сколько колодцев жизни появляется в мире. Меньше шахт: колодец не кормит золотом,
    // но лечит всю войну вокруг себя, и спор за каждую точку стоит дороже.
    public final static int LIFE_WELL_COUNT = 3;
    // Сколько баллист появляется в мире: столько же, сколько колодцев — оба здания
    // не кормят золотом, но меняют ход боя вокруг своей точки.
    public final static int BALLISTA_COUNT = 3;
    // Сколько медицинских палаток появляется в мире: столько же, сколько колодцев и баллист,
    // — ни одно из них не кормит золотом, но каждое меняет ход боя вокруг своей точки.
    public final static int MEDICAL_TENT_COUNT = 3;
    // Сколько аванпостов появляется в мире: их больше, чем у остальных нейтральных зданий,
    // потому что аванпост — не польза вокруг точки, а альтернативный якорь спавна волн
    // всей фракции, и пять точек растягивают выбор спавна по карте.
    public final static int OUTPOST_COUNT = 5;
    // Сколько мастерских инженера появляется в мире: столько же, сколько колодцев,
    // баллист и палаток.
    public final static int ENGINEERS_WORKSHOP_COUNT = 3;
    // Сколько пушек появляется в мире: столько же, сколько колодцев, баллист и палаток,
    // — редкая осадная точка, за которую стоит побороться.
    public final static int CANNON_COUNT = 3;
    // Золотая шахта ставится не ближе этого расстояния между центрами к любому зданию,
    // своего цвета или чужого, px.
    public final static int GOLD_MINE_BUILDING_DISTANCE = 500;
    // Шаг детерминированного перебора, когда случайных попыток не хватило, px.
    private final static int GOLD_MINE_GRID_STEP = 100;
    // Интервал спавна лагеря варваров в игровых секундах: после каждого спавна
    // бросается новый интервал от CAMP_SPAWN_MIN_SECONDS до CAMP_SPAWN_MAX_SECONDS.
    public final static float CAMP_SPAWN_MIN_SECONDS = 270f;                 // 4.5 игровые минуты.
    public final static float CAMP_SPAWN_MAX_SECONDS = 630f;                 // 10.5 игровых минут.
    // Лагерь ставится не ближе этого расстояния между центрами к любому зданию, px.
    public final static int CAMP_BUILDING_DISTANCE = 500;
    // Имя фракции, которую получает ядро, выросшее из лагеря.
    public final static String BARBARIAN_FRACTION_NAME = "Barbarians";
    // Стартовое золото ядра, выросшего из лагеря.
    public final static int BARBARIAN_START_GOLD = 1000;
    // Заранее заложенная палитра из 20 цветов для фракций варваров: при каждом
    // превращении берётся первый цвет, который пока не занята ни одна живая фракция.
    public final static Color[] BARBARIAN_COLOR_PALETTE = {
        new Color(0.55f, 0.08f, 0.12f, 1f),   // Тёмный багрянец.
        new Color(0.45f, 0.25f, 0.05f, 1f),   // Коричневый.
        new Color(0.70f, 0.35f, 0.10f, 1f),   // Медный.
        new Color(0.55f, 0.55f, 0.10f, 1f),   // Оливковый.
        new Color(0.10f, 0.40f, 0.15f, 1f),   // Мшистый.
        new Color(0.05f, 0.60f, 0.35f, 1f),   // Изумрудный.
        Color.TEAL,                       // Бирюзовый.
        new Color(0.25f, 0.45f, 0.65f, 1f),   // Стальной.
        Color.NAVY,                       // Тёмно-синий.
        new Color(0.25f, 0.15f, 0.55f, 1f),   // Индиго.
        new Color(0.40f, 0.10f, 0.50f, 1f),   // Тёмный фиолетовый.
        new Color(0.55f, 0.20f, 0.40f, 1f),   // Сливовый.
        new Color(0.75f, 0.15f, 0.45f, 1f),   // Малиновый.
        Color.PINK,                       // Розовый.
        new Color(0.90f, 0.45f, 0.35f, 1f),   // Лососевый.
        new Color(0.85f, 0.60f, 0.10f, 1f),   // Янтарный.
        new Color(0.75f, 0.65f, 0.45f, 1f),   // Песочный.
        new Color(0.35f, 0.40f, 0.45f, 1f),   // Серо-голубой сланец.
        new Color(0.20f, 0.20f, 0.20f, 1f),   // Угольный.
        new Color(0.90f, 0.88f, 0.75f, 1f)    // Костяной.
    };
    // Нейтральная сторона владений, которые «враги всем», пока не захвачены. Команда
    // null даёт это отношение через Team.AreEnemies, поэтому ни поиск целей, ни туман
    // войны правок не требуют; захват заменяет фракцию здания на реальную.
    public final static Fraction NEUTRAL_FRACTION = new Fraction("Neutral", Color.GRAY, null);

    // Границы игрового мира (поле битвы), за которые юнитам запрещено перемещаться.
    private int worldLeft;                                                  // Левая граница мира.
    private int worldBottom;                                                // Нижняя граница мира.
    private int worldRight;                                                 // Правая граница мира.
    private int worldTop;                                                   // Верхняя граница мира.

    private float gameSpeed = 1;                                            // Скорость игры.
    private boolean gameOver = false;                                       // Флаг завершения игры.
    private static boolean debugMode = false;                               // Режим отладки: отображение кругов обзора, линий атаки и лечения.
    private boolean paused = false;                                         // Пауза симуляции: мир стоит, игра (камера, выбор, приказы) — нет.
    private Fraction winnerFraction = null;                                 // Победившая фракция.
    private int maxGenerations = 0;                                        // Лимит поколений на партию (0 = без лимита).
    private int lastStagnationGeneration = -1;                              // Поколение, на котором уже списывали долг застоя.
    private ArrayList<PlacedObject> units = new ArrayList<PlacedObject>();             // Список размещённых объектов.
    private FogOfWar fogOfWar = new FogOfWar();                             // Туман войны.
    private float fogTimer = 0f;                                            // Таймер обновления тумана войны.
    private float neuroLogTimer = 0f;                                       // Таймер логирования нейросети.
    private float campSpawnTimer = 0f;                                      // Отсчёт до следующего спавна лагеря, игровые секунды.
    private float nextCampSpawnSeconds = CAMP_SPAWN_MIN_SECONDS;            // Интервал до следующего спавна лагеря.
    private Random campRandom = new Random();                               // Источник случайности для лагерей.
    // Общий источник случайности мира: расстановка зданий и выбор целей пушкой идут из
    // одного потока, поэтому прогон с заданным seed воспроизводится целиком.
    private Random worldRandom = new Random();                              // Случайность боя (выбор целей).
    private HashMap<Fraction, Integer> waveCosts = new HashMap<Fraction, Integer>();  // Цена волны фракции на текущий тик.
    private boolean waveCostsValid = false;                                 // false — снимок численностей устарел и пересчитается на запросе.
    private final BattleChronicle chronicle = new BattleChronicle();        // Летопись этой партии.
    private float gameTimeSeconds = 0f;                                     // Игровое время боя, сек (часы летописи).
    private int gameNumber = 1;                                             // Номер партии: отличает файлы летописи в батче.

    private WorldScenario scenario;
    private WorldRules rules = WorldRules.Standard();
    private TrainingProfile training = TrainingProfile.Standard();
    private boolean initialized;
    private boolean networkLoading = true;
    private boolean networkSaving = true;
    private String networkDirectory;
    private String donorDirectory;
    private float timeLimitSeconds;

    public GameWorld()
    {
    }

    public float getGameSpeed()
    {
        return gameSpeed;
    }

    // Летопись партии: лента событий боя для панели, оверлея и выгрузки на диск.
    public BattleChronicle GetChronicle()
    {
        return chronicle;
    }

    // Игровое время боя в секундах — по нему датированы события летописи. Это не
    // часы машины: при скорости 60 один кадр стоит одна игровая секунда.
    public float GetGameSeconds()
    {
        return gameTimeSeconds;
    }

    // Задаёт номер партии для имени файла летописи (в батче гонки кончаются в пределах
    // одной секунды, и без номера файл последней партии затирал бы предыдущую).
    public void SetGameNumber(int gameNumber)
    {
        this.gameNumber = gameNumber;
    }

    public void setGameSpeed(float gameSpeed)
    {
        this.gameSpeed = gameSpeed;
    }

    // Устанавливает лимит поколений на партию (0 = без лимита).
    public void setMaxGenerations(int maxGenerations)
    {
        this.maxGenerations = maxGenerations;
    }

    // Возвращает, включён ли режим отладки.
    public static boolean getDebugMode()
    {
        return debugMode;
    }

    // Включает/выключает режим отладки.
    public static void setDebugMode(boolean debugMode)
    {
        GameWorld.debugMode = debugMode;
    }

    // Возвращает, остановлена ли симуляция этой партии.
    public boolean isPaused()
    {
        return paused;
    }

    // Останавливает и возобновляет симуляцию партии.
    public void setPaused(boolean paused)
    {
        this.paused = paused;
    }

    public int getWorldLeft()
    {
        return worldLeft;
    }

    public int getWorldBottom()
    {
        return worldBottom;
    }

    public int getWorldRight()
    {
        return worldRight;
    }

    public int getWorldTop()
    {
        return worldTop;
    }

    public void Show(SpriteBatch batch)
    {
        for (PlacedObject unit : units)
        {
            if (unit.IsDead())
            {
                continue;
            }

            // В режиме отладки рисуем круг обзора юнита до самого объекта.
            if (debugMode && unit instanceof BattleUnitCommon)
            {
                ((BattleUnitCommon) unit).DrawVisibilityCircle(batch);
            }
            // Нейтральные здания показывают обзор владельца и свою зону действия: без этого
            // радиус 250 неотличим от радиуса 500, а «кого бьёт баллиста» видно лишь в панели
            // выбранного здания. Обзор рисуется под зоной и только когда он есть — у
            // нейтрального здания sightRange 0, и на карте не появляется ничего.
            if (debugMode && unit instanceof BuildingCapturableNeutral)
            {
                BuildingCapturableNeutral building = (BuildingCapturableNeutral) unit;
                building.DrawVisibilityCircle(batch);
                building.DrawDebugOverlay(batch, this);
            }

            unit.Show(batch);
        }
    }

    public void Init()
    {
        Init(WorldScenarios.Legacy(), new RunOptions());
    }

    public void InitTeams()
    {
        Init(WorldScenarios.Small(), new RunOptions());
    }

    public void InitTeams(boolean randomCores, Random random)
    {
        Init(WorldScenarios.Small(), new RunOptions().WithRandomCores(randomCores).WithRandom(random));
    }

    // Сборка мира по описанию сценария: настройки, ядра и их башни, нейтральные здания,
    // варвары, загруженные сети и первый снимок тумана. Configure идёт первым, потому что
    // расстановка читает количества зданий из rules.
    public void Init(WorldScenario scenario, RunOptions options)
    {
        Configure(scenario, options);
        Random random = options.CreateRandom();
        worldRandom = random;
        boolean randomCores = options.RandomCores(scenario);
        ArrayList<BuildingCore> cores = new ArrayList<>();
        HashMap<String, Team> teams = new HashMap<>();
        for (WorldScenario.CoreSpec spec : scenario.getCores())
        {
            Team team = spec.getTeamName() == null ? null : teams.computeIfAbsent(spec.getTeamName(), Team::new);
            Fraction fraction = new Fraction(spec.getName(), spec.getColor(), team);
            BuildingCore core = new BuildingCore(CoreX(spec.getXFrac()), CoreY(spec.getYFrac()));
            if (randomCores) RandomizeCorePosition(core, cores, random);
            core.setFraction(fraction);
            core.setScripted(spec.isScripted());
            core.setMaxHealth(rules.getCoreHealth());
            core.setInitialHealth(rules.getCoreHealth());
            core.setGold(rules.getStartGold());
            AddUnit(core);
            cores.add(core);
        }
        if (rules.hasTowers())
        {
            for (BuildingCore core : cores)
            {
                BuildingTower tower = PlaceTower(core, core.getFraction());
                if (randomCores) RandomizeTowerPosition(tower, core, random);
                AddUnit(tower);
            }
        }
        PlaceGoldMines(random);
        PlaceLifeWells(random);
        PlaceBallistas(random);
        PlaceMedicalTents(random);
        PlaceOutposts(random);
        PlaceEngineersWorkshops(random);
        PlaceCannons(random);
        InitializeBarbarians(random);
        LoadSavedNeuroNets();
        UpdateFogOfWar();
    }

    void Configure(WorldScenario scenario, RunOptions options)
    {
        if (initialized) throw new IllegalStateException("Create a new world for each scenario");
        initialized = true;
        this.scenario = scenario;
        rules = scenario.getRules();
        training = options.Training(scenario);
        networkLoading = options.isNetworkLoading();
        networkSaving = options.isNetworkSaving();
        networkDirectory = options.getSavesDirectory();
        donorDirectory = options.getDonorDirectory();
        if (networkDirectory == null && (!scenario.isStandardSaves() || training != scenario.getTraining()))
            networkDirectory = new File(DefaultSavesDirectory(), "experiments" + File.separator + scenario.getId()).getPath();
        worldLeft = 0;
        worldBottom = 0;
        worldRight = scenario.getMapWidth();
        worldTop = scenario.getMapHeight();
        setGameSpeed(options.getGameSpeed());
        maxGenerations = options.getMaxGenerations();
        timeLimitSeconds = options.TimeLimit(scenario);
    }

    void InitializeBarbarians(Random random)
    {
        campRandom = random;
        if (rules.hasBarbarians()) nextCampSpawnSeconds = RollCampSpawnInterval(random);
    }

    public WorldScenario getScenario() { return scenario; }
    public WorldRules getRules() { return rules; }
    public TrainingProfile getTraining() { return training; }

    // Общий генератор случайности мира: им пользуется боевая логика (выбор целей пушкой).
    public Random GetRandom() { return worldRandom; }

    // Подменяет генератор случайности мира для детерминированных тестов.
    void SetRandomForTests(Random random)
    {
        if (random == null)
        {
            random = new Random();
        }
        worldRandom = random;
    }

    // Мировая X-координата левого верхнего угла ядра по доле карты.
    int CoreX(float frac)
    {
        return (int) Math.round(frac * (worldRight - BuildingCore.DEFAULT_WIDTH));
    }

    // Мировая Y-координата левого верхнего угла ядра по доле карты.
    int CoreY(float frac)
    {
        return (int) Math.round(frac * (worldTop - BuildingCore.DEFAULT_HEIGHT));
    }

    // Ставит ядро в случайную точку карты, не ближе MIN_CORE_DISTANCE к центру каждого
    // уже размещённого ядра. Центр всегда отстоит от краёв как минимум на половину размера
    // ядра, поэтому левый верхний угол гарантированно внутри мира. Если все попытки
    // исчерпаны, ядро остаётся на позиции из CoreSpec.
    void RandomizeCorePosition(BuildingCore core, List<BuildingCore> placedCores, Random random)
    {
        int halfWidth = core.getWidth() / 2;
        int halfHeight = core.getHeight() / 2;
        int minX = worldLeft + halfWidth;
        int maxX = worldRight - halfWidth;
        int minY = worldBottom + halfHeight;
        int maxY = worldTop - halfHeight;

        for (int attempt = 0; attempt < MAX_CORE_PLACEMENT_ATTEMPTS; attempt++)
        {
            int centerX = minX + random.nextInt(maxX - minX + 1);
            int centerY = minY + random.nextInt(maxY - minY + 1);
            if (IsFarEnoughFromCores(centerX, centerY, placedCores))
            {
                core.setXY(centerX - halfWidth, centerY - halfHeight);
                return;
            }
        }
    }

    private boolean IsFarEnoughFromCores(int centerX, int centerY, List<BuildingCore> placed)
    {
        int minDistanceSquared = MIN_CORE_DISTANCE * MIN_CORE_DISTANCE;
        for (BuildingCore other : placed)
        {
            int dx = centerX - (other.getX() + other.getWidth() / 2);
            int dy = centerY - (other.getY() + other.getHeight() / 2);
            if (dx * dx + dy * dy < minDistanceSquared)
            {
                return false;
            }
        }
        return true;
    }

    // Размещает сторожевую башню фракции по диагонали от ядра в сторону центра карты.
    BuildingTower PlaceTower(BuildingCore core, Fraction fraction)
    {
        int centerX = (worldLeft + worldRight) / 2;
        int centerY = (worldBottom + worldTop) / 2;

        int coreCenterX = core.getX() + core.getWidth() / 2;
        int coreCenterY = core.getY() + core.getHeight() / 2;

        int dirX = (centerX > coreCenterX) ? 1 : -1;
        int dirY = (centerY > coreCenterY) ? 1 : -1;

        int offset = 300; // диагональный отступ от центра ядра.
        int towerX = coreCenterX + dirX * offset - BuildingTower.DEFAULT_WIDTH / 2;
        int towerY = coreCenterY + dirY * offset - BuildingTower.DEFAULT_HEIGHT / 2;

        BuildingTower tower = new BuildingTower(towerX, towerY);
        tower.setFraction(fraction);
        return tower;
    }

    // Ставит башню в круг радиуса MAX_TOWER_CORE_DISTANCE вокруг своего ядра, не ближе
    // TOWER_BUILDING_CLEARANCE к чужим зданиям. Если попыток не хватило, башня остаётся
    // на диагональной позиции от ядра.
    void RandomizeTowerPosition(BuildingTower tower, BuildingCore core, Random random)
    {
        int halfWidth = tower.getWidth() / 2;
        int halfHeight = tower.getHeight() / 2;
        int coreCenterX = core.getX() + core.getWidth() / 2;
        int coreCenterY = core.getY() + core.getHeight() / 2;

        for (int attempt = 0; attempt < MAX_CORE_PLACEMENT_ATTEMPTS; attempt++)
        {
            // Случайная точка в круге радиуса MAX_TOWER_CORE_DISTANCE вокруг ядра.
            double angle = random.nextDouble() * 2.0 * Math.PI;
            double radius = MAX_TOWER_CORE_DISTANCE * Math.sqrt(random.nextDouble());
            int centerX = coreCenterX + (int) Math.round(radius * Math.cos(angle));
            int centerY = coreCenterY + (int) Math.round(radius * Math.sin(angle));

            // Центр должен оставаться внутри мира.
            if (centerX - halfWidth < worldLeft || centerX + halfWidth > worldRight
                    || centerY - halfHeight < worldBottom || centerY + halfHeight > worldTop)
            {
                continue;
            }
            // Ограничение снимается по уже округлённым координатам: вещественная точка
            // круга радиуса MAX_TOWER_CORE_DISTANCE после округления в int оказывается
            // чуть дальше лимита, и башня вставала бы вне зоны защиты своего ядра.
            int dx = centerX - coreCenterX;
            int dy = centerY - coreCenterY;
            if (dx * dx + dy * dy > MAX_TOWER_CORE_DISTANCE * MAX_TOWER_CORE_DISTANCE)
            {
                continue;
            }
            if (IsBuildingClearanceKept(tower, centerX, centerY))
            {
                tower.setXY(centerX - halfWidth, centerY - halfHeight);
                return;
            }
        }
    }

    // Центр башни не ближе TOWER_BUILDING_CLEARANCE к центру чужого здания (ядра или башни).
    private boolean IsBuildingClearanceKept(BuildingTower tower, int centerX, int centerY)
    {
        int clearanceSquared = TOWER_BUILDING_CLEARANCE * TOWER_BUILDING_CLEARANCE;
        for (PlacedObject object : units)
        {
            if (!(object instanceof BattleBuildingCommon) || object == tower || object.IsDead())
            {
                continue;
            }
            BattleBuildingCommon building = (BattleBuildingCommon) object;
            if (tower.getFraction() == null || building.getFraction() == null
                    || !tower.IsEnemy(building))
            {
                continue;
            }
            int dx = centerX - (building.getX() + building.getWidth() / 2);
            int dy = centerY - (building.getY() + building.getHeight() / 2);
            if (dx * dx + dy * dy < clearanceSquared)
            {
                return false;
            }
        }
        return true;
    }

    // Размещает GOLD_MINE_COUNT нейтральных золотых шахт. Точка не найдена — шахта
    // не ставится: правило зазора важнее количества, а тесного поля на карте 8000×8000
    // при двадцати зданиях не бывает (проверяет GameWorldLayoutTest на 200 зёрнах).
    void PlaceGoldMines(Random random)
    {
        for (int i = 0; i < rules.getNeutralCount(0); i++)
        {
            int[] center = FindNeutralBuildingCenter(random, BuildingGoldMine.DEFAULT_WIDTH,
                    BuildingGoldMine.DEFAULT_HEIGHT, GOLD_MINE_BUILDING_DISTANCE);
            if (center == null)
            {
                System.out.println("GoldMine: точка не ближе " + GOLD_MINE_BUILDING_DISTANCE
                        + " px к зданиям не найдена, шахта " + (i + 1) + " пропущена");
                return;
            }
            BuildingGoldMine mine = new BuildingGoldMine(
                    center[0] - BuildingGoldMine.DEFAULT_WIDTH / 2,
                    center[1] - BuildingGoldMine.DEFAULT_HEIGHT / 2);
            mine.setFraction(NEUTRAL_FRACTION);
            // Шахта добавляется сразу, чтобы следующая обходила уже поставленные.
            units.add(mine);
        }
    }

    // Размещает LIFE_WELL_COUNT нейтральных колодцев жизни — по тому же правилу зазора,
    // что шахты, и после них: колодец обходит ядра, башни, шахты и поставленные
    // до него колодцы.
    void PlaceLifeWells(Random random)
    {
        for (int i = 0; i < rules.getNeutralCount(1); i++)
        {
            int[] center = FindNeutralBuildingCenter(random, BuildingLifeWell.DEFAULT_WIDTH,
                    BuildingLifeWell.DEFAULT_HEIGHT, GOLD_MINE_BUILDING_DISTANCE);
            if (center == null)
            {
                System.out.println("LifeWell: точка не ближе " + GOLD_MINE_BUILDING_DISTANCE
                        + " px к зданиям не найдена, колодец " + (i + 1) + " пропущен");
                return;
            }
            BuildingLifeWell well = new BuildingLifeWell(
                    center[0] - BuildingLifeWell.DEFAULT_WIDTH / 2,
                    center[1] - BuildingLifeWell.DEFAULT_HEIGHT / 2);
            well.setFraction(NEUTRAL_FRACTION);
            units.add(well);
        }
    }

    // Размещает BALLISTA_COUNT нейтральных баллист — по тому же правилу зазора,
    // что шахты и колодцы, и после них: баллиста обходит ядра, башни, шахты,
    // колодцы и поставленные до неё баллисты.
    void PlaceBallistas(Random random)
    {
        for (int i = 0; i < rules.getNeutralCount(2); i++)
        {
            int[] center = FindNeutralBuildingCenter(random, BuildingBallista.DEFAULT_WIDTH,
                    BuildingBallista.DEFAULT_HEIGHT, GOLD_MINE_BUILDING_DISTANCE);
            if (center == null)
            {
                System.out.println("Ballista: точка не ближе " + GOLD_MINE_BUILDING_DISTANCE
                        + " px к зданиям не найдена, баллиста " + (i + 1) + " пропущена");
                return;
            }
            BuildingBallista ballista = new BuildingBallista(
                    center[0] - BuildingBallista.DEFAULT_WIDTH / 2,
                    center[1] - BuildingBallista.DEFAULT_HEIGHT / 2);
            ballista.setFraction(NEUTRAL_FRACTION);
            units.add(ballista);
        }
    }

    // Размещает MEDICAL_TENT_COUNT нейтральных палаток — по тому же правилу зазора,
    // что шахты, колодцы и баллисты, и после них: палатка обходит ядра, башни, шахты,
    // колодцы, баллисты и поставленные до неё палатки.
    void PlaceMedicalTents(Random random)
    {
        for (int i = 0; i < rules.getNeutralCount(3); i++)
        {
            int[] center = FindNeutralBuildingCenter(random, BuildingMedicalTent.DEFAULT_WIDTH,
                    BuildingMedicalTent.DEFAULT_HEIGHT, GOLD_MINE_BUILDING_DISTANCE);
            if (center == null)
            {
                System.out.println("MedicalTent: точка не ближе " + GOLD_MINE_BUILDING_DISTANCE
                        + " px к зданиям не найдена, палатка " + (i + 1) + " пропущена");
                return;
            }
            BuildingMedicalTent tent = new BuildingMedicalTent(
                    center[0] - BuildingMedicalTent.DEFAULT_WIDTH / 2,
                    center[1] - BuildingMedicalTent.DEFAULT_HEIGHT / 2);
            tent.setFraction(NEUTRAL_FRACTION);
            units.add(tent);
        }
    }

    // Размещает OUTPOST_COUNT нейтральных аванпостов — по тому же правилу зазора,
    // что шахты, колодцы, баллисты и палатки, и после них: аванпост обходит ядра, башни,
    // шахты, колодцы, баллисты, палатки и поставленные до него аванпосты.
    void PlaceOutposts(Random random)
    {
        for (int i = 0; i < rules.getNeutralCount(4); i++)
        {
            int[] center = FindNeutralBuildingCenter(random, BuildingOutpost.DEFAULT_WIDTH,
                    BuildingOutpost.DEFAULT_HEIGHT, GOLD_MINE_BUILDING_DISTANCE);
            if (center == null)
            {
                System.out.println("Outpost: точка не ближе " + GOLD_MINE_BUILDING_DISTANCE
                        + " px к зданиям не найдена, аванпост " + (i + 1) + " пропущен");
                return;
            }
            BuildingOutpost outpost = new BuildingOutpost(
                    center[0] - BuildingOutpost.DEFAULT_WIDTH / 2,
                    center[1] - BuildingOutpost.DEFAULT_HEIGHT / 2);
            outpost.setFraction(NEUTRAL_FRACTION);
            units.add(outpost);
        }
    }

    // Размещает ENGINEERS_WORKSHOP_COUNT нейтральных мастерских — по тому же правилу зазора,
    // что шахты, колодцы, баллисты, палатки и аванпосты, и после них: мастерская обходит
    // ядра, башни, шахты, колодцы, баллисты, палатки, аванпосты и поставленные до неё мастерские.
    void PlaceEngineersWorkshops(Random random)
    {
        for (int i = 0; i < rules.getNeutralCount(5); i++)
        {
            int[] center = FindNeutralBuildingCenter(random, BuildingEngineersWorkshop.DEFAULT_WIDTH,
                    BuildingEngineersWorkshop.DEFAULT_HEIGHT, GOLD_MINE_BUILDING_DISTANCE);
            if (center == null)
            {
                System.out.println("EngineersWorkshop: точка не ближе " + GOLD_MINE_BUILDING_DISTANCE
                        + " px к зданиям не найдена, мастерская " + (i + 1) + " пропущена");
                return;
            }
            BuildingEngineersWorkshop workshop = new BuildingEngineersWorkshop(
                    center[0] - BuildingEngineersWorkshop.DEFAULT_WIDTH / 2,
                    center[1] - BuildingEngineersWorkshop.DEFAULT_HEIGHT / 2);
            workshop.setFraction(NEUTRAL_FRACTION);
            units.add(workshop);
        }
    }

    // Размещает CANNON_COUNT нейтральных пушек — по тому же правилу зазора, что и остальные
    // нейтральные здания, и после них: пушка обходит все уже поставленные здания.
    void PlaceCannons(Random random)
    {
        for (int i = 0; i < rules.getNeutralCount(6); i++)
        {
            int[] center = FindNeutralBuildingCenter(random, BuildingCannon.DEFAULT_WIDTH,
                    BuildingCannon.DEFAULT_HEIGHT, GOLD_MINE_BUILDING_DISTANCE);
            if (center == null)
            {
                System.out.println("Cannon: точка не ближе " + GOLD_MINE_BUILDING_DISTANCE
                        + " px к зданиям не найдена, пушка " + (i + 1) + " пропущена");
                return;
            }
            BuildingCannon cannon = new BuildingCannon(
                    center[0] - BuildingCannon.DEFAULT_WIDTH / 2,
                    center[1] - BuildingCannon.DEFAULT_HEIGHT / 2);
            cannon.setFraction(NEUTRAL_FRACTION);
            units.add(cannon);
        }
    }

    // Случайная точка карты, где центр нейтрального здания держит зазор minDistance от
    // всех зданий; половина размера отступается от границ, чтобы спрайт целиком остался
    // в мире. Если случайных попыток не хватило, точка ищется перебором сетки. Иначе null.
    private int[] FindNeutralBuildingCenter(Random random, int width, int height, int minDistance)
    {
        int halfWidth = width / 2;
        int halfHeight = height / 2;
        int minX = worldLeft + halfWidth;
        int maxX = worldRight - halfWidth;
        int minY = worldBottom + halfHeight;
        int maxY = worldTop - halfHeight;
        int spanX = Math.max(1, maxX - minX + 1);
        int spanY = Math.max(1, maxY - minY + 1);

        for (int attempt = 0; attempt < MAX_CORE_PLACEMENT_ATTEMPTS; attempt++)
        {
            int centerX = minX + random.nextInt(spanX);
            int centerY = minY + random.nextInt(spanY);
            if (IsBuildingSpotFree(centerX, centerY, minDistance))
            {
                return new int[]{centerX, centerY};
            }
        }
        for (int x = minX; x <= maxX; x += GOLD_MINE_GRID_STEP)
        {
            for (int y = minY; y <= maxY; y += GOLD_MINE_GRID_STEP)
            {
                if (IsBuildingSpotFree(x, y, minDistance))
                {
                    return new int[]{x, y};
                }
            }
        }
        return null;
    }

    // Центр здания не ближе minDistance к центру любого живого здания. Сторона не важна
    // — в отличие от башенного зазора (IsBuildingClearanceKept), который смотрит только
    // на чужие здания.
    private boolean IsBuildingSpotFree(int centerX, int centerY, int minDistance)
    {
        int minDistanceSquared = minDistance * minDistance;
        for (PlacedObject object : units)
        {
            if (!(object instanceof BattleBuildingCommon) || object.IsDead())
            {
                continue;
            }
            BattleBuildingCommon building = (BattleBuildingCommon) object;
            int dx = centerX - (building.getX() + building.getWidth() / 2);
            int dy = centerY - (building.getY() + building.getHeight() / 2);
            if (dx * dx + dy * dy < minDistanceSquared)
            {
                return false;
            }
        }
        return true;
    }

    // Игровая логика лагерей варваров: пережившие CAMP_TRANSFORM_TIME превращаются
    // в ядра, затем идёт отсчёт до следующего спавна. Вызывается из Update мира.
    void UpdateBarbarianCamps()
    {
        if (!rules.hasBarbarians())
        {
            return;
        }
        // Обход с конца: превращённый лагерь удаляется из списка, а ядро встаёт
        // на его место — прямой обход в Update сменил бы индексы на ходу.
        for (int i = units.size() - 1; i >= 0; i--)
        {
            PlacedObject object = units.get(i);
            if (object instanceof BuildingBarbarianCamp && ((BuildingBarbarianCamp) object).IsTransformReady())
            {
                BuildingBarbarianCamp camp = (BuildingBarbarianCamp) object;
                BuildingCore core = TransformCampToCore(camp);
                units.remove(i);
                units.add(core);
                chronicle.CampBecameCore(camp, core, gameTimeSeconds);
                System.out.println("Camp: barbarian camp survived "
                        + BuildingBarbarianCamp.CAMP_TRANSFORM_TIME + " game seconds and became a core.");
            }
        }

        campSpawnTimer += Gdx.graphics.getDeltaTime() * gameSpeed;
        if (campSpawnTimer >= nextCampSpawnSeconds)
        {
            campSpawnTimer = 0f;
            nextCampSpawnSeconds = RollCampSpawnInterval(campRandom);
            SpawnBarbarianCamp();
        }
    }

    // Следующий интервал спавна бросается заново: от трёх до семи игровых минут.
    private float RollCampSpawnInterval(Random random)
    {
        return CAMP_SPAWN_MIN_SECONDS + random.nextFloat() * (CAMP_SPAWN_MAX_SECONDS - CAMP_SPAWN_MIN_SECONDS);
    }

    // Ставит лагерь в случайную точку с зазором от зданий. Если свободной точки
    // нет, цикл спавна просто пропускается: интервал уже сброшен.
    private void SpawnBarbarianCamp()
    {
        int[] center = FindCampCenter(campRandom);
        if (center == null)
        {
            return;
        }
        BuildingBarbarianCamp camp = new BuildingBarbarianCamp(
                center[0] - BuildingBarbarianCamp.DEFAULT_WIDTH / 2,
                center[1] - BuildingBarbarianCamp.DEFAULT_HEIGHT / 2);
        camp.setFraction(NEUTRAL_FRACTION);
        units.add(camp);
        chronicle.CampSpawned(camp, gameTimeSeconds);
        System.out.println("Camp: added barbarian camp at (" + center[0] + ", " + center[1] + ").");
    }

    // Случайная точка карты, где центр лагеря держит зазор CAMP_BUILDING_DISTANCE
    // от всех живых зданий; половина размера отступается от границ мира.
    private int[] FindCampCenter(Random random)
    {
        int halfWidth = BuildingBarbarianCamp.DEFAULT_WIDTH / 2;
        int halfHeight = BuildingBarbarianCamp.DEFAULT_HEIGHT / 2;
        int minX = worldLeft + halfWidth;
        int maxX = worldRight - halfWidth;
        int minY = worldBottom + halfHeight;
        int maxY = worldTop - halfHeight;
        int spanX = Math.max(1, maxX - minX + 1);
        int spanY = Math.max(1, maxY - minY + 1);

        for (int attempt = 0; attempt < MAX_CORE_PLACEMENT_ATTEMPTS; attempt++)
        {
            int centerX = minX + random.nextInt(spanX);
            int centerY = minY + random.nextInt(spanY);
            if (IsBuildingSpotFree(centerX, centerY, CAMP_BUILDING_DISTANCE))
            {
                return new int[]{centerX, centerY};
            }
        }
        return null;
    }

    // Превращает лагерь в полноценное ядро фракции варваров на его месте:
    // вписанная стратегия (юниты не учатся), стартовое золото BARBARIAN_START_GOLD
    // и цвет из заранее заложенной палитры.
    private BuildingCore TransformCampToCore(BuildingBarbarianCamp camp)
    {
        int centerX = camp.getX() + camp.getWidth() / 2;
        int centerY = camp.getY() + camp.getHeight() / 2;
        BuildingCore core = new BuildingCore(
                centerX - BuildingCore.DEFAULT_WIDTH / 2,
                centerY - BuildingCore.DEFAULT_HEIGHT / 2);
        core.setFraction(new Fraction(BARBARIAN_FRACTION_NAME, FindFreeBarbarianColor(), null));
        core.setScripted(true);
        core.setGold(BARBARIAN_START_GOLD);
        return core;
    }

    // Первый цвет палитры, который пока не занята ни одна живая фракция. Если
    // заняты все двадцать (маловероятно), возвращается первый цвет палитры.
    Color FindFreeBarbarianColor()
    {
        for (Color candidate : BARBARIAN_COLOR_PALETTE)
        {
            boolean used = false;
            for (PlacedObject object : units)
            {
                if (!(object instanceof BattleObject) || object.IsDead())
                {
                    continue;
                }
                Fraction fraction = ((BattleObject) object).getFraction();
                if (fraction != null && fraction.getColor() != null && fraction.getColor().equals(candidate))
                {
                    used = true;
                    break;
                }
            }
            if (!used)
            {
                return candidate;
            }
        }
        return BARBARIAN_COLOR_PALETTE[0];
    }

    // Каталог сохранений, подменённый тестом (null — обычный ~/.WeightsOfWar/saves).
    private static String savesDirectoryOverride = null;

    // Генератор случайных чисел для выбора донорского ранга при загрузке.
    // Подменяется тестами для детерминированной проверки распределения.
    private static Random donorRandom = new Random();

    // Возвращает абсолютный путь к каталогу сохранений (общий для GUI и headless-режимов).
    private static String DefaultSavesDirectory()
    {
        if (savesDirectoryOverride != null) return savesDirectoryOverride;
        return System.getProperty("user.home") + File.separator + ".WeightsOfWar" + File.separator + "saves";
    }

    private String SavesDirectory()
    {
        return networkDirectory != null ? networkDirectory : DefaultSavesDirectory();
    }

    // Подменяет каталог сохранений: тесты и замеры не должны затирать прогресс игрока.
    static void SetSavesDirectoryForTests(String path)
    {
        savesDirectoryOverride = path;
    }

    // Подменяет генератор случайных чисел для выбора донорского ранга.
    static void SetDonorRandomForTests(Random random)
    {
        donorRandom = random != null ? random : new Random();
    }

    // Загружает сохранённые нейросети из каталога сохранений во все ядра фракций.
    // Каждое не-вписанное ядро независимо выбирает донорский ранг (1/2/3) с вероятностями
    // 65/30/15 (нормализуется при меньшем числе доступных рангов). Для каждого типа юнитов
    // загружается сеть из выбранного ранга; если её нет — подстановка из следующего доступного ранга.
    void LoadSavedNeuroNets()
    {
        if (!networkLoading) return;
        String dir = donorDirectory != null ? donorDirectory : SavesDirectory();

        // Определяем доступные ранги (те, у которых есть хотя бы один файл)
        List<Integer> availableRanks = new ArrayList<>();
        String[] baseNames = {"Swordman", "Archer", "Shieldman", "Priest", "Scout"};

        for (int rank = 1; rank <= 3; rank++)
        {
            String suffix = rank == 1 ? "" : "_" + rank;
            boolean hasAnyFile = false;
            for (String baseName : baseNames)
            {
                File file = new File(dir, baseName + suffix + ".xml");
                if (file.exists())
                {
                    hasAnyFile = true;
                    break;
                }
            }
            if (hasAnyFile)
            {
                availableRanks.add(rank);
            }
        }

        if (availableRanks.isEmpty())
        {
            // Нет сохранений — все ядра получат случайные сети при первой волне
            return;
        }

        // Загружаем сети для каждого не-вписанного ядра
        for (PlacedObject object : units)
        {
            if (object instanceof BuildingCore)
            {
                BuildingCore core = (BuildingCore) object;
                if (!core.isScripted())
                {
                    // Выбираем ранг для этого ядра
                    int selectedRank = SelectDonorRank(availableRanks);

                    // Загружаем все 5 типов из выбранного ранга (с подстановкой)
                    NeuroNet[] nets = new NeuroNet[5];
                    for (int t = 0; t < baseNames.length; t++)
                    {
                        nets[t] = LoadNetWithFallback(dir, baseNames[t], selectedRank, availableRanks);
                    }

                    core.SetNeuroNets(nets[0], nets[1], nets[2], nets[3], nets[4]);
                }
            }
        }
    }

    // Выбирает донорский ранг с вероятностями 65/30/15 (нормализуется при 1-2 рангах).
    private int SelectDonorRank(List<Integer> availableRanks)
    {
        int n = availableRanks.size();
        double roll = donorRandom.nextDouble();

        if (n == 1)
        {
            return availableRanks.get(0);
        }
        if (n == 2)
        {
            // 65/35 split
            return roll < 0.65 ? availableRanks.get(0) : availableRanks.get(1);
        }
        // 65/30/15
        if (roll < 0.65)
        {
            return availableRanks.get(0);
        }
        if (roll < 0.95)
        {
            return availableRanks.get(1);
        }
        return availableRanks.get(2);
    }

    // Загружает нейросеть заданного типа из выбранного ранга; если её нет — пробует остальные доступные ранги.
    private NeuroNet LoadNetWithFallback(String dir, String baseName, int selectedRank, List<Integer> availableRanks)
    {
        // Пробуем выбранный ранг
        String suffix = selectedRank == 1 ? "" : "_" + selectedRank;
        NeuroNet net = LoadNetIfExists(dir + File.separator + baseName + suffix + ".xml");
        if (net != null)
        {
            return net;
        }

        // Пробуем остальные доступные ранги в порядке возрастания
        for (Integer rank : availableRanks)
        {
            if (rank == selectedRank)
            {
                continue;
            }
            suffix = rank == 1 ? "" : "_" + rank;
            net = LoadNetIfExists(dir + File.separator + baseName + suffix + ".xml");
            if (net != null)
            {
                return net;
            }
        }

        return null;
    }

    // Загружает нейросеть из файла, если он существует; иначе возвращает null.
    private NeuroNet LoadNetIfExists(String path)
    {
        File file = new File(path);
        if (!file.exists())
        {
            return null;
        }

        NeuroNet net = new NeuroNet();
        if (net.LoadFromFile(path))
        {
            return net;
        }
        // Версия файла устарела — сеть останется пустой и создастся случайно при первой волне.
        return null;
    }

    // Добавляет объект в мир (например, юнит, произведённый зданием).
    public void AddUnit(PlacedObject unit)
    {
        if (unit != null)
        {
            if (unit instanceof BattleUnitCommon) ((BattleUnitCommon) unit).AttachToWorld(this);
            units.add(unit);
        }
    }

    // Возвращает список всех размещённых объектов мира.
    public ArrayList<PlacedObject> GetUnits()
    {
        return units;
    }

    public void RecordUnitResult(BattleUnitCommon unit)
    {
        if (!training.isIncludeCompletedUnits() || unit.IsScripted()) return;
        for (PlacedObject object : units)
        {
            if (object instanceof BuildingCore && ((BuildingCore) object).getFraction() == unit.getFraction())
            {
                ((BuildingCore) object).RecordCompletedUnit(unit);
                return;
            }
        }
    }

    // Немедленно перестраивает сетку тумана войны (используется при инициализации и в тестах).
    public void UpdateFogOfWar()
    {
        fogOfWar.Rebuild(units);
    }

    // Возвращает true, если объект видим заданной фракции (находится в её сетке тумана войны).
    public boolean IsVisible(Fraction fraction, PlacedObject object)
    {
        return fogOfWar.IsVisible(fraction, object);
    }

    // Возвращает случайного живого юнита с нейросетью (или null, если таких нет).
    private BattleUnitCommon PickRandomUnit()
    {
        ArrayList<BattleUnitCommon> aliveUnits = new ArrayList<BattleUnitCommon>();
        for (PlacedObject object : units)
        {
            if (object instanceof BattleUnitCommon && !object.IsDead() && ((BattleUnitCommon) object).getNeuroNet() != null)
            {
                aliveUnits.add((BattleUnitCommon) object);
            }
        }
        if (aliveUnits.isEmpty())
        {
            return null;
        }
        return aliveUnits.get((int) (Math.random() * aliveUnits.size()));
    }

    // Возвращает имена сенсоров юнита (в порядке входных нейронов).
    private ArrayList<String> GetSensorNames(BattleUnitCommon unit)
    {
        ArrayList<String> names = new ArrayList<String>();
        for (SensorCommon sensor : unit.CreateSensors())
        {
            names.add(sensor.GetName());
        }
        return names;
    }

    // Удаляет старые файлы логов, если их больше 100 (оставляет 100 самых свежих).
    private void CleanupNeuroLogs()
    {
        File dir = new File("neuro_logs");
        if (!dir.exists() || !dir.isDirectory())
        {
            return;
        }
        File[] files = dir.listFiles();
        if (files == null || files.length <= 100)
        {
            return;
        }
        // Сортируем по времени изменения (старые первыми).
        Arrays.sort(files, new Comparator<File>()
        {
            @Override
            public int compare(File a, File b)
            {
                return Long.compare(a.lastModified(), b.lastModified());
            }
        });
        // Удаляем самые старые, оставляя 100 самых свежих.
        int toDelete = files.length - 100;
        for (int i = 0; i < toDelete; i++)
        {
            files[i].delete();
        }
    }

    // Формирует имя файла лога нейросети по текущей дате и времени.
    private String BuildNeuroLogFileName()
    {
        File dir = new File("neuro_logs");
        if (!dir.exists())
        {
            dir.mkdirs();
        }
        SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd_HH-mm-ss");
        return "neuro_logs/neuro_" + format.format(new Date()) + ".xml";
    }

    public void Update()
    {
        // Игра завершена или поставлена на паузу — мир больше не обновляется. Пауза
        // останавливает ровно симуляцию: камера, выбор и очередь приказов живут
        // вне этого метода и продолжают работать, поэтому снятая пауза продолжает
        // тот же бой, а не начинает новый.
        if (gameOver || paused)
        {
            return;
        }

        // Обновление тумана войны раз в FOG_UPDATE_INTERVAL секунд (по реальному времени).
        fogTimer += Gdx.graphics.getDeltaTime();
        if (fogTimer >= FOG_UPDATE_INTERVAL)
        {
            fogTimer -= FOG_UPDATE_INTERVAL;
            fogOfWar.Rebuild(units);
        }

        // Логирование нейросети раз в NEURO_LOG_INTERVAL секунд.
        neuroLogTimer += Gdx.graphics.getDeltaTime();
        if (neuroLogTimer >= NEURO_LOG_INTERVAL)
        {
            neuroLogTimer -= NEURO_LOG_INTERVAL;
            BattleUnitCommon unit = PickRandomUnit();
            if (unit != null)
            {
                CleanupNeuroLogs();
                NeuroNet.ScheduleLogging(unit.getNeuroNet(), BuildNeuroLogFileName(), unit.GetClassName(), GetSensorNames(unit), CommandThink.GetCommandNames());
            }
        }

        // Снимок численностей протухает раз в тик: ядра, обновляемые ниже, должны
        // играть против одного рейтинга, а не против списка, который меняется на
        // глазах у того, кто спросил первым.
        waveCostsValid = false;
        // Цикл по индексу, чтобы здания могли добавлять юнитов прямо во время
        // обновления без ConcurrentModificationException.
        for (int i = 0; i < units.size(); i++)
            units.get(i).Update(this);

        // Превращения лагерей и спавн новых — отдельным проходом, вне цикла обновления.
        UpdateBarbarianCamps();

        // Летопись пишется после всех изменений тика: переходы вида «здание перешло и
        // восстановило прочность» живут между снимками, а не внутри кадра, и скан в
        // середине цикла увидел бы разрушение там, где бойцы сменили флаг.
        gameTimeSeconds += Gdx.graphics.getDeltaTime() * gameSpeed;
        chronicle.Scan(units, gameTimeSeconds);

        // Застой списывается раз в поколение — у мира, который владеет временем, а не у
        // каждого ядра. Раньше CheckUnitsStagnation звался из ProduceUnits всех четырёх
        // ядер: одна генерация стоила четыре волны, и STAGNATION_WAVES=10 значило ~2.5.
        AdvanceStagnationOncePerGeneration(GetMaxGeneration());
        // Варвары — внешняя угроза, а не участники соревнования исходных команд.
        if (CheckGameOver())
        {
            gameOver = true;
            winnerFraction = FindWinnerFraction();
            System.out.println("Game over.");
            FinishChronicle();
        }
        // Завершение игры по лимиту поколений (для headless-прогонов).
        else if (maxGenerations > 0 && IsGenerationLimitReached())
        {
            gameOver = true;
            winnerFraction = FindWinnerByFitness();
            System.out.println("Game over (generation limit " + maxGenerations + " reached).");
            FinishChronicle();
        }
        else if (timeLimitSeconds > 0 && GetGameSeconds() >= timeLimitSeconds)
        {
            gameOver = true;
            winnerFraction = FindWinnerByFitness();
            System.out.println("Game over (time limit " + (int) timeLimitSeconds + " s reached).");
            FinishChronicle();
        }
    }

    // Заканчивает летопись и выгружает её на диск. Между кончиной последнего ядра и
    // выгрузкой проходит не больше тика: ниже по стеку мир уже не обновляется, и
    // второго шанса записать итог не будет.
    private void FinishChronicle()
    {
        chronicle.Close(winnerFraction, gameTimeSeconds);
        ChronicleWriter.Write(chronicle, gameNumber);
    }

    // Находит ближайшего живого врага (объекта другой фракции), видимого фракции юнита
    // через туман войны (совместное зрение фракции). Возвращает null, если таких врагов нет.
    public BattleObject FindNearestEnemy(BattleUnitCommon unit)
    {
        BattleObject nearest = null;
        float nearestDistance = Float.MAX_VALUE;
        for (PlacedObject object : units)
        {
            if (object == unit || !(object instanceof BattleObject) || object.IsDead())
            {
                continue;
            }
            BattleObject candidate = (BattleObject) object;
            // Пропускаем союзников (та же фракция) и объекты без фракции.
            if (unit.getFraction() == null || candidate.getFraction() == null || !unit.IsEnemy(candidate))
            {
                continue;
            }
            // Пропускаем врагов, не видимых фракции юнита (туман войны).
            if (!fogOfWar.IsVisible(unit.getFraction(), candidate))
            {
                continue;
            }
            float distance = unit.GetDistance(candidate);
            if (distance < nearestDistance)
            {
                nearestDistance = distance;
                nearest = candidate;
            }
        }
        return nearest;
    }

    // Находит ближайшего живого врага, видимого фракции, если до него не дальше radius.
    // Нужен прерыванию приказа: враг в радиусе удара важнее выбранного курса. Отдельный
    // метод, а не FindNearestEnemy, потому что тот обходит весь мир и возвращает дальнего.
    public BattleObject FindNearestEnemyWithin(BattleUnitCommon unit, int radius)
    {
        BattleObject nearest = null;
        float nearestDistance = radius;
        for (PlacedObject object : units)
        {
            if (object == unit || !(object instanceof BattleObject) || object.IsDead())
            {
                continue;
            }
            BattleObject candidate = (BattleObject) object;
            if (unit.getFraction() == null || candidate.getFraction() == null || !unit.IsEnemy(candidate))
            {
                continue;
            }
            if (!fogOfWar.IsVisible(unit.getFraction(), candidate))
            {
                continue;
            }
            float distance = unit.GetDistance(candidate);
            if (distance <= nearestDistance)
            {
                nearestDistance = distance;
                nearest = candidate;
            }
        }
        return nearest;
    }

    // Находит ближайшее живое здание противника (другой фракции), видимое фракции юнита.
    // Возвращает null, если таких зданий нет.
    public BattleBuildingCommon FindNearestEnemyBuilding(BattleUnitCommon unit)
    {
        BattleBuildingCommon nearest = null;
        float nearestDistance = Float.MAX_VALUE;
        for (PlacedObject object : units)
        {
            if (object == unit || !(object instanceof BattleBuildingCommon) || object.IsDead())
            {
                continue;
            }
            BattleBuildingCommon candidate = (BattleBuildingCommon) object;
            // Пропускаем союзников (та же фракция) и объекты без фракции.
            if (unit.getFraction() == null || candidate.getFraction() == null || !unit.IsEnemy(candidate))
            {
                continue;
            }
            // Пропускаем здания, не видимые фракции юнита (туман войны).
            if (!fogOfWar.IsVisible(unit.getFraction(), candidate))
            {
                continue;
            }
            float distance = unit.GetDistance(candidate);
            if (distance < nearestDistance)
            {
                nearestDistance = distance;
                nearest = candidate;
            }
        }
        return nearest;
    }

    // Находит живое ядро (BuildingCore) своей фракции для заданного боевого объекта.
    // Возвращает null, если своего ядра нет.
    public BattleBuildingCommon FindOwnCore(BattleObject unit)
    {
        return FindLivingCore(unit.getFraction());
    }

    // Живое ядро указанной фракции (null — фракции нет или ядро разрушено).
    private BuildingCore FindLivingCore(Fraction fraction)
    {
        if (fraction == null)
        {
            return null;
        }
        for (PlacedObject object : units)
        {
            if (object instanceof BuildingCore && !object.IsDead())
            {
                BuildingCore building = (BuildingCore) object;
                if (building.getFraction() == fraction)
                {
                    return building;
                }
            }
        }
        return null;
    }

    // Золото, которое это ядро заплатит за следующую волну: базовая WAVE_COST со
    // скидкой тем, у кого меньше всех живых юнитов, и штрафом тем, у кого их больше
    // всех. Ранги берутся по уникальным численностям, поэтому равные фракции занимают
    // одну ступень и платят одинаково. Ответ — снимок на тик мира (см. Update).
    public int GetWaveCost(Fraction fraction)
    {
        if (fraction == null)
        {
            return BuildingCore.WAVE_COST;
        }
        if (!waveCostsValid)
        {
            RebuildWaveCosts();
            waveCostsValid = true;
        }
        Integer cost = waveCosts.get(fraction);
        return cost == null ? BuildingCore.WAVE_COST : cost;
    }

    // Пересчитывает цену волны по всем фракциям, способным произвести волну.
    private void RebuildWaveCosts()
    {
        waveCosts.clear();

        // В ранге только фракции с живым ядром: без ядра волну не выпускать, а её
        // остаток войска не должен занимать верх таблицы и тянуть живых вниз.
        ArrayList<Fraction> ranked = new ArrayList<Fraction>();
        HashMap<Fraction, Integer> unitCounts = new HashMap<Fraction, Integer>();
        for (PlacedObject object : units)
        {
            if (object.IsDead() || !(object instanceof BattleObject))
            {
                continue;
            }
            Fraction fraction = ((BattleObject) object).getFraction();
            if (fraction == null)
            {
                continue;
            }
            // Здания в численность не входят: фракция без юнитов остаётся слабейшей,
            // даже если у неё целы башня и шахты.
            if (object instanceof BuildingCore)
            {
                if (!ranked.contains(fraction))
                {
                    ranked.add(fraction);
                }
            }
            else if (object instanceof BattleUnitCommon)
            {
                Integer count = unitCounts.get(fraction);
                unitCounts.put(fraction, count == null ? 1 : count + 1);
            }
        }

        // Ступени — уникальные численности по возрастанию. Фракция на ступени i из k
        // платит по той стороне, к которой она ближе: снизу скидка, сверху штраф, а
        // ровно посередине (i == k-1-i) цена не меняется. Отсюда: одна ступень на
        // всех — патч молчит; три ступени — средняя остаётся базовой.
        ArrayList<Integer> tiers = new ArrayList<Integer>();
        for (Fraction fraction : ranked)
        {
            int count = PopulationOf(fraction, unitCounts);
            if (!tiers.contains(count))
            {
                tiers.add(count);
            }
        }
        tiers.sort(null);

        for (Fraction fraction : ranked)
        {
            int fromBottom = tiers.indexOf(PopulationOf(fraction, unitCounts));
            int fromTop = tiers.size() - 1 - fromBottom;
            int cost;
            if (fromBottom == fromTop)
            {
                cost = BuildingCore.WAVE_COST;
            }
            else if (fromBottom < fromTop)
            {
                cost = WaveDiscountByRankFromBottom(fromBottom);
            }
            else
            {
                cost = WavePenaltyByRankFromTop(fromTop);
            }
            waveCosts.put(fraction, cost);
        }
    }

    // Живые юниты фракции; у фракции с живым ядром, но без юнитов, — ноль.
    private static int PopulationOf(Fraction fraction, HashMap<Fraction, Integer> unitCounts)
    {
        Integer count = unitCounts.get(fraction);
        return count == null ? 0 : count;
    }

    // Скидка ступени, отсчитанной снизу: 0 → −20%, 1 → −10%, глубже скидок нет.
    private static int WaveDiscountByRankFromBottom(int rank)
    {
        if (rank == 0)
        {
            return BuildingCore.WAVE_COST_DISCOUNT_LAST;
        }
        if (rank == 1)
        {
            return BuildingCore.WAVE_COST_DISCOUNT_SECOND_LAST;
        }
        return BuildingCore.WAVE_COST;
    }

    // Штраф ступени, отсчитанной сверху: 0 → +50%, 1 → +25%, глубже штрафов нет.
    private static int WavePenaltyByRankFromTop(int rank)
    {
        if (rank == 0)
        {
            return BuildingCore.WAVE_COST_PENALTY_TOP;
        }
        if (rank == 1)
        {
            return BuildingCore.WAVE_COST_PENALTY_SECOND_TOP;
        }
        return BuildingCore.WAVE_COST;
    }

    // Начисляет золото живому ядру фракции. Своего или живого ядра нет — начисления нет:
    // так шахта захваченной фракции без ядра перестаёт кормить, а не копит «в никуда».
    public void CreditGoldToCore(Fraction fraction, int amount)
    {
        if (amount <= 0)
        {
            return;
        }
        BuildingCore core = FindLivingCore(fraction);
        if (core != null)
        {
            core.addGold(amount);
        }
    }

    // Начисляет золото ядру фракции убийцы за уничтожение вражеского объекта.
    // Золото получает ядро (не башня): убийства башней золота не дают, награда
    // только за добывание юнитом. Награда уходит живому ядру той же фракции,
    // что и убийца; если своего ядра нет — начисления нет.
    public void CreditKillGold(BattleUnitCommon killer, int amount)
    {
        CreditGoldToCore(killer.getFraction(), amount);
    }

    // Здание сменило владельца: новым союзникам штурм больше не нужен. Команда атаки
    // срывается сама, когда до неё доходит очередь, но до своего кадра юнит стоял бы с
    // приказом «атакуй своего» — панель и сенсоры показывали бы цель, которую бить
    // нельзя. Поэтому приказы снимаются в том же кадре, где случилось переподчинение.
    public void ReleaseOrdersAgainst(BattleObject building)
    {
        for (PlacedObject object : units)
        {
            if (!(object instanceof BattleUnitCommon) || object.IsDead())
            {
                continue;
            }
            BattleUnitCommon unit = (BattleUnitCommon) object;
            if (!unit.IsEnemy(building))
            {
                unit.DropOrdersTargeting(building);
            }
        }
    }

    // Возвращает true, если сторожевая башня заданной фракции разрушена.
    // Если башни этой фракции нет — возвращает false (штраф не применяется).
    public boolean IsTowerDestroyed(Fraction fraction)
    {
        for (PlacedObject object : units)
        {
            if (object instanceof BuildingTower && ((BuildingTower) object).getFraction() == fraction)
            {
                return object.IsDead();
            }
        }
        return false;
    }

    // Находит ближайшего живого врага, расположенного выше (Y больше) заданного объекта.
    // Возвращает null, если такого врага нет.
    public BattleObject FindNearestEnemyUp(BattleObject object, int sightRange_in)
    {
        BattleObject nearest = null;
        float nearestDistance = Float.MAX_VALUE;
        for (PlacedObject unit : units)
        {
            BattleObject candidate = FindCandidate(object, unit, sightRange_in);
            if (candidate == null)
            {
                continue;
            }
            // Враг должен находиться выше (большая Y-координата).
            if (candidate.getY() <= object.getY())
            {
                continue;
            }
            float distance = object.GetDistance(candidate);
            if (distance < nearestDistance)
            {
                nearestDistance = distance;
                nearest = candidate;
            }
        }
        return nearest;
    }

    // Находит ближайшего живого врага, расположенного справа (X больше) заданного объекта.
    // Возвращает null, если такого врага нет.
    public BattleObject FindNearestEnemyRight(BattleObject object, int sightRange_in)
    {
        BattleObject nearest = null;
        float nearestDistance = Float.MAX_VALUE;
        for (PlacedObject unit : units)
        {
            BattleObject candidate = FindCandidate(object, unit, sightRange_in);
            if (candidate == null)
            {
                continue;
            }
            // Враг должен находиться справа (большая X-координата).
            if (candidate.getX() <= object.getX())
            {
                continue;
            }
            float distance = object.GetDistance(candidate);
            if (distance < nearestDistance)
            {
                nearestDistance = distance;
                nearest = candidate;
            }
        }
        return nearest;
    }

    // Находит ближайшего живого врага, расположенного ниже (Y меньше) заданного объекта.
    // Возвращает null, если такого врага нет.
    public BattleObject FindNearestEnemyDown(BattleObject object, int sightRange_in)
    {
        BattleObject nearest = null;
        float nearestDistance = Float.MAX_VALUE;

        for (PlacedObject unit : units)
        {
            BattleObject candidate = FindCandidate(object, unit, sightRange_in);
            if (candidate == null)
            {
                continue;
            }
            // Враг должен находиться ниже (меньшая Y-координата).
            if (candidate.getY() >= object.getY())
            {
                continue;
            }
            float distance = object.GetDistance(candidate);
            if (distance < nearestDistance)
            {
                nearestDistance = distance;
                nearest = candidate;
            }
        }
        return nearest;
    }

    // Находит ближайшего живого врага, расположенного слева (X меньше) заданного объекта.
    // Возвращает null, если такого врага нет.
    public BattleObject FindNearestEnemyLeft(BattleObject object, int sightRange_in)
    {
        BattleObject nearest = null;
        float nearestDistance = Float.MAX_VALUE;

        for (PlacedObject unit : units)
        {
            BattleObject candidate = FindCandidate(object, unit, sightRange_in);
            if (candidate == null)
            {
                continue;
            }
            // Враг должен находиться слева (меньшая X-координата).
            if (candidate.getX() >= object.getX())
            {
                continue;
            }
            float distance = object.GetDistance(candidate);

            if (distance < nearestDistance)
            {
                nearestDistance = distance;
                nearest = candidate;
            }
        }

        return nearest;
    }

    // Возвращает количество живых врагов, расположенных выше (Y больше)
    // заданного объекта в пределах области видимости.
    public int CountEnemiesUp(BattleObject object, int sightRange_in)
    {
        int count = 0;
        for (PlacedObject unit : units)
        {
            BattleObject candidate = FindCandidate(object, unit, sightRange_in);
            if (candidate == null)
            {
                continue;
            }
            // Враг должен находиться выше (большая Y-координата).
            if (candidate.getY() > object.getY())
            {
                count++;
            }
        }
        return count;
    }

    // Возвращает количество живых врагов, расположенных ниже (Y меньше)
    // заданного объекта в пределах области видимости.
    public int CountEnemiesDown(BattleObject object, int sightRange_in)
    {
        int count = 0;
        for (PlacedObject unit : units)
        {
            BattleObject candidate = FindCandidate(object, unit, sightRange_in);
            if (candidate == null)
            {
                continue;
            }
            // Враг должен находиться ниже (меньшая Y-координата).
            if (candidate.getY() < object.getY())
            {
                count++;
            }
        }
        return count;
    }

    // Возвращает количество живых врагов, расположенных слева (X меньше)
    // заданного объекта в пределах области видимости.
    public int CountEnemiesLeft(BattleObject object, int sightRange_in)
    {
        int count = 0;
        for (PlacedObject unit : units)
        {
            BattleObject candidate = FindCandidate(object, unit, sightRange_in);
            if (candidate == null)
            {
                continue;
            }
            // Враг должен находиться слева (меньшая X-координата).
            if (candidate.getX() < object.getX())
            {
                count++;
            }
        }
        return count;
    }

    // Возвращает количество живых врагов, расположенных справа (X больше)
    // заданного объекта в пределах области видимости.
    public int CountEnemiesRight(BattleObject object, int sightRange_in)
    {
        int count = 0;
        for (PlacedObject unit : units)
        {
            BattleObject candidate = FindCandidate(object, unit, sightRange_in);
            if (candidate == null)
            {
                continue;
            }
            // Враг должен находиться справа (большая X-координата).
            if (candidate.getX() > object.getX())
            {
                count++;
            }
        }
        return count;
    }

    // Возвращает количество живых врагов (объектов другой фракции)
    // в радиусе обзора object (полный круг, без ограничения направления).
    public int CountEnemies(BattleObject object, int sightRange)
    {
        int count = 0;
        for (PlacedObject unit : units)
        {
            BattleObject candidate = FindCandidate(object, unit, sightRange);
            if (candidate == null)
            {
                continue;
            }
            // Точная проверка расстояния (круг, а не прямоугольник по осям).
            if (object.GetDistanceSquared(candidate) > sightRange * sightRange)
            {
                continue;
            }
            count++;
        }
        return count;
    }

    // Возвращает количество живых союзников, расположенных выше (Y больше)
    // заданного объекта в пределах области видимости.
    public int CountAlliesUp(BattleObject object, int sightRange_in)
    {
        int count = 0;
        for (PlacedObject unit : units)
        {
            BattleObject candidate = FindAllyCandidate(object, unit, sightRange_in);
            if (candidate == null)
            {
                continue;
            }
            // Союзник должен находиться выше (большая Y-координата).
            if (candidate.getY() > object.getY())
            {
                count++;
            }
        }
        return count;
    }

    // Возвращает количество живых союзников, расположенных ниже (Y меньше)
    // заданного объекта в пределах области видимости.
    public int CountAlliesDown(BattleObject object, int sightRange_in)
    {
        int count = 0;
        for (PlacedObject unit : units)
        {
            BattleObject candidate = FindAllyCandidate(object, unit, sightRange_in);
            if (candidate == null)
            {
                continue;
            }
            // Союзник должен находиться ниже (меньшая Y-координата).
            if (candidate.getY() < object.getY())
            {
                count++;
            }
        }
        return count;
    }

    // Возвращает количество живых союзников, расположенных слева (X меньше)
    // заданного объекта в пределах области видимости.
    public int CountAlliesLeft(BattleObject object, int sightRange_in)
    {
        int count = 0;
        for (PlacedObject unit : units)
        {
            BattleObject candidate = FindAllyCandidate(object, unit, sightRange_in);
            if (candidate == null)
            {
                continue;
            }
            // Союзник должен находиться слева (меньшая X-координата).
            if (candidate.getX() < object.getX())
            {
                count++;
            }
        }
        return count;
    }

    // Возвращает количество живых союзников, расположенных справа (X больше)
    // заданного объекта в пределах области видимости.
    public int CountAlliesRight(BattleObject object, int sightRange_in)
    {
        int count = 0;
        for (PlacedObject unit : units)
        {
            BattleObject candidate = FindAllyCandidate(object, unit, sightRange_in);
            if (candidate == null)
            {
                continue;
            }
            // Союзник должен находиться справа (большая X-координата).
            if (candidate.getX() > object.getX())
            {
                count++;
            }
        }
        return count;
    }

    // Сколько медицинских палаток принадлежит фракции. Нейтральные и чужие не считаются:
    // бонус регена — польза владельца, а не самого здания.
    public int CountOwnedMedicalTents(Fraction fraction)
    {
        int count = 0;
        for (PlacedObject object : units)
        {
            if (!(object instanceof BuildingMedicalTent))
            {
                continue;
            }
            BuildingMedicalTent tent = (BuildingMedicalTent) object;
            if (tent.IsOwned() && tent.getFraction() == fraction)
            {
                count++;
            }
        }
        return count;
    }

    // Множитель восстановления здоровья юнитов фракции: каждая её палатка добавляет
    // REGEN_BONUS_PER_TENT к стандартной регенерации, поэтому итог линейный по числу палаток.
    public float GetFactionRegenMultiplier(Fraction fraction)
    {
        return 1f + BuildingMedicalTent.REGEN_BONUS_PER_TENT * CountOwnedMedicalTents(fraction);
    }

    // Сколько мастерских инженера принадлежит фракции. Нейтральные и чужие не считаются:
    // реген зданий — польза владельца, а не самого здания.
    public int CountOwnedEngineersWorkshops(Fraction fraction)
    {
        int count = 0;
        for (PlacedObject object : units)
        {
            if (!(object instanceof BuildingEngineersWorkshop))
            {
                continue;
            }
            BuildingEngineersWorkshop workshop = (BuildingEngineersWorkshop) object;
            if (workshop.IsOwned() && workshop.getFraction() == fraction)
            {
                count++;
            }
        }
        return count;
    }

    // Скорость восстановления здоровья зданий фракции, HP в игровую секунду: каждая её
    // мастерская добавляет BUILDING_REGEN_PER_WORKSHOP, поэтому итог линейный по числу
    // мастерских. Без мастерских регена нет: здания чинятся только руками инженерной
    // мастерской, в отличие от юнитов, которые восстанавливаются и сами.
    public float GetFactionBuildingRegenPerSecond(Fraction fraction)
    {
        return BuildingEngineersWorkshop.BUILDING_REGEN_PER_WORKSHOP
                * CountOwnedEngineersWorkshops(fraction);
    }

    // Живые аванпосты, принадлежащие фракции: якорь спавна волны выбирается между ядром
    // и этим списком (BuildingCore.FindSpawnAnchor). Нейтральные и чужие не входят —
    // чужой аванпост спавнит волны чужой фракции.
    public ArrayList<BuildingOutpost> GetOwnedOutposts(Fraction fraction)
    {
        ArrayList<BuildingOutpost> outposts = new ArrayList<BuildingOutpost>();
        for (PlacedObject object : units)
        {
            if (!(object instanceof BuildingOutpost) || object.IsDead())
            {
                continue;
            }
            BuildingOutpost outpost = (BuildingOutpost) object;
            if (outpost.IsOwned() && outpost.getFraction() == fraction)
            {
                outposts.add(outpost);
            }
        }
        return outposts;
    }

    // Возвращает количество живых союзников (юнитов и зданий той же фракции)
    // в радиусе обзора object (полный круг, без ограничения направления).
    public int CountAllies(BattleObject object, int sightRange)
    {
        int count = 0;
        for (PlacedObject unit : units)
        {
            BattleObject candidate = FindAllyCandidate(object, unit, sightRange);
            if (candidate == null)
            {
                continue;
            }
            // Точная проверка расстояния (круг, а не прямоугольник по осям).
            if (object.GetDistanceSquared(candidate) > sightRange * sightRange)
            {
                continue;
            }
            count++;
        }
        return count;
    }

    // Возвращает живых союзных ЮНИТОВ в радиусе обзора object (точный круг, без
    // ограничения направления). Здания отсекаются: «случайный союзник» как цель
    // имеет смысл только для юнитов.
    //
    // Союзник определяется командой (IsEnemy → Team.AreEnemies), а не ссылкой на
    // фракцию — как во всём остальном бою. Туман войны не проверяется: FogOfWar
    // кладёт каждый объект своей фракции в её сетку вне зависимости от расстояния,
    // поэтому видимость союзника и так всегда истинна.
    public ArrayList<BattleUnitCommon> FindAlliesInRange(BattleObject object, int sightRange)
    {
        ArrayList<BattleUnitCommon> allies = new ArrayList<BattleUnitCommon>();
        for (PlacedObject unit : units)
        {
            BattleObject candidate = FindAllyCandidate(object, unit, sightRange);
            if (candidate == null || !(candidate instanceof BattleUnitCommon))
            {
                continue;
            }
            // Точная проверка расстояния (круг, а не прямоугольник по осям).
            if (object.GetDistanceSquared(candidate) > sightRange * sightRange)
            {
                continue;
            }
            allies.add((BattleUnitCommon) candidate);
        }
        return allies;
    }

    // Находит ближайшего живого союзника, расположенного выше (Y больше) заданного объекта.
    // Возвращает null, если такого союзника нет.
    public BattleObject FindNearestAllyUp(BattleObject object, int sightRange_in)
    {
        BattleObject nearest = null;
        float nearestDistance = Float.MAX_VALUE;
        for (PlacedObject unit : units)
        {
            BattleObject candidate = FindAllyCandidate(object, unit, sightRange_in);
            if (candidate == null)
            {
                continue;
            }
            // Союзник должен находиться выше (большая Y-координата).
            if (candidate.getY() <= object.getY())
            {
                continue;
            }
            float distance = object.GetDistance(candidate);
            if (distance < nearestDistance)
            {
                nearestDistance = distance;
                nearest = candidate;
            }
        }
        return nearest;
    }

    // Находит ближайшего живого союзника, расположенного справа (X больше) заданного объекта.
    // Возвращает null, если такого союзника нет.
    public BattleObject FindNearestAllyRight(BattleObject object, int sightRange_in)
    {
        BattleObject nearest = null;
        float nearestDistance = Float.MAX_VALUE;
        for (PlacedObject unit : units)
        {
            BattleObject candidate = FindAllyCandidate(object, unit, sightRange_in);
            if (candidate == null)
            {
                continue;
            }
            // Союзник должен находиться справа (большая X-координата).
            if (candidate.getX() <= object.getX())
            {
                continue;
            }
            float distance = object.GetDistance(candidate);
            if (distance < nearestDistance)
            {
                nearestDistance = distance;
                nearest = candidate;
            }
        }
        return nearest;
    }

    // Находит ближайшего живого союзника, расположенного ниже (Y меньше) заданного объекта.
    // Возвращает null, если такого союзника нет.
    public BattleObject FindNearestAllyDown(BattleObject object, int sightRange_in)
    {
        BattleObject nearest = null;
        float nearestDistance = Float.MAX_VALUE;
        for (PlacedObject unit : units)
        {
            BattleObject candidate = FindAllyCandidate(object, unit, sightRange_in);
            if (candidate == null)
            {
                continue;
            }
            // Союзник должен находиться ниже (меньшая Y-координата).
            if (candidate.getY() >= object.getY())
            {
                continue;
            }
            float distance = object.GetDistance(candidate);
            if (distance < nearestDistance)
            {
                nearestDistance = distance;
                nearest = candidate;
            }
        }
        return nearest;
    }

    // Находит ближайшего живого союзника, расположенного слева (X меньше) заданного объекта.
    // Возвращает null, если такого союзника нет.
    public BattleObject FindNearestAllyLeft(BattleObject object, int sightRange_in)
    {
        BattleObject nearest = null;
        float nearestDistance = Float.MAX_VALUE;
        for (PlacedObject unit : units)
        {
            BattleObject candidate = FindAllyCandidate(object, unit, sightRange_in);
            if (candidate == null)
            {
                continue;
            }
            // Союзник должен находиться слева (меньшая X-координата).
            if (candidate.getX() >= object.getX())
            {
                continue;
            }
            float distance = object.GetDistance(candidate);
            if (distance < nearestDistance)
            {
                nearestDistance = distance;
                nearest = candidate;
            }
        }
        return nearest;
    }

    // Находит самого раненого живого союзника фракции целителя (health < maxHealth)
    // в пределах range от целителя, у которого ещё меньше maxHealersPerTarget лечащих
    // жрецов. Целителем бывает юнит-жрец и здание-колодец, поэтому источник — любой
    // BattleObject. Возвращает null, если таких нет.
    public BattleUnitCommon FindMostWoundedAlly(BattleObject healer, int range, int maxHealersPerTarget)
    {
        BattleUnitCommon best = null;
        float bestRatio = Float.MAX_VALUE;
        for (PlacedObject object : units)
        {
            if (object == healer || !(object instanceof BattleUnitCommon) || object.IsDead())
            {
                continue;
            }
            BattleUnitCommon candidate = (BattleUnitCommon) object;
            // Пропускаем врагов (другая фракция) и объекты без фракции.
            if (healer.getFraction() == null || candidate.getFraction() == null || healer.IsEnemy(candidate))
            {
                continue;
            }
            // Союзник должен быть ранен (health < maxHealth).
            if (candidate.getHealth() >= candidate.getMaxHealth())
            {
                continue;
            }
            // Цель уже лечат достаточно жрецов — пропускаем.
            if (CountHealersOn(candidate) >= maxHealersPerTarget)
            {
                continue;
            }
            // Первичный фильтр по осям.
            if (Math.abs(healer.getX() - candidate.getX()) > range || Math.abs(healer.getY() - candidate.getY()) > range)
            {
                continue;
            }
            // Самый раненый — с наименьшим процентом здоровья.
            float ratio = (float) candidate.getHealth() / candidate.getMaxHealth();
            if (ratio < bestRatio)
            {
                bestRatio = ratio;
                best = candidate;
            }
        }
        return best;
    }

    // Возвращает число живых жрецов, в данный момент лечащих заданного союзника.
    public int CountHealersOn(BattleUnitCommon target)
    {
        int count = 0;
        for (PlacedObject object : units)
        {
            if (object instanceof UnitPriest && !object.IsDead())
            {
                UnitPriest priest = (UnitPriest) object;
                if (priest.getHealTarget() == target)
                {
                    count++;
                }
            }
        }
        return count;
    }

    // Находит ближайшего раненого живого союзника, расположенного выше (Y больше) заданного объекта.
    public BattleObject FindNearestWoundedAllyUp(BattleObject object, int sightRange_in)
    {
        BattleObject nearest = null;
        float nearestDistance = Float.MAX_VALUE;
        for (PlacedObject unit : units)
        {
            BattleObject candidate = FindWoundedAllyCandidate(object, unit, sightRange_in);
            if (candidate == null)
            {
                continue;
            }
            if (candidate.getY() <= object.getY())
            {
                continue;
            }
            float distance = object.GetDistance(candidate);
            if (distance < nearestDistance)
            {
                nearestDistance = distance;
                nearest = candidate;
            }
        }
        return nearest;
    }

    // Находит ближайшего раненого живого союзника, расположенного справа (X больше) заданного объекта.
    public BattleObject FindNearestWoundedAllyRight(BattleObject object, int sightRange_in)
    {
        BattleObject nearest = null;
        float nearestDistance = Float.MAX_VALUE;
        for (PlacedObject unit : units)
        {
            BattleObject candidate = FindWoundedAllyCandidate(object, unit, sightRange_in);
            if (candidate == null)
            {
                continue;
            }
            if (candidate.getX() <= object.getX())
            {
                continue;
            }
            float distance = object.GetDistance(candidate);
            if (distance < nearestDistance)
            {
                nearestDistance = distance;
                nearest = candidate;
            }
        }
        return nearest;
    }

    // Находит ближайшего раненого живого союзника, расположенного ниже (Y меньше) заданного объекта.
    public BattleObject FindNearestWoundedAllyDown(BattleObject object, int sightRange_in)
    {
        BattleObject nearest = null;
        float nearestDistance = Float.MAX_VALUE;
        for (PlacedObject unit : units)
        {
            BattleObject candidate = FindWoundedAllyCandidate(object, unit, sightRange_in);
            if (candidate == null)
            {
                continue;
            }
            if (candidate.getY() >= object.getY())
            {
                continue;
            }
            float distance = object.GetDistance(candidate);
            if (distance < nearestDistance)
            {
                nearestDistance = distance;
                nearest = candidate;
            }
        }
        return nearest;
    }

    // Находит ближайшего раненого живого союзника, расположенного слева (X меньше) заданного объекта.
    public BattleObject FindNearestWoundedAllyLeft(BattleObject object, int sightRange_in)
    {
        BattleObject nearest = null;
        float nearestDistance = Float.MAX_VALUE;
        for (PlacedObject unit : units)
        {
            BattleObject candidate = FindWoundedAllyCandidate(object, unit, sightRange_in);
            if (candidate == null)
            {
                continue;
            }
            if (candidate.getX() >= object.getX())
            {
                continue;
            }
            float distance = object.GetDistance(candidate);
            if (distance < nearestDistance)
            {
                nearestDistance = distance;
                nearest = candidate;
            }
        }
        return nearest;
    }

    // Возвращает раненого союзника (живой объект той же фракции с health < maxHealth),
    // если unit удовлетворяет условиям; иначе null.
    private BattleObject FindWoundedAllyCandidate(BattleObject object, PlacedObject unit, int sightRange_in)
    {
        if (unit == object || !(unit instanceof BattleObject) || unit.IsDead())
            return null;
        BattleObject candidate = (BattleObject) unit;
        if (object.getFraction() == null || candidate.getFraction() == null || object.IsEnemy(candidate))
            return null;
        // Союзник должен быть ранен.
        if (candidate.getHealth() >= candidate.getMaxHealth())
            return null;
        // Первичный фильтр по осям.
        if (Math.abs(object.getX() - candidate.getX()) > sightRange_in)
            return null;
        if (Math.abs(object.getY() - candidate.getY()) > sightRange_in)
            return null;
        return candidate;
    }

    // Находит мёртвого юнита заданного класса (для переиспользования объекта).
    // Возвращает null, если такого объекта нет.
    @SuppressWarnings("unchecked")
    public <T extends BattleUnitCommon> T FindDeadUnit(Class<T> unitClass)
    {
        for (PlacedObject object : units)
        {
            if (object.IsDead() && unitClass.isInstance(object))
            {
                return (T) object;
            }
        }
        return null;
    }

    // Возвращает до count живых юнитов заданного класса и фракции с наибольшим значением фита.
    @SuppressWarnings("unchecked")
    public <T extends BattleUnitCommon> ArrayList<T> GetTopAliveUnits(Class<T> unitClass, int count, Fraction fraction)
    {
        ArrayList<T> aliveUnits = new ArrayList<T>();
        for (PlacedObject object : units)
        {
            // Вписанные юниты не несут генов: их нельзя брать в родители.
            if (unitClass.isInstance(object) && !object.IsDead()
                    && ((BattleObject) object).getFraction() == fraction
                    && !((BattleUnitCommon) object).IsScripted())
            {
                aliveUnits.add((T) object);
            }
        }

        aliveUnits.sort(new Comparator<T>()
        {
            @Override
            public int compare(T a, T b)
            {
                return Integer.compare(GetEffectiveFit(b), GetEffectiveFit(a));
            }
        });

        ArrayList<T> top = new ArrayList<T>();
        for (int i = 0; i < count && i < aliveUnits.size(); i++)
        {
            top.add(aliveUnits.get(i));
        }
        return top;
    }

    // Возвращает до count юнитов заданного класса и фракции с наибольшим фитом,
    // живые и мёртвые вместе (режим стенда): у мёртвого юнита фит заморожен в
    // момент смерти, и его результаты участвуют в отборе наравне с живыми.
    @SuppressWarnings("unchecked")
    public <T extends BattleUnitCommon> ArrayList<T> GetTopUnits(Class<T> unitClass, int count, Fraction fraction)
    {
        ArrayList<T> candidates = new ArrayList<T>();
        for (PlacedObject object : units)
        {
            if (unitClass.isInstance(object)
                    && ((BattleObject) object).getFraction() == fraction
                    && !((BattleUnitCommon) object).IsScripted())
            {
                candidates.add((T) object);
            }
        }

        candidates.sort(new Comparator<T>()
        {
            @Override
            public int compare(T a, T b)
            {
                return Integer.compare(GetEffectiveFit(b), GetEffectiveFit(a));
            }
        });

        ArrayList<T> top = new ArrayList<T>();
        for (int i = 0; i < count && i < candidates.size(); i++)
        {
            top.add(candidates.get(i));
        }
        return top;
    }

    // Возвращает фит лучшего живого юнита фракции (0, если таких нет).
    // Это сигнал прогресса текущего поколения: рекорд пула чемпионов для него
    // не годится, тот только растёт и потому всегда выглядит как застой.
    public int GetBestFractionFit(Fraction fraction)
    {
        int best = 0;
        for (PlacedObject object : units)
        {
            if (object instanceof BattleUnitCommon && !object.IsDead())
            {
                BattleUnitCommon unit = (BattleUnitCommon) object;
                if (((BattleObject) object).getFraction() == fraction && !unit.IsScripted())
                {
                    best = Math.max(best, unit.getFit());
                }
            }
        }
        return best;
    }

    // Возвращает живого юнита заданного класса с наибольшим значением фита среди всех фракций.
    // Возвращает null, если таких юнитов нет.
    @SuppressWarnings("unchecked")
    public <T extends BattleUnitCommon> T GetBestAliveUnit(Class<T> unitClass)
    {
        T best = null;
        for (PlacedObject object : units)
        {
            // Вписанный юнит играет по правилам, его фит ничего не говорит
            // о качестве генов — сохранять его как чемпиона нельзя.
            if (unitClass.isInstance(object) && !object.IsDead() && !((BattleUnitCommon) object).IsScripted())
            {
                T candidate = (T) object;
                if (best == null || GetEffectiveFit(candidate) > GetEffectiveFit(best))
                {
                    best = candidate;
                }
            }
        }
        return best;
    }

    // Сохраняет нейросети трёх лучших ядер (по generationNumber) в каталог сохранений.
    // Верхние три ядра становятся рангами 1/2/3; каждое ядро пишет свои пулы чемпионов
    // для всех пяти типов юнитов. При загрузке каждое ядро независимо выбирает ранг
    // с вероятностями 65/30/15 (нормализуется при меньшем числе доступных рангов).
    public void SaveBestNetworks()
    {
        if (!networkSaving) return;
        File dir = new File(SavesDirectory());
        if (!dir.exists())
        {
            dir.mkdirs();
        }

        // Собираем все не-вписанные ядра
        List<BuildingCore> donors = new ArrayList<>();
        for (PlacedObject object : units)
        {
            if (object instanceof BuildingCore)
            {
                BuildingCore core = (BuildingCore) object;
                if (!core.isScripted())
                {
                    donors.add(core);
                }
            }
        }

        // Сортируем по generationNumber по убыванию, при равенстве — по сумме фитов чемпионов
        donors.sort((a, b) -> {
            int genCmp = Integer.compare(b.getGenerationNumber(), a.getGenerationNumber());
            if (genCmp != 0) return genCmp;
            return Integer.compare(SumChampionFits(b), SumChampionFits(a));
        });

        // Записываем верхние три ядра как ранги 1/2/3
        String[] suffixes = {"", "_2", "_3"};
        @SuppressWarnings("unchecked")
        Class<? extends BattleUnitCommon>[] types = new Class[]{UnitSwordman.class, UnitArcher.class, UnitShieldman.class, UnitPriest.class, UnitScout.class};
        String[] baseNames = {"Swordman", "Archer", "Shieldman", "Priest", "Scout"};

        int maxRanks = Math.min(3, donors.size());
        for (int rank = 0; rank < maxRanks; rank++)
        {
            BuildingCore donor = donors.get(rank);
            for (int t = 0; t < types.length; t++)
            {
                NeuroNet net = donor.GetChampionNet(types[t]);
                if (net != null)
                {
                    String fileName = baseNames[t] + suffixes[rank] + ".xml";
                    net.SaveToFile(new File(dir, fileName).getPath());
                }
            }
        }
    }

    // Сумма фитов лучших чемпионов ядра по всем пяти типам юнитов.
    // Используется как тай-брейкер при ранжировании доноров.
    private int SumChampionFits(BuildingCore core)
    {
        int sum = 0;
        sum += core.GetChampionFit(UnitSwordman.class);
        sum += core.GetChampionFit(UnitArcher.class);
        sum += core.GetChampionFit(UnitShieldman.class);
        sum += core.GetChampionFit(UnitPriest.class);
        sum += core.GetChampionFit(UnitScout.class);
        return sum;
    }

    // Возвращает живого юнита заданного класса с наибольшим фитом среди вражеских
    // фракций (отличных от ownFraction). Возвращает null, если таких нет.
    @SuppressWarnings("unchecked")
    public <T extends BattleUnitCommon> T GetBestEnemyUnit(Class<T> unitClass, Fraction ownFraction)
    {
        T best = null;
        for (PlacedObject object : units)
        {
            if (unitClass.isInstance(object) && !object.IsDead())
            {
                BattleObject battleObject = (BattleObject) object;
                // Чужой вписанный юнит — не источник генов: у него их нет.
                // Свой — та же команда (или та же фракция, если команды нет), а не только та же фракция.
                if (battleObject.getFraction() != null && ownFraction != null
                        && !Team.SameTeam(battleObject.getFraction(), ownFraction)
                        && !((BattleUnitCommon) object).IsScripted())
                {
                    T candidate = (T) object;
                    if (best == null || GetEffectiveFit(candidate) > GetEffectiveFit(best))
                    {
                        best = candidate;
                    }
                }
            }
        }
        return best;
    }

    // Списывает одну волну застоя всем живым юнитам, но не чаще раза в поколение.
    void AdvanceStagnationOncePerGeneration(int generation)
    {
        if (generation == lastStagnationGeneration)
        {
            return;
        }
        lastStagnationGeneration = generation;
        for (PlacedObject object : units)
        {
            if (object instanceof BattleUnitCommon && !object.IsDead())
            {
                ((BattleUnitCommon) object).AdvanceStagnation(
                        training.getFitPerWave(), training.getStagnationBaseWaves(),
                        training.getStagnationExtraWaves());
            }
        }
    }

    // Проверяет, пересекается ли заданная область (x, y, width, height)
    // с областью какого-либо уже размещённого объекта.
    public boolean IsAreaOccupied(int x, int y, int width, int height)
    {
        return IsAreaOccupiedExcept(x, y, width, height, null);
    }

    // То же самое, но с возможностью исключить сам перемещающийся объект.
    public boolean IsAreaOccupiedExcept(int x, int y, int width, int height, PlacedObject self)
    {
        for (PlacedObject unit : units)
        {
            if (unit == self || unit.IsDead())
            {
                continue;
            }

            if (x < unit.getX() + unit.getWidth() &&
                x + width > unit.getX() &&
                y < unit.getY() + unit.getHeight() &&
                y + height > unit.getY())
            {
                return true;
            }
        }
        return false;
    }

    // Ищет ближайшую свободную позицию для размещения области (width x height),
    // спиралевидно от точки (x, y) с шагом, равным размерам области.
    // Возвращает массив {x, y}.
    public int[] FindFreePosition(int x, int y, int width, int height)
    {
        // Защита от некорректных размеров (деление на ноль в расчёте шага спирали).
        if (width <= 0 || height <= 0)
        {
            return new int[]{x, y};
        }

        if (IsInsideWorld(x, y, width, height) && !IsAreaOccupied(x, y, width, height))
        {
            return new int[]{x, y};
        }

        // Число шагов спирали, достаточное, чтобы покрыть экран по каждой оси.
        int maxRadiusX = Gdx.graphics.getWidth() / width + 1;
        int maxRadiusY = Gdx.graphics.getHeight() / height + 1;
        int maxRadius = Math.max(maxRadiusX, maxRadiusY);

        // Обходим периметр квадрата со стороной radius шагов.
        for (int radius = 1; radius <= maxRadius; radius++)
        {
            for (int stepX = -radius; stepX <= radius; stepX++)
            {
                for (int stepY = -radius; stepY <= radius; stepY++)
                {
                    if (Math.max(Math.abs(stepX), Math.abs(stepY)) != radius)
                    {
                        continue;
                    }

                    int candidateX = x + stepX * width;
                    int candidateY = y + stepY * height;

                    if (IsInsideWorld(candidateX, candidateY, width, height) &&
                        !IsAreaOccupied(candidateX, candidateY, width, height))
                    {
                        return new int[]{candidateX, candidateY};
                    }
                }
            }
        }

        return new int[]{x, y};
    }

    // Возвращает кандидата (живой объект другой фракции, не сам object),
    // если unit удовлетворяет условиям; иначе возвращает null.
    private BattleObject FindCandidate(BattleObject object, PlacedObject unit, int sightRange_in)
    {
        return FindCandidate(object, unit, sightRange_in, false);
    }

    // Возвращает союзника (живой объект той же фракции, не сам object),
    // если unit удовлетворяет условиям; иначе возвращает null.
    private BattleObject FindAllyCandidate(BattleObject object, PlacedObject unit, int sightRange_in)
    {
        return FindCandidate(object, unit, sightRange_in, true);
    }

    // Возвращает живого кандидата заданного отношения (союзник/враг) к object
    // в пределах области видимости по осям; иначе возвращает null.
    private BattleObject FindCandidate(BattleObject object, PlacedObject unit, int sightRange_in, boolean ally)
    {
        BattleObject candidate = object.FindSightCandidate(unit, sightRange_in);
        if (candidate == null)
        {
            return null;
        }
        // Пропускаем объекты без фракции.
        if (object.getFraction() == null || candidate.getFraction() == null)
        {
            return null;
        }
        // Союзник (ally=true) требует ту же фракцию, враг (ally=false) — другую.
        if (object.IsEnemy(candidate) == ally)
        {
            return null;
        }
        return candidate;
    }

    // Возвращает true, если игра завершена.
    public boolean IsGameOver()
    {
        return gameOver;
    }

    // Возвращает фракцию-победителя (или null при ничьей).
    public Fraction GetWinner()
    {
        return winnerFraction;
    }

    // Возвращает команду-победителя (или null, если команд нет / победитель не определён).
    public String GetWinnerTeam()
    {
        Fraction winner = GetWinner();
        if (winner == null)
        {
            return null;
        }
        return winner.getTeamName();
    }

    private boolean IsBarbarianCore(BuildingCore core)
    {
        Fraction fraction = core.getFraction();
        return fraction != null && BARBARIAN_FRACTION_NAME.equals(fraction.getName());
    }

    // Возвращает фракцию первого живого ядра исходных команд, или null.
    private Fraction FindWinnerFraction()
    {
        for (PlacedObject object : units)
        {
            if (object instanceof BuildingCore && !object.IsDead() && !IsBarbarianCore((BuildingCore) object))
            {
                return ((BuildingCore) object).getFraction();
            }
        }
        return null;
    }

    // Варварские ядра не учитываются: победа определяется только среди исходных команд.
    boolean IsOnlyOneTeamLeft()
    {
        Object firstKey = null;
        boolean hasFirst = false;
        for (PlacedObject object : units)
        {
            if (object instanceof BuildingCore && !object.IsDead() && !IsBarbarianCore((BuildingCore) object))
            {
                Object key = Team.KeyOf(((BuildingCore) object).getFraction());
                if (!hasFirst)
                {
                    firstKey = key;
                    hasFirst = true;
                }
                else if (!java.util.Objects.equals(firstKey, key))
                {
                    return false;
                }
            }
        }
        return true;
    }

    // Возвращает true, если хотя бы одно ядро исходных команд произвело второе поколение.
    private boolean IsSecondGenerationReached()
    {
        for (PlacedObject object : units)
        {
            if (object instanceof BuildingCore && !IsBarbarianCore((BuildingCore) object)
                    && ((BuildingCore) object).getGenerationNumber() >= 2)
            {
                return true;
            }
        }
        return false;
    }

    private boolean IsGenerationLimitReached()
    {
        for (PlacedObject object : units)
        {
            if (object instanceof BuildingCore && !object.IsDead() && !IsBarbarianCore((BuildingCore) object)
                    && ((BuildingCore) object).getGenerationNumber() >= maxGenerations)
            {
                return true;
            }
        }
        return false;
    }

    // Возвращает максимальный номер поколения среди живых ядер.
    private int GetMaxGeneration()
    {
        int max = 0;
        for (PlacedObject object : units)
        {
            if (object instanceof BuildingCore && !object.IsDead())
            {
                int generation = ((BuildingCore) object).getGenerationNumber();
                if (generation > max)
                {
                    max = generation;
                }
            }
        }
        return max;
    }

    // Возвращает текущее поколение живого ядра фракции (или 0, если такого ядра нет).
    private int GetFractionGeneration(Fraction fraction)
    {
        for (PlacedObject object : units)
        {
            if (object instanceof BuildingCore && !object.IsDead() && ((BuildingCore) object).getFraction() == fraction)
            {
                return ((BuildingCore) object).getGenerationNumber();
            }
        }
        return 0;
    }

    // Возвращает фитнес юнита для отбора.
    //
    // Раньше здесь к фиту применялся множитель за «выживаемость поколений»
    // (1 + (текущееПоколение - поколениеЮнита) / 10), то есть юнит, произведённый
    // РАНЬШЕ, получал преимущество при отборе. Это ошибка: старое поколение
    // вытесняло новые сети, найденные эволюцией, и обучение блокировалось —
    // измерено на стенде (средний фит популяции падал 70 → 53). Отбор должен
    // сравнивать сети по их собственному вкладу, поэтому бонуса больше нет.
    //
    // Штраф за смерть (дисконт фита мёртвого юнита) задаёт профиль обучения мира —
    // см. BattleUnitCommon.getSelectionFit. По умолчанию он равен 1 (без штрафа),
    // так что обычный мир сравнивает сети точно так же, как раньше.
    public int GetEffectiveFit(BattleUnitCommon unit)
    {
        return unit.getSelectionFit();
    }

    // Возвращает фракцию с наибольшим суммарным фитнесом нейросетей ядра (для определения победителя по лимиту поколений).
    private Fraction FindWinnerByFitness()
    {
        Fraction bestFraction = null;
        int bestFit = Integer.MIN_VALUE;
        for (PlacedObject object : units)
        {
            if (object instanceof BuildingCore && !object.IsDead() && !IsBarbarianCore((BuildingCore) object))
            {
                BuildingCore core = (BuildingCore) object;
                int totalFit = core.getNetSwordmanFit() + core.getNetArcherFit() + core.getNetShieldmanFit()
                        + core.getNetPriestFit() + core.getNetScoutFit();
                if (totalFit > bestFit)
                {
                    bestFit = totalFit;
                    bestFraction = core.getFraction();
                }
            }
        }
        return bestFraction;
    }

    // При гибели всех исходных команд партия заканчивается ничьей без ожидания второго поколения.
    private boolean CheckGameOver()
    {
        return IsOnlyOneTeamLeft() && (FindWinnerFraction() == null || IsSecondGenerationReached());
    }

    // Проверяет, что область (x, y, width, height) целиком находится внутри мира
    // (справа от командной панели и в пределах экрана).
    public boolean IsInsideWorld(int x, int y, int width, int height)
    {
        return x >= worldLeft && y >= worldBottom &&
               x + width <= worldRight &&
               y + height <= worldTop;
    }
}
