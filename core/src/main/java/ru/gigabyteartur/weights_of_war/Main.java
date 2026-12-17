package ru.gigabyteartur.weights_of_war;

import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.InputAdapter;
import com.badlogic.gdx.InputMultiplexer;
import ru.gigabyteartur.weights_of_war.commands.CommandMove;
import ru.gigabyteartur.weights_of_war.commands.CommandHealTargeted;
import ru.gigabyteartur.weights_of_war.commands.CommandStepRandom;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.freetype.FreeTypeFontGenerator;
import com.badlogic.gdx.graphics.g2d.freetype.FreeTypeFontGenerator.FreeTypeFontParameter;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.ScreenUtils;
import com.badlogic.gdx.utils.viewport.FitViewport;
import java.io.File;
import ru.gigabyteartur.weights_of_war.units.BattleUnitCommon;
import ru.gigabyteartur.weights_of_war.units.UnitArcher;
import ru.gigabyteartur.weights_of_war.units.UnitPriest;
import ru.gigabyteartur.weights_of_war.units.UnitScout;
import ru.gigabyteartur.weights_of_war.units.UnitShieldman;
import ru.gigabyteartur.weights_of_war.units.UnitSwordman;

/** {@link com.badlogic.gdx.ApplicationListener} implementation shared by all platforms. */
public class Main extends ApplicationAdapter {
    // Травяной тайл рисуется мельче своей текстуры (512 px -> 120 мировых единиц), чтобы
    // травинки были заметно мельче юнита (25 единиц).
    private static final int GRASS_TILE = 120;

    private SpriteBatch batch;
    private GameWorld world;
    private CommandPanel commandPanel;
    private Texture grassTexture;
    private BattleObject selectedUnit;

    private OrthographicCamera camera;
    private OrthographicCamera uiCamera;
    private FitViewport viewport;
    private RtsCameraController cameraController;
    private final Vector2 tmpWorld = new Vector2();
    private final Rectangle minimapVisibleWorld = new Rectangle();          // Видимая камере область мира для рамки на мини-карте.

    private BitmapFont font;
    private ShapeRenderer shapeRenderer;
    private Rectangle exitButtonBounds;
    private Rectangle debugButtonBounds;
    private float textX;
    private float textY;
    private float battleBeginTimer = 0f;

    @Override
    public void create() {
        batch = new SpriteBatch();
        world = new GameWorld();
        world.InitTeams();
        commandPanel = new CommandPanel();
        grassTexture = TextureCache.GetTexture("grass.png", true);

        // Камера мира: OrthographicCamera + вьюпорт, занимающий только свободную от
        // командной панели область экрана (справа от неё).
        camera = new OrthographicCamera();
        viewport = new FitViewport(Gdx.graphics.getWidth(), Gdx.graphics.getHeight(), camera);
        cameraController = new RtsCameraController(camera, viewport);
        cameraController.setMapBounds(new Rectangle(0, 0, GameWorld.MAP_WIDTH, GameWorld.MAP_HEIGHT));
        cameraController.updateViewport(Gdx.graphics.getWidth(), Gdx.graphics.getHeight(),
                GameWorld.COMMAND_PANEL_WIDTH);
        cameraController.centerOn(GameWorld.MAP_WIDTH / 2f, GameWorld.MAP_HEIGHT / 2f);

        // Отдельная экранная камера для UI (панель, кнопки, текст) — не зависит от камеры мира.
        uiCamera = new OrthographicCamera();
        uiCamera.setToOrtho(false, Gdx.graphics.getWidth(), Gdx.graphics.getHeight());

        font = createFont();
        font.getData().setScale(2f);

        shapeRenderer = new ShapeRenderer();

        float buttonWidth = 140f;
        float buttonHeight = 45f;
        // Мини-карта рисуется в самом верху панели; кнопки Exit и «Отладка» выводятся
        // под ней, чтобы не залезать на мини-карту.
        float belowMinimapTop = CommandPanel.GetBelowMinimapTop();

        // Кнопка Exit на командной панели слева (по центру, сразу под мини-картой).
        exitButtonBounds = new Rectangle(
                (GameWorld.COMMAND_PANEL_WIDTH - buttonWidth) / 2f,
                belowMinimapTop - buttonHeight,
                buttonWidth,
                buttonHeight);

        GlyphLayout layout = new GlyphLayout();
        layout.setText(font, "Exit");
        textX = exitButtonBounds.x + (exitButtonBounds.width - layout.width) / 2f;
        textY = exitButtonBounds.y + (exitButtonBounds.height + layout.height) / 2f;

        // Кнопка-переключатель «Режим отладки» под кнопкой Exit.
        float debugButtonWidth = 220f;
        debugButtonBounds = new Rectangle(
                (GameWorld.COMMAND_PANEL_WIDTH - debugButtonWidth) / 2f,
                exitButtonBounds.y - buttonHeight - 10f,
                debugButtonWidth,
                buttonHeight);

        InputAdapter selectionAdapter = new InputAdapter() {
            @Override
            public boolean touchDown(int screenX, int screenY, int pointer, int button) {
                float y = Gdx.graphics.getHeight() - screenY;
                if (exitButtonBounds.contains(screenX, y)) {
                    Gdx.app.exit();
                    return true;
                }
                if (debugButtonBounds.contains(screenX, y)) {
                    GameWorld.setDebugMode(!GameWorld.getDebugMode());
                    return true;
                }
                // Клик по командной панели — не область боя.
                if (screenX < GameWorld.COMMAND_PANEL_WIDTH) {
                    // Клик по мини-карте: центрируем камеру мира на выбранной точке.
                    Vector2 minimapPoint = commandPanel.GetMiniMap().ScreenClickToWorld(screenX, (int) y);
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
            public boolean keyDown(int keycode) {
                if (keycode == Input.Keys.ESCAPE) {
                    Gdx.app.exit();
                    return true;
                }
                if (keycode == Input.Keys.R) {
                    commandSelectedUnitRandomStep();
                    return true;
                }
                return false;
            }
        };

        Gdx.input.setInputProcessor(new InputMultiplexer(cameraController, selectionAdapter));
    }

    @Override
    public void render() {
        ScreenUtils.clear(0.15f, 0.15f, 0.2f, 1f);

        float delta = Gdx.graphics.getDeltaTime();
        battleBeginTimer += delta;
        world.Update();
        cameraController.update(delta);

        // Мировой слой: рендерим через камеру мира только в свободной от панели области экрана.
        viewport.apply(false);
        batch.setProjectionMatrix(camera.combined);
        batch.begin();
        drawGrassBackground(batch);
        world.Show(batch);
        batch.end();
        Gdx.gl.glViewport(0, 0, Gdx.graphics.getWidth(), Gdx.graphics.getHeight());

        // UI-слой: рендерим в экранных координатах поверх мира.
        // Фон командной панели — текстура кладки, поэтому рисуется батчем до шейпов.
        batch.setProjectionMatrix(uiCamera.combined);
        batch.begin();
        commandPanel.Show(batch);
        batch.end();

        shapeRenderer.setProjectionMatrix(uiCamera.combined);
        shapeRenderer.begin(ShapeRenderer.ShapeType.Filled);

        // Мини-карта 250x250 в верхней части командной панели.
        cameraController.getVisibleWorldRect(minimapVisibleWorld);
        commandPanel.ShowMinimap(shapeRenderer, world, minimapVisibleWorld);

        // Кнопка выхода.
        shapeRenderer.setColor(0.2f, 0.2f, 0.2f, 0.9f);
        shapeRenderer.rect(exitButtonBounds.x, exitButtonBounds.y, exitButtonBounds.width, exitButtonBounds.height);

        // Кнопка-переключатель «Режим отладки»: зелёная при включённом режиме, тёмная при выключенном.
        if (GameWorld.getDebugMode())
        {
            shapeRenderer.setColor(0.15f, 0.5f, 0.15f, 0.9f);
        }
        else
        {
            shapeRenderer.setColor(0.2f, 0.2f, 0.2f, 0.9f);
        }
        shapeRenderer.rect(debugButtonBounds.x, debugButtonBounds.y, debugButtonBounds.width, debugButtonBounds.height);
        shapeRenderer.end();

        batch.setProjectionMatrix(uiCamera.combined);
        batch.begin();
        font.draw(batch, "Exit", textX, textY);
        drawDebugButtonLabel(batch);
        commandPanel.ShowUnitInfo(batch, font, selectedUnit, world);
        batch.end();

        // Сообщение «Battle begin» в начале партии (первые 3 секунды).
        if (battleBeginTimer < 3f)
        {
            String beginText = "Battle begin";
            GlyphLayout layout = new GlyphLayout();
            layout.setText(font, beginText);
            float x = (Gdx.graphics.getWidth() - layout.width) / 2f;
            float y = Gdx.graphics.getHeight() / 2f;

            batch.begin();
            font.draw(batch, beginText, x, y);
            batch.end();
        }

        // Сообщение о победителе при завершении игры.
        if (world.IsGameOver())
        {
            String winnerText;
            if (world.GetWinner() == null)
            {
                winnerText = "Ничья";
            }
            else if (world.GetWinnerTeam() != null)
            {
                winnerText = "Победила команда: " + world.GetWinnerTeam();
            }
            else
            {
                winnerText = "Победила фракция: " + world.GetWinner().getName();
            }

            GlyphLayout layout = new GlyphLayout();
            layout.setText(font, winnerText);
            float x = (Gdx.graphics.getWidth() - layout.width) / 2f;
            float y = Gdx.graphics.getHeight() / 2f;

            batch.begin();
            font.draw(batch, winnerText, x, y);
            batch.end();
        }
    }

    @Override
    public void resize(int width, int height)
    {
        // Мир занимает только область справа от командной панели.
        cameraController.updateViewport(width, height, GameWorld.COMMAND_PANEL_WIDTH);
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

    // Отрисовывает подпись кнопки-переключателя «Режим отладки».
    private void drawDebugButtonLabel(SpriteBatch batch)
    {
        float prevScaleX = font.getData().scaleX;
        float prevScaleY = font.getData().scaleY;
        font.getData().setScale(1f);

        String text;
        if (GameWorld.getDebugMode())
        {
            text = "Отладка: вкл";
        }
        else
        {
            text = "Отладка: выкл";
        }
        GlyphLayout layout = new GlyphLayout();
        layout.setText(font, text);
        float x = debugButtonBounds.x + (debugButtonBounds.width - layout.width) / 2f;
        float y = debugButtonBounds.y + (debugButtonBounds.height + layout.height) / 2f;
        font.draw(batch, text, x, y);

        font.getData().setScale(prevScaleX, prevScaleY);
    }

    // Заполняет фон плитками текстуры травы по видимой области мира.
    private void drawGrassBackground(SpriteBatch batch) {
        Rectangle visible = new Rectangle();
        cameraController.getVisibleWorldRect(visible);

        int startX = (int) Math.floor(visible.x / GRASS_TILE) * GRASS_TILE;
        int startY = (int) Math.floor(visible.y / GRASS_TILE) * GRASS_TILE;

        batch.setColor(Color.WHITE);
        for (int x = startX; x < visible.x + visible.width; x += GRASS_TILE) {
            for (int y = startY; y < visible.y + visible.height; y += GRASS_TILE) {
                batch.draw(grassTexture, x, y, GRASS_TILE, GRASS_TILE);
            }
        }
    }

    // Создаёт шрифт с поддержкой кириллицы через FreeType.
    private BitmapFont createFont() {
        String[] fontPaths = {
            "C:\\Windows\\Fonts\\arial.ttf",
            "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf",
            "/System/Library/Fonts/Helvetica.ttc"
        };

        for (String path : fontPaths) {
            try {
                FreeTypeFontGenerator generator = new FreeTypeFontGenerator(Gdx.files.absolute(path));
                FreeTypeFontParameter param = new FreeTypeFontParameter();
                param.size = 32;
                param.characters = FreeTypeFontGenerator.DEFAULT_CHARS
                    + "АБВГДЕЁЖЗИЙКЛМНОПРСТУФХЦЧШЩЪЫЬЭЮЯ"
                    + "абвгдеёжзийклмнопрстуфхцчшщъыьэюя";
                BitmapFont font = generator.generateFont(param);
                generator.dispose();
                return font;
            } catch (Exception e) {
                // Пробуем следующий путь.
            }
        }

        return new BitmapFont();
    }

    @Override
    public void dispose() {
        world.SaveBestNetworks();
        batch.dispose();
        font.dispose();
        shapeRenderer.dispose();
        TextureCache.Dispose();
    }
}
