package ru.gigabyteartur.weights_of_war;

import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.InputAdapter;
import com.badlogic.gdx.InputMultiplexer;
import ru.gigabyteartur.weights_of_war.commands.CommandMove;
import ru.gigabyteartur.weights_of_war.commands.CommandHealTargeted;
import ru.gigabyteartur.weights_of_war.commands.CommandStepRandom;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.PixmapIO;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.ScreenUtils;
import com.badlogic.gdx.utils.viewport.FitViewport;
import java.io.File;
import ru.gigabyteartur.weights_of_war.ui.ChronicleOverlay;
import ru.gigabyteartur.weights_of_war.ui.Effects;
import ru.gigabyteartur.weights_of_war.ui.GameFonts;
import ru.gigabyteartur.weights_of_war.ui.NeuroNetOverlay;
import ru.gigabyteartur.weights_of_war.ui.UiTheme;
import ru.gigabyteartur.weights_of_war.ui.WorldSelectOverlay;
import ru.gigabyteartur.weights_of_war.units.BattleUnitCommon;
import ru.gigabyteartur.weights_of_war.units.UnitPriest;
import ru.gigabyteartur.weights_of_war.world.RunOptions;
import ru.gigabyteartur.weights_of_war.world.WorldFactory;
import ru.gigabyteartur.weights_of_war.world.WorldScenario;
import ru.gigabyteartur.weights_of_war.world.WorldScenarios;

/** {@link com.badlogic.gdx.ApplicationListener} implementation shared by all platforms. */
public class Main extends ApplicationAdapter {
    // Травяной тайл рисуется мельче своей текстуры (512 px -> 120 мировых единиц), чтобы
    // травинки были заметно мельче юнита (25 единиц).
    private static final int GRASS_TILE = 120;

    private final static float BATTLE_BEGIN_SECONDS = 2.8f;      // Сколько секунд висит надпись о начале боя.
    private final static float BANNER_FADE_IN = 0.35f;           // Появление баннера, сек.
    private final static float BANNER_FADE_OUT = 0.7f;           // Затухание баннера, сек.
    private final static float BATTLE_EDGE = 3f;                 // Толщина рамки поля боя, мировых единиц.

    private SpriteBatch batch;
    private GameWorld world;
    private CommandPanel commandPanel;
    private ChronicleOverlay chronicleOverlay;
    private final NeuroNetOverlay neuroNetOverlay = new NeuroNetOverlay();
    private boolean gameOverAnnounced = false;
    private Texture grassTexture;
    private BattleObject selectedUnit;

    private OrthographicCamera camera;
    private OrthographicCamera uiCamera;
    private FitViewport viewport;
    private RtsCameraController cameraController;
    private final Vector2 tmpWorld = new Vector2();
    private final Rectangle minimapVisibleWorld = new Rectangle();          // Видимая камере область мира для рамки на мини-карте.
    private final Rectangle grassVisible = new Rectangle();                 // Видимая область для замощения травы.
    private final Rectangle pressedButton = new Rectangle();                // Кнопка, на которую нажата ЛКМ (для состояния нажатия).
    private final Color tmpColor = new Color();
    private final Color tmpColor2 = new Color();

    private boolean buttonPressed = false;
    private float battleBeginTimer = 0f;

    private final WorldScenario scenario;
    private final RunOptions options;
    private WorldSelectOverlay worldSelect;                 // Окно выбора мира, пока мир не задан явно.
    private InputAdapter inputAdapter;                      // Адаптер ввода; мультиплексер собирается в StartWorld.

    public Main() {
        this(WorldScenarios.Small(), new RunOptions());
    }

    public Main(WorldScenario scenario, RunOptions options) {
        this.scenario = scenario;
        this.options = options;
    }

    @Override
    public void create() {
        batch = new SpriteBatch();
        grassTexture = TextureCache.GetTexture("grass.png", true);

        // Отдельная экранная камера для UI (панель, кнопки, текст) — не зависит от камеры мира.
        uiCamera = new OrthographicCamera();
        uiCamera.setToOrtho(false, Gdx.graphics.getWidth(), Gdx.graphics.getHeight());

        if (scenario != null)
        {
            StartWorld(scenario);
        }
        else
        {
            // Мир не задан: до выбора в окне все кадры занимается только оверлеем.
            worldSelect = new WorldSelectOverlay();
        }

        inputAdapter = new InputAdapter() {
            @Override
            public boolean touchDown(int screenX, int screenY, int pointer, int button) {
                // Пока мир не выбран, клик относится только к окну выбора.
                if (worldSelect != null)
                {
                    WorldScenario chosen = worldSelect.HandleClick(screenX, Gdx.graphics.getHeight() - screenY);
                    if (chosen != null)
                    {
                        worldSelect = null;
                        StartWorld(chosen);
                    }
                    return true;
                }
                float y = Gdx.graphics.getHeight() - screenY;
                neuroNetOverlay.UpdateSelection(selectedUnit);
                if (neuroNetOverlay.HandleClick(screenX, y)) {
                    return true;
                }
                // Открытое окно летописи забирает клик себе только внутри своей
                // плашки: мимо неё игра продолжает слушать выбор отряда и приказы.
                if (chronicleOverlay.HandleClick(screenX, y)) {
                    return true;
                }
                if (commandPanel.GetExitBounds().contains(screenX, y)) {
                    pressButton(commandPanel.GetExitBounds());
                    Gdx.app.exit();
                    return true;
                }
                if (commandPanel.GetDebugBounds().contains(screenX, y)) {
                    pressButton(commandPanel.GetDebugBounds());
                    toggleDebugMode();
                    return true;
                }
                if (commandPanel.GetPauseBounds().contains(screenX, y)) {
                    pressButton(commandPanel.GetPauseBounds());
                    togglePause();
                    return true;
                }
                if (commandPanel.GetChronicleBounds().contains(screenX, y)) {
                    pressButton(commandPanel.GetChronicleBounds());
                    neuroNetOverlay.Close();
                    chronicleOverlay.Toggle();
                    return true;
                }
                Rectangle networkButton = commandPanel.GetNeuroNetBounds(selectedUnit);
                if (button == Input.Buttons.LEFT && networkButton != null && networkButton.contains(screenX, y)) {
                    pressButton(networkButton);
                    chronicleOverlay.HandleKey(Input.Keys.ESCAPE);
                    neuroNetOverlay.Toggle(selectedUnit);
                    return true;
                }
                // Клик по командной панели — не область боя.
                if (screenX < GameWorld.COMMAND_PANEL_WIDTH) {
                    // Клик по мини-карте: центрируем камеру мира на выбранной точке.
                    Vector2 minimapPoint = commandPanel.GetMiniMap().ScreenClickToWorld(world, screenX, (int) y);
                    if (minimapPoint != null) {
                        cameraController.centerOn(minimapPoint.x, minimapPoint.y);
                    }
                    return true;
                }
                // Область боя: преобразуем экранные координаты мыши в мировые
                // (с учётом смещённой области просмотра — мир не рисуется под панелью).
                Vector2 worldPoint = cameraController.unprojectScreenPoint(screenX, screenY);
                tmpWorld.set(worldPoint);
                if (button == Input.Buttons.RIGHT)
                {
                    commandSelectedUnit(tmpWorld.x, tmpWorld.y);
                    return true;
                }
                selectUnitAt(tmpWorld.x, tmpWorld.y);
                return true;
            }

            @Override
            public boolean touchUp(int screenX, int screenY, int pointer, int button) {
                buttonPressed = false;
                return false;
            }

            @Override
            public boolean keyDown(int keycode) {
                // Пока мир не выбран, клавиши относятся только к окну выбора: Esc выходит.
                if (worldSelect != null)
                {
                    if (keycode == Input.Keys.ESCAPE)
                    {
                        Gdx.app.exit();
                    }
                    return true;
                }
                if (keycode == Input.Keys.ESCAPE) {
                    if (neuroNetOverlay.HandleKey(keycode)) {
                        return true;
                    }
                    // Открытая лента съедает Esc: первое нажатие закрывает окно,
                    // и только следующее выходит из игры.
                    if (chronicleOverlay.HandleKey(keycode)) {
                        return true;
                    }
                    Gdx.app.exit();
                    return true;
                }
                if (keycode == Input.Keys.F1) {
                    toggleDebugMode();
                    return true;
                }
                if (keycode == Input.Keys.P) {
                    togglePause();
                    return true;
                }
                if (keycode == Input.Keys.F12) {
                    saveScreenshot();
                    return true;
                }
                if (keycode == Input.Keys.R) {
                    commandSelectedUnitRandomStep();
                    return true;
                }
                return false;
            }

            @Override
            public boolean scrolled(float amountX, float amountY) {
                if (worldSelect != null)
                {
                    return true;
                }
                return neuroNetOverlay.Contains(Gdx.input.getX(), Gdx.graphics.getHeight() - Gdx.input.getY());
            }
        };

        // Мультиплексер с контроллером камеры возможен только после StartWorld;
        // во время выбора мира процессор — один адаптер.
        if (cameraController != null)
        {
            Gdx.input.setInputProcessor(new InputMultiplexer(inputAdapter, cameraController));
        }
        else
        {
            Gdx.input.setInputProcessor(inputAdapter);
        }
    }

    // Сборка мира по выбранному сценарию: ядра, панель, камера мира и летопись.
    // Вызывается из create() (мир задан явно) или из окна выбора — из render()/touchDown().
    private void StartWorld(WorldScenario chosen)
    {
        world = WorldFactory.Create(chosen, options);
        commandPanel = new CommandPanel();

        // Камера мира: OrthographicCamera + вьюпорт, занимающий только свободную от
        // командной панели область экрана (справа от неё).
        camera = new OrthographicCamera();
        viewport = new FitViewport(Gdx.graphics.getWidth(), Gdx.graphics.getHeight(), camera);
        cameraController = new RtsCameraController(camera, viewport);
        cameraController.setMapBounds(new Rectangle(0, 0, world.getWorldRight(), world.getWorldTop()));
        cameraController.updateViewport(Gdx.graphics.getWidth(), Gdx.graphics.getHeight(),
                GameWorld.COMMAND_PANEL_WIDTH);
        cameraController.centerOn(world.getWorldRight() / 2f, world.getWorldTop() / 2f);

        // Оверлей летописи строится после камеры: клик по строке ленты центрирует
        // камеру на событии, и без контроллера он остался бы просто подписью.
        chronicleOverlay = new ChronicleOverlay(world, cameraController);
        battleBeginTimer = 0f;

        // Выбор мира мог запустить мир из обработчика клика: процессор заменяется
        // на мультиплексер, чтобы контроллер камеры снова получал события.
        if (inputAdapter != null)
        {
            Gdx.input.setInputProcessor(new InputMultiplexer(inputAdapter, cameraController));
        }
    }

    // Запоминает нажатую кнопку, чтобы панель показала состояние «утоплена» в этом же кадре.
    private void pressButton(Rectangle bounds)
    {
        pressedButton.set(bounds);
        buttonPressed = true;
    }

    private void toggleDebugMode()
    {
        GameWorld.setDebugMode(!GameWorld.getDebugMode());
    }

    // Пауза останавливает симуляцию партии (GameWorld.Update), но не игру: камера,
    // выбор отряда и приказы остаются живыми, а отданное на паузе исполнится, когда
    // игрок снимет её.
    private void togglePause()
    {
        world.setPaused(!world.isPaused());
    }

    // Снимок кадра в PNG (F12): оформление правят по картинке, а Read-скриншот окна
    // захватывает не всё — читаем кадр прямо из framebuffer'а.
    private void saveScreenshot()
    {
        int width = Gdx.graphics.getBackBufferWidth();
        int height = Gdx.graphics.getBackBufferHeight();
        Pixmap pixmap = ScreenUtils.getFrameBufferPixmap(0, 0, width, height);
        FileHandle file = Gdx.files.absolute(System.getProperty("java.io.tmpdir") + File.separator + "weights-of-war.png");
        PixmapIO.writePNG(file, pixmap);
        pixmap.dispose();
        Gdx.app.log("Screenshot", file.path());
    }

    @Override
    public void render() {
        // Тёмный фон: поле боя ограничено картой, и за её краем должна быть тьма,
        // а не цвет фона окна, близкий к траве.
        ScreenUtils.clear(0.05f, 0.05f, 0.07f, 1f);

        float delta = Gdx.graphics.getDeltaTime();

        // Фаза выбора мира: мир ещё не создан, кадр — только оверлей поверх тьмы.
        // По истечении таймера оверлей сам выбирает мир по умолчанию.
        if (world == null)
        {
            WorldScenario timedOut = worldSelect.Update(delta);
            if (timedOut != null)
            {
                worldSelect = null;
                StartWorld(timedOut);
            }
            else
            {
                batch.setProjectionMatrix(uiCamera.combined);
                batch.begin();
                worldSelect.Show(batch);
                batch.end();
                return;
            }
        }

        battleBeginTimer += delta;
        world.Update();
        neuroNetOverlay.UpdateSelection(selectedUnit);
        cameraController.update(delta);
        Effects.update(delta);
        chronicleOverlay.Update(delta);
        if (world.IsGameOver() && !gameOverAnnounced) {
            gameOverAnnounced = true;
            chronicleOverlay.OnGameOver();
        }

        cameraController.getVisibleWorldRect(minimapVisibleWorld);

        // Мировой слой: рендерим через камеру мира только в свободной от панели области экрана.
        viewport.apply(false);
        batch.setProjectionMatrix(camera.combined);
        batch.begin();
        drawGrassBackground(batch);
        drawWorldBorder(batch);
        world.Show(batch);
        Effects.draw(batch);
        batch.end();
        Gdx.gl.glViewport(0, 0, Gdx.graphics.getWidth(), Gdx.graphics.getHeight());

        // UI-слой: всё остальное — один батч поверх мира. Формы рисуются теми же
        // процедурными масками, что и карточки: переход на ShapeRenderer сбрасывал бы
        // пакет посреди кадра.
        batch.setProjectionMatrix(uiCamera.combined);
        batch.begin();
        int eventCount = world.GetChronicle().GetEvents().size();
        commandPanel.Show(batch);
        commandPanel.ShowMinimap(batch, world, minimapVisibleWorld, selectedUnit);
        commandPanel.ShowControls(batch, buttonPressed ? pressedButton : null, eventCount, world.isPaused());
        commandPanel.ShowStandings(batch, world, delta);
        commandPanel.ShowSelection(batch, selectedUnit, world, buttonPressed ? pressedButton : null,
                neuroNetOverlay.IsOpen());
        commandPanel.ShowHints(batch);
        drawBattleBeginBanner(batch);
        // Баннер итога уступает место ленте: на открытой летописи он читается как
        // двойной ответ на один вопрос, и без того закрывает последние строки.
        if (!chronicleOverlay.IsOpen() && !neuroNetOverlay.IsOpen()) {
            drawGameOverBanner(batch);
            drawPauseBanner(batch);
        }
        chronicleOverlay.Show(batch);
        neuroNetOverlay.Show(batch);
        batch.end();
    }

    // Баннер начала боя: появляется над ареной и растворяется, когда игрок уже
    // разглядел расстановку.
    private void drawBattleBeginBanner(SpriteBatch batch)
    {
        // Пауза важнее приветствия: два баннера в одной точке складываются в кашу,
        // а «бой остановлен» нужно видеть сразу.
        if (battleBeginTimer >= BATTLE_BEGIN_SECONDS || world.IsGameOver() || world.isPaused())
        {
            return;
        }

        float alpha = bannerAlpha(battleBeginTimer, BATTLE_BEGIN_SECONDS);
        if (alpha <= 0f)
        {
            return;
        }
        drawBanner(batch, "Бой начался", "Фракции выводят отряды", alpha, UiTheme.ACCENT,
                -18f * (1f - Math.min(1f, battleBeginTimer / BANNER_FADE_IN)));
    }

    // Баннер итога: победитель крупно, цвет акцента — цвет фракции-победителя,
    // чтобы исход читался раньше, чем игрок успеет прочитать слова.
    private void drawGameOverBanner(SpriteBatch batch)
    {
        if (!world.IsGameOver())
        {
            return;
        }

        Fraction winner = world.GetWinner();
        Color accent = winner != null ? winner.getColor() : UiTheme.LABEL;
        drawBanner(batch, winnerTitle(), winnerSubtitle(), 1f, accent, 0f);
    }

    // Баннер паузы: состояние видно на арене, а не только на кнопке — игрок смотрит
    // на застывший бой. Подпись отвечает на «зависла ли игра»: приказ на паузе
    // принимается в очередь и догонит поле, когда паузу снимут.
    private void drawPauseBanner(SpriteBatch batch)
    {
        if (!world.isPaused() || world.IsGameOver())
        {
            return;
        }
        drawBanner(batch, "Пауза", "Бой стоит, приказы исполнятся после", 1f, UiTheme.ACCENT, 0f);
    }

    private String winnerTitle()
    {
        if (world.GetWinner() == null)
        {
            return "Ничья";
        }
        return "Бой окончен";
    }

    private String winnerSubtitle()
    {
        if (world.GetWinner() == null)
        {
            return "Обе стороны потеряли всё";
        }
        if (world.GetWinnerTeam() != null)
        {
            return "Победила команда: " + world.GetWinnerTeam();
        }
        return "Победила фракция: " + world.GetWinner().getName();
    }

    // Всплывающая плашка по центру арены: заголовок крупным шрифтом, подпись мельче.
    // Координаты считаются по свободной от панели области, иначе баннер уезжал бы
    // под командную панель на широком экране.
    private void drawBanner(SpriteBatch batch, String title, String subtitle, float alpha, Color accent, float rise)
    {
        BitmapFont titleFont = GameFonts.banner();
        BitmapFont subFont = GameFonts.body();

        float centerX = (GameWorld.COMMAND_PANEL_WIDTH + Gdx.graphics.getWidth()) / 2f;
        float centerY = Gdx.graphics.getHeight() / 2f + rise;

        float titleWidth = GameFonts.widthOf(titleFont, title);
        float subWidth = GameFonts.widthOf(subFont, subtitle);
        float blockWidth = Math.max(titleWidth, subWidth);
        float titleHeight = GameFonts.heightOf(titleFont);
        float subHeight = GameFonts.heightOf(subFont);
        float padding = 26f;
        float gap = 14f;

        float cardWidth = blockWidth + padding * 2f;
        float cardHeight = titleHeight + subHeight + gap + padding * 2f;
        float cardX = centerX - cardWidth / 2f;
        float cardY = centerY - cardHeight / 2f;

        // withAlpha пишет в переданный экземпляр: одна scratch-переменная в двух
        // аргументах делает заливку цветом рамки — плашка выходила латунной.
        UiTheme.card(batch, cardX, cardY, cardWidth, cardHeight,
                UiTheme.withAlpha(UiTheme.CARD_DARK, 0.92f * alpha, tmpColor),
                UiTheme.withAlpha(accent, 0.75f * alpha, tmpColor2), 14, 2);
        UiTheme.rect(batch, cardX + 14f, cardY + cardHeight - 5f, cardWidth - 28f, 3f,
                UiTheme.withAlpha(accent, 0.85f * alpha, tmpColor));

        // y у BitmapFont — верх строки, а не базовая линия: блок считается сверху
        // вниз, иначе подпись залезает на нижнюю половину заголовка.
        float titleTop = cardY + cardHeight - padding;
        titleFont.setColor(UiTheme.withAlpha(UiTheme.TITLE, alpha, tmpColor));
        titleFont.draw(batch, title, centerX - titleWidth / 2f, titleTop);

        subFont.setColor(UiTheme.withAlpha(UiTheme.LABEL, alpha, tmpColor));
        subFont.draw(batch, subtitle, centerX - subWidth / 2f, titleTop - titleHeight - gap);

        titleFont.setColor(Color.WHITE);
        subFont.setColor(Color.WHITE);
    }

    // Прозрачность баннера: быстрое появление, пауза, короткое затухание в конце жизни.
    private float bannerAlpha(float age, float lifetime)
    {
        if (age < BANNER_FADE_IN)
        {
            return age / BANNER_FADE_IN;
        }
        float remain = lifetime - age;
        if (remain < BANNER_FADE_OUT)
        {
            return Math.max(0f, remain / BANNER_FADE_OUT);
        }
        return 1f;
    }

    @Override
    public void resize(int width, int height)
    {
        // Мир может ещё не быть создан (окно выбора мира): контроллер камеры отсутствует.
        if (cameraController != null)
        {
            // Мир занимает только область справа от командной панели.
            cameraController.updateViewport(width, height, GameWorld.COMMAND_PANEL_WIDTH);
        }
        uiCamera.setToOrtho(false, width, height);
    }

    // Выделяет объект (юнита или здание) под указателем; снимает выделение с остальных.
    private void selectUnitAt(float x, float y)
    {
        BattleObject target = null;
        for (PlacedObject object : world.GetUnits())
        {
            if (object instanceof BattleObject && !object.IsDead())
            {
                BattleObject battleObject = (BattleObject) object;
                battleObject.setSelected(false);
                if (x >= battleObject.getX() && x <= battleObject.getX() + battleObject.getWidth() &&
                    y >= battleObject.getY() && y <= battleObject.getY() + battleObject.getHeight())
                {
                    target = battleObject;
                }
            }
        }
        if (target != null)
        {
            target.setSelected(true);
        }
        selectedUnit = target;
    }

    // Отправляет выделенного юнита к указанным мировым координатам (правый клик по области боя).
    private void commandSelectedUnit(float x, float y)
    {
        if (selectedUnit instanceof BattleUnitCommon && !selectedUnit.IsDead())
        {
            BattleUnitCommon unit = (BattleUnitCommon) selectedUnit;

            // Проверяем, кликнули ли мы на союзного юнита.
            BattleObject targetUnit = null;
            for (PlacedObject object : world.GetUnits())
            {
                if (object instanceof BattleObject && !object.IsDead())
                {
                    BattleObject battleObject = (BattleObject) object;
                    // Проверяем, находится ли точка клика внутри границ юнита.
                    if (x >= battleObject.getX() && x <= battleObject.getX() + battleObject.getWidth() &&
                        y >= battleObject.getY() && y <= battleObject.getY() + battleObject.getHeight())
                    {
                        targetUnit = battleObject;
                        break;
                    }
                }
            }

            // Если кликнули на союзного юнита и выделенный юнит - жрец, даём команду лечения.
            if (targetUnit != null && !unit.IsEnemy(targetUnit) && unit instanceof UnitPriest)
            {
                unit.ClearCommands();
                unit.AddCommand(new CommandHealTargeted((BattleUnitCommon) targetUnit));
            }
            else
            {
                // Иначе даём команду перемещения.
                unit.ClearCommands();
                unit.AddCommand(new CommandMove((int) x, (int) y));
                // Кольцо в точке приказа: без отклика клика игрок не понимает, дошла
                // ли команда до юнита или он стоит в заторе.
                Effects.spawnMove(x, y);
            }
        }
    }

    // Даёт выделенному юниту шаг в случайном направлении (клавиша R) — то же действие,
    // которое сеть выбирает выходом 11. Очередь очищается, как и при приказе правым кликом.
    private void commandSelectedUnitRandomStep()
    {
        if (selectedUnit instanceof BattleUnitCommon && !selectedUnit.IsDead())
        {
            BattleUnitCommon unit = (BattleUnitCommon) selectedUnit;
            unit.ClearCommands();
            unit.AddCommand(new CommandStepRandom());
        }
    }

    // Заполняет фон плитками текстуры травы только внутри карты: за краем поля
    // остаётся тёмный фон, и граница мира читается как граница, а не как обрыв текстуры.
    private void drawGrassBackground(SpriteBatch batch) {
        cameraController.getVisibleWorldRect(grassVisible);

        float left = Math.max(0f, grassVisible.x);
        float bottom = Math.max(0f, grassVisible.y);
        float right = Math.min(world.getWorldRight(), grassVisible.x + grassVisible.width);
        float top = Math.min(world.getWorldTop(), grassVisible.y + grassVisible.height);
        if (right <= left || top <= bottom)
        {
            return;
        }

        int startX = (int) Math.floor(left / GRASS_TILE) * GRASS_TILE;
        int startY = (int) Math.floor(bottom / GRASS_TILE) * GRASS_TILE;

        int texWidth = grassTexture.getWidth();
        int texHeight = grassTexture.getHeight();

        batch.setColor(Color.WHITE);
        for (int x = startX; x < right; x += GRASS_TILE) {
            float tileWidth = Math.min(GRASS_TILE, right - x);
            int srcWidth = Math.round(tileWidth / GRASS_TILE * texWidth);
            for (int y = startY; y < top; y += GRASS_TILE) {
                float tileHeight = Math.min(GRASS_TILE, top - y);
                int srcHeight = Math.round(tileHeight / GRASS_TILE * texHeight);
                batch.draw(grassTexture, x, y, tileWidth, tileHeight,
                        0, texHeight - srcHeight, srcWidth, srcHeight, false, false);
            }
        }
    }

    // Рамка поля боя: тёмная подложка снаружи, латунная линия по краю карты.
    private void drawWorldBorder(SpriteBatch batch)
    {
        float w = world.getWorldRight();
        float h = world.getWorldTop();
        float t = BATTLE_EDGE;

        UiTheme.rect(batch, -t * 2f, -t * 2f, w + t * 4f, t * 2f, UiTheme.SHADOW);
        UiTheme.rect(batch, -t * 2f, h, w + t * 4f, t * 2f, UiTheme.SHADOW);
        UiTheme.rect(batch, -t * 2f, -t * 2f, t * 2f, h + t * 4f, UiTheme.SHADOW);
        UiTheme.rect(batch, w, -t * 2f, t * 2f, h + t * 4f, UiTheme.SHADOW);

        UiTheme.rect(batch, -t, -t, w + t * 2f, t, UiTheme.withAlpha(UiTheme.EDGE, 0.85f, tmpColor));
        UiTheme.rect(batch, -t, h, w + t * 2f, t, UiTheme.withAlpha(UiTheme.EDGE, 0.85f, tmpColor));
        UiTheme.rect(batch, -t, -t, t, h + t * 2f, UiTheme.withAlpha(UiTheme.EDGE, 0.85f, tmpColor));
        UiTheme.rect(batch, w, -t, t, h + t * 2f, UiTheme.withAlpha(UiTheme.EDGE, 0.85f, tmpColor));
    }

    @Override
    public void dispose() {
        if (world != null)
        {
            world.SaveBestNetworks();
        }
        batch.dispose();
        GameFonts.dispose();
        UiTheme.dispose();
        TextureCache.Dispose();
    }
}
