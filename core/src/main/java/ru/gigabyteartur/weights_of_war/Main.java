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
import com.badlogic.gdx.utils.TimeUtils;
import com.badlogic.gdx.utils.viewport.FitViewport;
import java.io.File;
import java.util.ArrayList;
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
    private final static float MARQUEE_THRESHOLD = 6f;           // Пикселей, после которых ЛКМ считается рамкой, а не кликом.
    private final static float MARQUEE_EDGE = 1.5f;              // Толщина линии рамки выделения, экранных пикселей.
    private final static long DOUBLE_CLICK_MILLIS = 350L;        // Пауза между кликами, которая читается как двойной.

    private SpriteBatch batch;
    private GameWorld world;
    private CommandPanel commandPanel;
    private ChronicleOverlay chronicleOverlay;
    private final NeuroNetOverlay neuroNetOverlay = new NeuroNetOverlay();
    private boolean gameOverAnnounced = false;
    private Texture grassTexture;
    // Выделение — список: рамкой берётся отряд. Панель, мини-карта и оверлей нейросети
    // показывают одного «главного» юнита из него (primarySelected), второго состояния нет.
    private final ArrayList<BattleObject> selectedUnits = new ArrayList<BattleObject>();

    // Рамка выделения — в экранных координатах мыши (y вниз, как отдаёт Gdx): она обязана
    // идти за курсором, даже если во время драга уехать камерой на WASD.
    private float marqueeX1;
    private float marqueeY1;
    private float marqueeX2;
    private float marqueeY2;
    private boolean marqueeVisible;                 // ЛКМ удерживается в области боя.
    private boolean marqueeDragged;                 // Ушла за порог — это рамка, а не клик.
    private final Rectangle marqueeWorld = new Rectangle();

    // Память о последнем клике-одиночке: двойной — это второй клик по тому же объекту,
    // уложившийся в паузу. Рамка эту память обнуляет: драг между двумя кликами — не двойной.
    private BattleObject lastClickedObject;
    private long lastClickTime;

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
                neuroNetOverlay.UpdateSelection(primarySelected());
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
                Rectangle networkButton = commandPanel.GetNeuroNetBounds(primarySelected());
                if (button == Input.Buttons.LEFT && networkButton != null && networkButton.contains(screenX, y)) {
                    pressButton(networkButton);
                    chronicleOverlay.HandleKey(Input.Keys.ESCAPE);
                    neuroNetOverlay.Toggle(primarySelected());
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
                if (button == Input.Buttons.RIGHT)
                {
                    tmpWorld.set(cameraController.unprojectScreenPoint(screenX, screenY));
                    commandSelectedUnit(tmpWorld.x, tmpWorld.y);
                    return true;
                }
                // ЛКМ в области боя начинает рамку выделения: короткий клик остаётся
                // одиночным выделением, растянутая рамка собирает отряд.
                if (button == Input.Buttons.LEFT)
                {
                    beginMarquee(screenX, screenY);
                }
                return true;
            }

            @Override
            public boolean touchDragged(int screenX, int screenY, int pointer) {
                boolean handled = false;
                if (marqueeVisible)
                {
                    updateMarquee(screenX, screenY);
                    handled = true;
                }
                return handled;
            }

            @Override
            public boolean touchUp(int screenX, int screenY, int pointer, int button) {
                buttonPressed = false;
                // Кнопку здесь не проверяем: рамка начинается только с ЛКМ, а часть
                // бэкендов отдаёт в touchUp кнопку -1 — с проверкой рамка не закрывалась бы.
                if (marqueeVisible)
                {
                    finishMarquee(screenX, screenY);
                }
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
        // Юниты прошлого мира больше не существуют, и держать их в выборке нельзя.
        selectedUnits.clear();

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
        dropDeadSelected();
        neuroNetOverlay.UpdateSelection(primarySelected());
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
        commandPanel.ShowMinimap(batch, world, minimapVisibleWorld, primarySelected());
        commandPanel.ShowControls(batch, buttonPressed ? pressedButton : null, eventCount, world.isPaused());
        commandPanel.ShowStandings(batch, world, delta);
        commandPanel.ShowSelection(batch, primarySelected(), world, buttonPressed ? pressedButton : null,
                neuroNetOverlay.IsOpen(), selectedUnits.size());
        commandPanel.ShowHints(batch);
        drawMarquee(batch);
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
    // Побеждает последний по списку мира: юниты рисуются в этом же порядке, поэтому
    // кликаем по тому спрайту, который игрок видит поверх наложенных. Второй клик по тому
    // же объекту в пределах паузы — двойной: он собирает весь отряд этого типа.
    private void selectUnitAt(float x, float y)
    {
        clearSelection();
        BattleObject target = null;
        for (PlacedObject object : world.GetUnits())
        {
            if (object instanceof BattleObject && !object.IsDead())
            {
                BattleObject battleObject = (BattleObject) object;
                if (x >= battleObject.getX() && x <= battleObject.getX() + battleObject.getWidth() &&
                    y >= battleObject.getY() && y <= battleObject.getY() + battleObject.getHeight())
                {
                    target = battleObject;
                }
            }
        }

        long now = TimeUtils.millis();
        boolean doubleClick = target != null && target == lastClickedObject &&
                              now - lastClickTime <= DOUBLE_CLICK_MILLIS;
        lastClickedObject = target;
        lastClickTime = now;

        if (doubleClick && target instanceof BattleUnitCommon)
        {
            // Здания под двойной клик не группируются: отряд — это юниты, а правый приказ
            // зданию всё равно некуда отдать.
            ArrayList<BattleUnitCommon> group =
                    Selection.UnitsOfSameKind(world.GetUnits(), (BattleUnitCommon) target);
            Selection.ApplyFrame(group);
            // Кликнутый юнит становится главным в выборке: карточка, метка мини-карты и
            // оверлей нейросети показывают того, по кому били, а не соседнего разведчика,
            // раньше появившегося в мире. Приказ по правой кнопке уходит всей группе, как
            // и при выделении рамкой.
            selectedUnits.add(target);
            for (BattleUnitCommon unit : group)
            {
                if (unit != target)
                {
                    selectedUnits.add(unit);
                }
            }
            // Память о клике сброшена: без этого четвёртый клик подряд снова собрал бы
            // отряд, и вернуть одиночное выделение было бы нельзя.
            lastClickedObject = null;
        }
        else if (target != null)
        {
            target.setSelected(true);
            selectedUnits.add(target);
        }
    }

    // Снимает выделение со всех боевых объектов и очищает выборку. Флаг живёт на самих
    // объектах, поэтому сбрасывать его нужно перебором мира, а не по списку выборки.
    private void clearSelection()
    {
        for (PlacedObject object : world.GetUnits())
        {
            if (object instanceof BattleObject)
            {
                ((BattleObject) object).setSelected(false);
            }
        }
        selectedUnits.clear();
    }

    // ЛКМ в области боя запоминает первый угол рамки. Клик без движения остаётся кликом.
    private void beginMarquee(float screenX, float screenY)
    {
        marqueeX1 = screenX;
        marqueeY1 = screenY;
        marqueeX2 = screenX;
        marqueeY2 = screenY;
        marqueeVisible = true;
        marqueeDragged = false;
    }

    private void updateMarquee(float screenX, float screenY)
    {
        marqueeX2 = screenX;
        marqueeY2 = screenY;
        if (Math.abs(marqueeX2 - marqueeX1) > MARQUEE_THRESHOLD ||
            Math.abs(marqueeY2 - marqueeY1) > MARQUEE_THRESHOLD)
        {
            marqueeDragged = true;
        }
    }

    // Рамка отпущена: движение мыши выделяет отряд, короткий клик — объект под точкой.
    private void finishMarquee(float screenX, float screenY)
    {
        marqueeVisible = false;
        updateMarquee(screenX, screenY);
        if (marqueeDragged)
        {
            // Растянутая рамка — новый выбор, а не второй клик подряд: память о клике
            // обнуляется, иначе клик до драга и клик после него сложились бы в двойной.
            lastClickedObject = null;
            selectUnitsInMarquee();
        }
        else
        {
            tmpWorld.set(cameraController.unprojectScreenPoint(screenX, screenY));
            selectUnitAt(tmpWorld.x, tmpWorld.y);
        }
    }

    // Рамка выделения рисуется в UI-слое и в экранных координатах: привязанная к мыши,
    // она остаётся под курсором, даже если во время драга игрок уехал камерой на WASD.
    private void drawMarquee(SpriteBatch batch)
    {
        if (!marqueeVisible || !marqueeDragged)
        {
            return;
        }

        float height = Gdx.graphics.getHeight();
        float left = Math.min(marqueeX1, marqueeX2);
        float right = Math.max(marqueeX1, marqueeX2);
        float bottom = Math.min(height - marqueeY1, height - marqueeY2);
        float top = Math.max(height - marqueeY1, height - marqueeY2);
        float t = MARQUEE_EDGE;

        UiTheme.rect(batch, left, bottom, right - left, top - bottom,
                UiTheme.withAlpha(Color.WHITE, 0.10f, tmpColor));
        UiTheme.rect(batch, left, top - t, right - left, t, tmpColor2.set(UiTheme.ACCENT));
        UiTheme.rect(batch, left, bottom, right - left, t, tmpColor2.set(UiTheme.ACCENT));
        UiTheme.rect(batch, left, bottom, t, top - bottom, tmpColor2.set(UiTheme.ACCENT));
        UiTheme.rect(batch, right - t, bottom, t, top - bottom, tmpColor2.set(UiTheme.ACCENT));
    }

    // Выделение рамкой: мировой прямоугольник под обоими углами мыши, из него — юниты
    // самой многочисленной фракции, остальные выходят из выборки. Вся группа получает
    // рамку, как при клике по одному юниту.
    private void selectUnitsInMarquee()
    {
        cameraController.screenBoxToWorldBox(marqueeX1, marqueeY1, marqueeX2, marqueeY2, marqueeWorld);
        clearSelection();
        ArrayList<BattleUnitCommon> group =
                Selection.DominantFraction(Selection.UnitsInBox(world.GetUnits(), marqueeWorld));
        Selection.ApplyFrame(group);
        selectedUnits.addAll(group);
    }

    // Главный объект выборки: карточка панели, метка мини-карты и оверлей нейросети
    // показывают одного, а не весь отряд.
    private BattleObject primarySelected()
    {
        BattleObject primary = null;
        if (!selectedUnits.isEmpty())
        {
            primary = selectedUnits.get(0);
        }
        return primary;
    }

    // Смерть выводит объект из отряда: иначе главный юнит мёртв, и панель показывает
    // пустой инспектор, хотя половина группы жива и ждёт приказа.
    private void dropDeadSelected()
    {
        for (int i = selectedUnits.size() - 1; i >= 0; i--)
        {
            if (selectedUnits.get(i).IsDead())
            {
                selectedUnits.remove(i);
            }
        }
    }

    // Отправляет выбранных юнитов к мировым координатам (правый клик по области боя).
    // Приказ уходит каждому: отряд идёт туда, куда навёл мышь игрок, а не только тот,
    // чья карточка открыта в панели.
    private void commandSelectedUnit(float x, float y)
    {
        BattleObject target = targetUnderPoint(x, y);
        boolean movedAny = false;
        for (BattleObject object : selectedUnits)
        {
            if (object instanceof BattleUnitCommon && !object.IsDead())
            {
                if (commandUnit((BattleUnitCommon) object, target, x, y))
                {
                    movedAny = true;
                }
            }
        }
        if (movedAny)
        {
            // Кольцо в точке приказа: без отклика клика игрок не понимает, дошла
            // ли команда до отряда или он стоит в заторе.
            Effects.spawnMove(x, y);
        }
    }

    // Один приказ одному юниту. Возвращает true, если юнит пошёл в точку (а не лечил):
    // кольцо приказа ставится ровно раз на группу, и только когда группа куда-то идёт.
    private boolean commandUnit(BattleUnitCommon unit, BattleObject target, float x, float y)
    {
        boolean marching = true;
        unit.ClearCommands();
        // Жрец, посланный на союзника, лечит его вместо перехода. Здание лечить нельзя,
        // поэтому цель — только юнит.
        if (target instanceof BattleUnitCommon && !unit.IsEnemy(target) && unit instanceof UnitPriest)
        {
            unit.AddCommand(new CommandHealTargeted((BattleUnitCommon) target));
            marching = false;
        }
        else
        {
            unit.AddCommand(new CommandMove((int) x, (int) y));
        }
        return marching;
    }

    // Живой объект под мировой точкой или null. Берётся первый из списка мира — как
    // выбирала цель и прежняя одиночная версия приказа.
    private BattleObject targetUnderPoint(float x, float y)
    {
        BattleObject found = null;
        for (PlacedObject object : world.GetUnits())
        {
            if (object instanceof BattleObject && !object.IsDead())
            {
                BattleObject battleObject = (BattleObject) object;
                if (x >= battleObject.getX() && x <= battleObject.getX() + battleObject.getWidth() &&
                    y >= battleObject.getY() && y <= battleObject.getY() + battleObject.getHeight())
                {
                    found = battleObject;
                    break;
                }
            }
        }
        return found;
    }

    // Даёт выделенному юниту шаг в случайном направлении (клавиша R) — то же действие,
    // которое сеть выбирает выходом 11. Очередь очищается, как и при приказе правым кликом.
    // Один юнит, а не отряд: R проверяет сеть того объекта, что открыт в оверлее.
    private void commandSelectedUnitRandomStep()
    {
        BattleObject selected = primarySelected();
        if (selected instanceof BattleUnitCommon && !selected.IsDead())
        {
            BattleUnitCommon unit = (BattleUnitCommon) selected;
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
