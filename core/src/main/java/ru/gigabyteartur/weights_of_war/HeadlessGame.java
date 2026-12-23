package ru.gigabyteartur.weights_of_war;

import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import ru.gigabyteartur.weights_of_war.buildings.BuildingCore;
import ru.gigabyteartur.weights_of_war.world.RunOptions;
import ru.gigabyteartur.weights_of_war.world.WorldFactory;
import ru.gigabyteartur.weights_of_war.world.WorldScenario;
import ru.gigabyteartur.weights_of_war.world.WorldScenarios;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

// Headless-режим: запускает симуляцию без окна и отрисовки, на повышенной скорости.
// Поддерживает пакетный запуск N игр с переносом прогресса (лучшие сети сохраняются между играми).
public class HeadlessGame extends ApplicationAdapter
{
    // Скорость игры в headless-режиме. Вместе с HEADLESS_DELTA_TIME задаёт шаг тика:
    // 60 * (1/60) = 1 игровая секунда за тик.
    // 1000x здесь недопустим: тик стал бы 16,7 игровых секунд. Шаг движения
    // (speed * dt * gameSpeed) — 1500-2170 px против дистанции атаки 100 px, а один
    // неудачный ход добавляет к stuck сразу 16,7 при пороге STUCK_THRESHOLD = 4, то есть
    // приказ сбрасывается каждый тик. Юниты не сходились на дистанцию удара, драк не
    // было, фиты не росли: 120 поколений кряду с нулевым результатом. На 1 с/тик
    // обучение подтверждено тремя прогонами подряд (сумма фитов ядер 4213/5178/4461).
    public final static float HEADLESS_GAME_SPEED = 60f;
    public final static int HEADLESS_SCREEN_WIDTH = 1280;          // Ширина виртуального экрана.
    public final static int HEADLESS_SCREEN_HEIGHT = 720;          // Высота виртуального экрана.
    public final static float HEADLESS_DELTA_TIME = 1f / 60f;      // Фиксированный шаг кадра, сек.
    public final static int DEFAULT_GAMES_COUNT = 1;               // Число игр по умолчанию.
    public final static int MAX_GENERATIONS = 3000;                // Лимит поколений на партию в headless-режиме.
    // Тиков за один render(). Цикл HeadlessApplication спит по updatesPerSecond = 60,
    // поэтому один тик на кадр не даёт обогнать реальное время; ускорение набирается
    // числом тиков, а не их размером — иначе ломается granularity выше.
    public final static int TICKS_PER_RENDER = 8;

    private final WorldScenario scenario;
    private final RunOptions options;
    private final int gamesToRun;       // Сколько игр сыграть подряд.
    private int gamesFinished = 0;      // Сколько игр уже завершено.
    private boolean finished = false;   // Пакет завершён (защита от повторного вызова render после exit).
    private GameWorld world;

    public HeadlessGame()
    {
        this(DEFAULT_GAMES_COUNT);
    }

    public HeadlessGame(int gamesToRun)
    {
        this(gamesToRun, WorldScenarios.Small(), new RunOptions()
                .WithGameSpeed(HEADLESS_GAME_SPEED).WithMaxGenerations(MAX_GENERATIONS));
    }

    public HeadlessGame(int gamesToRun, WorldScenario scenario, RunOptions options)
    {
        this.gamesToRun = Math.max(1, gamesToRun);
        this.scenario = scenario;
        this.options = options;
    }

    @Override
    public void create()
    {
        // Виртуальный графический контекст: фиксированные размеры и шаг кадра, без GPU.
        Gdx.graphics = fixedGraphics();

        // GL-заглушка (нужна для создания текстур без GPU).
        Gdx.gl = noOpGL20();
        Gdx.gl20 = Gdx.gl;

        // Заглушки текстур (без чтения файлов и нативного Pixmap).
        TextureCache.PutTexture("core.png", new Texture(1, 1, Pixmap.Format.RGBA8888));
        TextureCache.PutTexture("tower.png", new Texture(1, 1, Pixmap.Format.RGBA8888));
        TextureCache.PutTexture("goldmine.png", new Texture(1, 1, Pixmap.Format.RGBA8888));
        TextureCache.PutTexture("lifewell.png", new Texture(1, 1, Pixmap.Format.RGBA8888));
        TextureCache.PutTexture("ballista.png", new Texture(1, 1, Pixmap.Format.RGBA8888));
        TextureCache.PutTexture("medicaltent.png", new Texture(1, 1, Pixmap.Format.RGBA8888));
        TextureCache.PutTexture("outpost.png", new Texture(1, 1, Pixmap.Format.RGBA8888));
        TextureCache.PutTexture("engineersworkshop.png", new Texture(1, 1, Pixmap.Format.RGBA8888));
        TextureCache.PutTexture("cannon.png", new Texture(1, 1, Pixmap.Format.RGBA8888));
        TextureCache.PutTexture("barbarian_camp.png", new Texture(1, 1, Pixmap.Format.RGBA8888));
        TextureCache.PutTexture("swordman.png", new Texture(1, 1, Pixmap.Format.RGBA8888));
        TextureCache.PutTexture("archer.png", new Texture(1, 1, Pixmap.Format.RGBA8888));
        TextureCache.PutTexture("shieldman.png", new Texture(1, 1, Pixmap.Format.RGBA8888));
        TextureCache.PutTexture("priest.png", new Texture(1, 1, Pixmap.Format.RGBA8888));
        TextureCache.PutTexture("scout.png", new Texture(1, 1, Pixmap.Format.RGBA8888));

        StartNewGame();
    }

    @Override
    public void render()
    {
        if (finished)
        {
            return;
        }
        for (int tick = 0; tick < TICKS_PER_RENDER; tick++)
        {
            world.Update();
            OnTick(world);
            if (world.IsGameOver())
            {
                break;
            }
        }
        if (world.IsGameOver())
        {
            FinishGame();
            gamesFinished++;
            if (gamesFinished >= gamesToRun)
            {
                System.out.println("Headless: finished " + gamesFinished + " game(s).");
                finished = true;
                Gdx.app.exit();
            }
            else
            {
                StartNewGame();
            }
        }
    }

    // Хук каждого игрового тика (1 секунда мира): по умолчанию пустой, поведение
    // headless-партии не меняет. Зонды наблюдений переопределяют его, чтобы мерить
    // состояния юнита с шагом 1 с, а не 8 с на render — быстрый реген делает
    // раненые состояния короткими, и 8-секундный снапшот их почти не видит.
    protected void OnTick(GameWorld world)
    {
    }

    // Начинает новую игру: создаёт мир, инициализирует (загружая сохранённые сети), ставит скорость и лимит поколений.
    private void StartNewGame()
    {
        System.out.println("Game " + (gamesFinished + 1) + " started: " + CurrentDateTime());
        world = WorldFactory.Create(scenario, options.ForGame(gamesFinished + 1));
        System.out.println("Scenario: " + scenario.getId());
        // Номер партии попадает в имя файла летописи: без него батч из десяти игр
        // выгрузил бы десять файлов «game-1» и разбирать бой пришлось бы по времени модификации.
        world.SetGameNumber(gamesFinished + 1);
    }

    // Завершает текущую игру: сохраняет лучшие сети и печатает результат.
    private void FinishGame()
    {
        System.out.println("Game " + (gamesFinished + 1) + " finished: " + CurrentDateTime());
        world.SaveBestNetworks();
        Fraction winner = world.GetWinner();
        if (winner == null)
        {
            System.out.println("Game " + (gamesFinished + 1) + ": draw.");
        }
        else
        {
            String team = world.GetWinnerTeam();
            System.out.println("Game " + (gamesFinished + 1) + ": winner " + winner.getName()
                    + (team != null ? " (team " + team + ")" : "")
                    + ", generation " + GetWinnerGeneration(winner));
        }
    }

    // Возвращает номер поколения ядра победившей фракции.
    private int GetWinnerGeneration(Fraction winner)
    {
        for (PlacedObject object : world.GetUnits())
        {
            if (object instanceof BuildingCore)
            {
                BuildingCore core = (BuildingCore) object;
                if (core.getFraction() == winner)
                {
                    return core.getGenerationNumber();
                }
            }
        }
        return 0;
    }

    // Возвращает текущую дату и время в формате "yyyy-MM-dd HH:mm:ss".
    private static String CurrentDateTime()
    {
        return LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
    }

    // Возвращает Graphics-заглушку с фиксированными размерами экрана и шагом кадра.
    private static Graphics fixedGraphics()
    {
        return (Graphics) Proxy.newProxyInstance(
            Graphics.class.getClassLoader(),
            new Class<?>[] { Graphics.class },
            new InvocationHandler()
            {
                @Override
                public Object invoke(Object proxy, Method method, Object[] args)
                {
                    String name = method.getName();
                    if (name.equals("getWidth"))
                    {
                        return HEADLESS_SCREEN_WIDTH;
                    }
                    if (name.equals("getHeight"))
                    {
                        return HEADLESS_SCREEN_HEIGHT;
                    }
                    if (name.equals("getDeltaTime"))
                    {
                        return HEADLESS_DELTA_TIME;
                    }
                    Class<?> returnType = method.getReturnType();
                    if (returnType == boolean.class) return false;
                    if (returnType == int.class) return 0;
                    if (returnType == float.class) return 0f;
                    if (returnType == long.class) return 0L;
                    if (returnType == double.class) return 0d;
                    if (returnType == short.class) return (short) 0;
                    if (returnType == byte.class) return (byte) 0;
                    if (returnType == char.class) return (char) 0;
                    return null;
                }
            }
        );
    }

    // Возвращает GL20-заглушку, все методы которой возвращают значение по умолчанию.
    private static GL20 noOpGL20()
    {
        return (GL20) Proxy.newProxyInstance(
            GL20.class.getClassLoader(),
            new Class<?>[] { GL20.class },
            new InvocationHandler()
            {
                @Override
                public Object invoke(Object proxy, Method method, Object[] args)
                {
                    Class<?> returnType = method.getReturnType();
                    if (returnType == boolean.class) return false;
                    if (returnType == int.class) return 0;
                    if (returnType == float.class) return 0f;
                    if (returnType == long.class) return 0L;
                    if (returnType == double.class) return 0d;
                    if (returnType == short.class) return (short) 0;
                    if (returnType == byte.class) return (byte) 0;
                    if (returnType == char.class) return (char) 0;
                    return null;
                }
            }
        );
    }
}
