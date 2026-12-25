package ru.gigabyteartur.weights_of_war;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.math.Rectangle;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.function.ToIntFunction;
import ru.gigabyteartur.weights_of_war.Sensors.SensorCommon;
import ru.gigabyteartur.weights_of_war.buildings.BattleBuildingCommon;
import ru.gigabyteartur.weights_of_war.buildings.BuildingBallista;
import ru.gigabyteartur.weights_of_war.buildings.BuildingCannon;
import ru.gigabyteartur.weights_of_war.buildings.BuildingBarbarianCamp;
import ru.gigabyteartur.weights_of_war.buildings.BuildingCapturableNeutral;
import ru.gigabyteartur.weights_of_war.buildings.BuildingCore;
import ru.gigabyteartur.weights_of_war.buildings.BuildingEngineersWorkshop;
import ru.gigabyteartur.weights_of_war.buildings.BuildingGoldMine;
import ru.gigabyteartur.weights_of_war.buildings.BuildingLifeWell;
import ru.gigabyteartur.weights_of_war.buildings.BuildingMedicalTent;
import ru.gigabyteartur.weights_of_war.buildings.BuildingOutpost;
import ru.gigabyteartur.weights_of_war.buildings.BuildingTower;
import ru.gigabyteartur.weights_of_war.commands.CommandUnit;
import ru.gigabyteartur.weights_of_war.ui.GameFonts;
import ru.gigabyteartur.weights_of_war.ui.NeuroNetOverlay;
import ru.gigabyteartur.weights_of_war.ui.UiTheme;
import ru.gigabyteartur.weights_of_war.ui.UiWidgets;
import ru.gigabyteartur.weights_of_war.units.BattleUnitCommon;
import ru.gigabyteartur.weights_of_war.units.UnitArcher;
import ru.gigabyteartur.weights_of_war.units.UnitPriest;
import ru.gigabyteartur.weights_of_war.units.UnitScout;
import ru.gigabyteartur.weights_of_war.units.UnitShieldman;
import ru.gigabyteartur.weights_of_war.units.UnitSwordman;

// Командная панель слева: занимает область экрана, свободную от мира
// (область просмотра мира смещена вправо на COMMAND_PANEL_WIDTH, см. RtsCameraController).
//
// Вся геометрия панели живёт здесь, а не в Main: мини-карта, кнопки, сводка и
// карточка выбранного объекта привязаны друг к другу сверху вниз, и пересчёт их
// при resize в двух местах неизбежно разошёлся бы.
public class CommandPanel
{
    public final static float PADDING = 12f;                                  // Поле между краем панели и содержимым, px.
    public final static float BUTTON_HEIGHT = 38f;                            // Высота кнопок, px.
    public final static float BUTTONS_GAP = 10f;                              // Зазор между кнопками, px.
    public final static float SECTION_GAP = 8f;                               // Зазор между секциями панели, px.
    public final static float STANDING_ROW = 21f;                             // Строка сводки по фракции, px.

    // Ширина кнопки паузы: подпись «Пауза» занимает 61 px, ещё 16 px — поля кнопки
    // (UiWidgets.button обрезает строку по bounds.width - 16). Остаток ряда, 188 px,
    // оставляет «Летопись (1024)» (172 px подписи) целиком: многоточие в счётчике
    // событий читается как обрезанный баг.
    private final static float PAUSE_BUTTON_WIDTH = 78f;

    private final static float REBUILD_STANDINGS_PERIOD = 0.25f;              // Частота пересчёта сводки, сек.
    private final static float STAT_ROW = 24f;                                // Строка метрик выбранного объекта, px.
    private final static float HINT_ROW = 17f;                                // Строка подсказки, px.
    private final static float STANDINGS_HEADER = 85f;                        // От верха карточки до первой строки, px.
    private final static float STANDING_NAME = 88f;                           // Ширина колонки названия фракции, px.
    private final static float STANDING_NAME_INDENT = 15f;                    // Отступ имени после значка фракции, px.
    private final static float STANDING_FIT_COLUMN = 76f;                     // Правый край колонки фитеса от края, px.
    private final static float STANDING_FORCES_COLUMN = 38f;                  // Правый край колонки сил от края, px.
    private final static float INSPECTOR_FOOTER = 42f;                        // Отступ служебной строки низа инспектора, px.
    private final static float HEALTH_BAR = 9f;                               // Толщина полосы здоровья в инспекторе, px.
    private final static float PORTRAIT_SIZE = 240f;                          // Предельный размер портрета объекта, px.
    private final static float PORTRAIT_MIN_ROOM = 110f;                      // Меньше этого места портрет не рисуется, px.
    private final static int ATTACK_TARGET_ROWS = 4;                          // Строок списка целей не больше.
    private final static float ATTACK_TARGET_ROW = 20f;                       // Шаг строк списка целей, px.
    private final static int SUMMARY_ROWS = 4;                                // Строки сводки в пустом инспекторе.

    // Кирпичный тайл 512 px рисуется мельче своего пиксельного размера (как трава
    // в мире): кирпич 128x64 px текстуры становится 64x32 px на экране.
    private final static float BRICK_TILE = 256f;
    private final static float PANEL_SHADOW_WIDTH = 18f;                      // Тень панели на поле боя, px.

    private final static String NO_TEAM = "нет";                              // Подпись фракции без команды.
    private final static String NO_FACTION = "Нет";
    private final static String NO_OWNER = "нейтральное";                      // Владелец здания, которое ещё не захвачено.
    private final static String NO_VALUE = "—";                               // Метрики нет: цель не выбрана, ядро разрушено.

    // Подсказки короче ширины панели по замеру, а не «на глаз»: при шрифте 15 px в
    // строку 256 px (панель минус поля карточки) прежняя «F1 — отладка, Esc —
    // закрыть/выйти» не влезала и обрезалась многоточием, а оно читается как
    // «разработчик не померил». Про F1 здесь не говорят: состояние отладки написано
    // прямо на кнопке.
    private final static String[] HINTS = {
        "WASD, края, колесо — камера",
        "ЛКМ — выбор, ПКМ — приказ",
        "рамка ЛКМ — выделить отряд",
        "Esc — закрыть, P — пауза"
    };

    // Классы юнитов, по которым ядро хранит чемпионов. Порядок строк таблицы
    // фиксирован, чтобы карточка не «прыгала» между партиями; фитнесс сохранённой
    // сети читается из конкретного слота ядра — те же числа, что и раньше.
    private final static NetRow[] NET_ROWS = {
        new NetRow("Мечник", UnitSwordman.class, BuildingCore::getNetSwordmanFit),
        new NetRow("Лучник", UnitArcher.class, BuildingCore::getNetArcherFit),
        new NetRow("Щитовик", UnitShieldman.class, BuildingCore::getNetShieldmanFit),
        new NetRow("Жрец", UnitPriest.class, BuildingCore::getNetPriestFit),
        new NetRow("Разведчик", UnitScout.class, BuildingCore::getNetScoutFit)
    };

    private final MiniMap miniMap = new MiniMap();                            // Мини-карта в верхней части панели.
    private final ArrayList<Standing> standings = new ArrayList<Standing>();  // Сводка по фракциям.
    private final Rectangle exitBounds = new Rectangle();
    private final Rectangle debugBounds = new Rectangle();
    private final Rectangle pauseBounds = new Rectangle();
    private final Rectangle chronicleBounds = new Rectangle();
    private final Rectangle buttonsRect = new Rectangle();
    private final Rectangle standingsRect = new Rectangle();
    private final Rectangle infoRect = new Rectangle();
    private final Rectangle hintsRect = new Rectangle();
    private final Color tmpColor = new Color();

    private Texture brickTexture;                                             // Бесшовная белая кладка (assets/bricks.png), грузится при первой отрисовке.
    private float standingsAge = Float.MAX_VALUE;                             // Время с последнего пересчёта сводки.

    // ------------------------------------------------------------------ геометрия

    // Y-координата верха области под мини-картой: всё остальное выводится ниже неё.
    public static float GetBelowMinimapTop()
    {
        return MiniMap.GetBelowTop();
    }

    // Мини-карта командной панели (отриска и обработка кликов).
    public MiniMap GetMiniMap()
    {
        return miniMap;
    }

    // Прямоугольник кнопки выхода (пересчитывается под текущий размер экрана).
    public Rectangle GetExitBounds()
    {
        layoutButtons();
        return new Rectangle(exitBounds.x, exitBounds.y, exitBounds.width, exitBounds.height);
    }

    // Прямоугольник кнопки-переключателя «Режим отладки».
    public Rectangle GetDebugBounds()
    {
        layoutButtons();
        return new Rectangle(debugBounds.x, debugBounds.y, debugBounds.width, debugBounds.height);
    }

    // Прямоугольник кнопки «Пауза» — останавливает симуляцию боя, не выходя из игры.
    public Rectangle GetPauseBounds()
    {
        layoutButtons();
        return new Rectangle(pauseBounds.x, pauseBounds.y, pauseBounds.width, pauseBounds.height);
    }

    // Прямоугольник кнопки «Летопись» — вызывает ленту событий поверх боя.
    public Rectangle GetChronicleBounds()
    {
        layoutButtons();
        return new Rectangle(chronicleBounds.x, chronicleBounds.y, chronicleBounds.width, chronicleBounds.height);
    }

    public Rectangle GetNeuroNetBounds(BattleObject selected)
    {
        if (!NeuroNetOverlay.IsAvailable(selected))
        {
            return null;
        }
        layoutInfo();
        return new Rectangle(infoRect.x + 8f, infoRect.y + infoRect.height - BUTTON_HEIGHT - 8f,
                infoRect.width - 16f, BUTTON_HEIGHT);
    }

    // Кнопки встают под мини-карту в два ряда: первый — выход и отладка, второй —
    // пауза и летопись. Два этажа вместо трёх столбцов потому, что подписи
    // «Отладка: выкл» и «Летопись (1024)» в узкий столбец не влезают, а многоточие
    // в счётчике событий читается как обрезанный баг. Третий ряд отнял бы у карточки
    // выбранного объекта 48 px, которых на 720p и без того нет.
    private void layoutButtons()
    {
        float y = GetBelowMinimapTop() - SECTION_GAP - BUTTON_HEIGHT;
        float width = GameWorld.COMMAND_PANEL_WIDTH - PADDING * 2f - BUTTONS_GAP;
        float exitWidth = Math.round(width * 0.34f);

        exitBounds.set(PADDING, y, exitWidth, BUTTON_HEIGHT);
        debugBounds.set(PADDING + exitWidth + BUTTONS_GAP, y, width - exitWidth, BUTTON_HEIGHT);

        float secondRow = y - BUTTONS_GAP - BUTTON_HEIGHT;
        pauseBounds.set(PADDING, secondRow, PAUSE_BUTTON_WIDTH, BUTTON_HEIGHT);
        chronicleBounds.set(PADDING + PAUSE_BUTTON_WIDTH + BUTTONS_GAP, secondRow,
                width - PAUSE_BUTTON_WIDTH, BUTTON_HEIGHT);
        buttonsRect.set(PADDING, secondRow, GameWorld.COMMAND_PANEL_WIDTH - PADDING * 2f,
                BUTTON_HEIGHT * 2f + BUTTONS_GAP);
    }

    private void layoutStandings()
    {
        layoutButtons();
        float top = buttonsRect.y - SECTION_GAP;
        // Шапка секции + строка колонок + строки фракций.
        float height = STANDINGS_HEADER + Math.max(1, standings.size()) * STANDING_ROW;
        standingsRect.set(PADDING, top - height, GameWorld.COMMAND_PANEL_WIDTH - PADDING * 2f, height);
    }

    // Карточка выбранного объекта занимает всё между сводкой и подсказками: список
    // умещается целиком или обрезается по границе карточки, а не уходит за край экрана.
    private void layoutInfo()
    {
        layoutStandings();
        // Верхний и нижний поля карточки: строки шрифта занимают место ниже своей y,
        // поэтому без нижнего поля последняя подсказка вылезает за край плашки.
        float hintsHeight = 12f + HINTS.length * HINT_ROW + 8f;
        hintsRect.set(PADDING, PADDING, GameWorld.COMMAND_PANEL_WIDTH - PADDING * 2f, hintsHeight);

        float top = standingsRect.y - SECTION_GAP;
        float bottom = hintsRect.y + hintsRect.height + SECTION_GAP;
        infoRect.set(PADDING, bottom, GameWorld.COMMAND_PANEL_WIDTH - PADDING * 2f, Math.max(60f, top - bottom));
    }

    // -------------------------------------------------------------- отрисовка слоёв

    // Отрисовывает фон командной панели: бесшовная белая кирпичная кладка замощает
    // её область экрана, поверх идёт затемняющая вуаль — по светлой кладке тёмные
    // плашки читаются как выбитые в камне, а светлый текст на них не спорит с фоном.
    // Крайние плитки обрезаются исходным прямоугольником текстуры, а не квадом:
    // узор продолжается через границу плитки, поэтому швов нет ни на стыках тайлов,
    // ни на краях панели.
    public void Show(SpriteBatch batch)
    {
        if (brickTexture == null)
        {
            brickTexture = TextureCache.GetTexture("bricks.png", true);
        }

        float height = Gdx.graphics.getHeight();
        int texWidth = brickTexture.getWidth();
        int texHeight = brickTexture.getHeight();

        batch.setColor(Color.WHITE);
        for (float y = 0; y < height; y += BRICK_TILE)
        {
            float tileHeight = Math.min(BRICK_TILE, height - y);
            int srcHeight = Math.round(tileHeight / BRICK_TILE * texHeight);
            for (float x = 0; x < GameWorld.COMMAND_PANEL_WIDTH; x += BRICK_TILE)
            {
                float tileWidth = Math.min(BRICK_TILE, GameWorld.COMMAND_PANEL_WIDTH - x);
                int srcWidth = Math.round(tileWidth / BRICK_TILE * texWidth);
                batch.draw(brickTexture, x, y, tileWidth, tileHeight,
                        0, texHeight - srcHeight, srcWidth, srcHeight, false, false);
            }
        }

        UiTheme.rect(batch, 0, 0, GameWorld.COMMAND_PANEL_WIDTH, height, UiTheme.SCRIM);
        UiTheme.rect(batch, GameWorld.COMMAND_PANEL_WIDTH - 2f, 0, 2f, height,
                UiTheme.withAlpha(UiTheme.EDGE, 0.5f, tmpColor));

        // Тень на поле: без неё панель выглядит наклейкой поверх карты.
        batch.setColor(UiTheme.SHADOW);
        batch.draw(UiTheme.edgeShadow((int) PANEL_SHADOW_WIDTH),
                GameWorld.COMMAND_PANEL_WIDTH, 0, PANEL_SHADOW_WIDTH, height);
        batch.setColor(Color.WHITE);
    }

    // Мини-карта в верхней части панели.
    public void ShowMinimap(SpriteBatch batch, GameWorld world, Rectangle visibleWorld, BattleObject selected)
    {
        miniMap.Show(batch, world, visibleWorld, selected);
    }

    // Кнопки панели. pressedBounds — прямоугольник кнопки под нажатой левой кнопкой
    // мыши (null, если нигде): нажатие видно в тот же кадр, а не только по результату.
    // eventCount — длина летописи: кнопка показывает, есть ли что читать. paused —
    // стоит ли симуляция: слово на кнопке называет действие, а не состояние, поэтому
    // состояние показывают цвет кнопки и баннер над ареной (см. Main).
    public void ShowControls(SpriteBatch batch, Rectangle pressedBounds, int eventCount, boolean paused)
    {
        layoutButtons();
        float mouseX = Gdx.input.getX();
        float mouseY = Gdx.graphics.getHeight() - Gdx.input.getY();

        UiWidgets.button(batch, GameFonts.body(), exitBounds, "Выход", mouseX, mouseY,
                pressedBounds != null && pressedBounds.overlaps(exitBounds), UiTheme.HP_LOW);
        UiWidgets.button(batch, GameFonts.body(), debugBounds, DebugCaption(), mouseX, mouseY,
                pressedBounds != null && pressedBounds.overlaps(debugBounds),
                GameWorld.getDebugMode() ? UiTheme.HP_HIGH : UiTheme.LABEL);
        UiWidgets.button(batch, GameFonts.body(), pauseBounds, "Пауза", mouseX, mouseY,
                pressedBounds != null && pressedBounds.overlaps(pauseBounds),
                paused ? UiTheme.ACCENT : UiTheme.LABEL);
        UiWidgets.button(batch, GameFonts.body(), chronicleBounds, ChronicleCaption(eventCount), mouseX, mouseY,
                pressedBounds != null && pressedBounds.overlaps(chronicleBounds), UiTheme.STEEL);
    }

    // Подпись кнопки летописи: число записей прямо в названии, потому что «есть ли
    // что читать» игрок спрашивает ещё до клика. Нуль показывается честно — пустая
    // лента в первые секунды боя тоже ответ.
    public static String ChronicleCaption(int eventCount)
    {
        return "Летопись (" + eventCount + ")";
    }

    // Подпись кнопки отладки: состояние написано прямо на кнопке, потому что по
    // одному лишь цвету различить «вкл» и «выкл» на скриншоте невозможно.
    private String DebugCaption()
    {
        return GameWorld.getDebugMode() ? "Отладка: вкл" : "Отладка: выкл";
    }

    // Сводка по фракциям: чьё ядро живо, сколько сил на поле, какой фитнесс и
    // поколение достигнуты. Заменяет догадки о том, кто сейчас выигрывает.
    public void ShowStandings(SpriteBatch batch, GameWorld world, float delta)
    {
        standingsAge += delta;
        if (standingsAge >= REBUILD_STANDINGS_PERIOD)
        {
            standingsAge = 0f;
            RebuildStandings(world);
        }

        layoutStandings();
        UiWidgets.card(batch, standingsRect.x, standingsRect.y, standingsRect.width, standingsRect.height);

        BitmapFont font = GameFonts.small();
        BitmapFont titleFont = GameFonts.title();
        float x = standingsRect.x + 6f;
        float right = standingsRect.x + standingsRect.width - 8f;

        // Отступы считаются от ВЕРХА строки: font.draw ставит текст ниже y, поэтому
        // «y минус 26» — это не зазор, а половина следующей строки, и строки ползут
        // друг на друга.
        float titleY = standingsRect.y + standingsRect.height - 14f;
        UiWidgets.sectionTitle(batch, titleFont, x + 2f, titleY, "Фракции", UiTheme.ACCENT);

        // Шапка колонок: без неё «17» и «G7» неотличимы друг от друга. Заголовки
        // выровнены по правому краю своих значений — иначе подпись уезжает от числа.
        float headerY = titleY - GameFonts.heightOf(titleFont) - 12f;
        drawStandingColumns(batch, font, x, right, headerY);

        float y = headerY - GameFonts.heightOf(font) - 12f;
        for (int i = 0; i < standings.size(); i++)
        {
            drawStanding(batch, font, standings.get(i), x, right, y);
            y -= STANDING_ROW;
        }
    }

    // Строка заголовков колонок значений и разделитель под ней.
    private void drawStandingColumns(SpriteBatch batch, BitmapFont font, float x, float right, float y)
    {
        font.setColor(UiTheme.LABEL);
        drawValue(batch, font, "фит", UiTheme.LABEL, fitColumn(right), y);
        drawValue(batch, font, "сил", UiTheme.LABEL, forcesColumn(right), y);
        drawValue(batch, font, "пок", UiTheme.LABEL, right, y);
        font.setColor(Color.WHITE);

        UiWidgets.divider(batch, x, y - GameFonts.heightOf(font) - 5f, right - x);
    }

    // Одна строка сводки: значок и имя фракции с названием команды в скобках, затем
    // значения по правым краям колонок.
    private void drawStanding(SpriteBatch batch, BitmapFont font, Standing standing, float x, float right, float y)
    {
        float centerY = y - GameFonts.heightOf(font) * 0.32f;

        UiWidgets.factionDot(batch, x + 5f, centerY, 8f, standing.faction.getColor());
        font.setColor(standing.coreAlive ? UiTheme.TITLE : UiTheme.HP_LOW);
        String name = standing.faction.getName() + TeamSuffix(standing.faction);
        font.draw(batch, UiWidgets.fitText(font, name, STANDING_NAME), x + STANDING_NAME_INDENT, y);
        font.setColor(Color.WHITE);

        drawValue(batch, font, String.valueOf(standing.fit),
                standing.fit > 0 ? UiTheme.VALUE : UiTheme.LABEL, fitColumn(right), y);

        // Без живых юнитов фракция ещё держится на башнях — показываем сумму.
        int forces = standing.units + standing.towers;
        drawValue(batch, font, String.valueOf(forces),
                standing.units > 0 ? UiTheme.VALUE : UiTheme.LABEL, forcesColumn(right), y);

        String generation = standing.generation > 0 ? "G" + standing.generation : "—";
        drawValue(batch, font, generation,
                standing.generation > 1 ? UiTheme.ACCENT : UiTheme.LABEL, right, y);
    }

    // Число по правому краю своей колонки.
    private void drawValue(SpriteBatch batch, BitmapFont font, String value, Color color, float right, float y)
    {
        font.setColor(color);
        font.draw(batch, value, right - GameFonts.widthOf(font, value), y);
        font.setColor(Color.WHITE);
    }

    private float fitColumn(float right)
    {
        return right - STANDING_FIT_COLUMN;
    }

    private float forcesColumn(float right)
    {
        return right - STANDING_FORCES_COLUMN;
    }

    // Карточка выбранного объекта. groupCount — размер выборки: рамкой выделяется отряд,
    // а карточка остаётся одного «главного» юнита, и без счётчика игрок не видел бы,
    // кому именно уйдёт приказ.
    public void ShowSelection(SpriteBatch batch, BattleObject selected, GameWorld world,
                              Rectangle pressedBounds, boolean networkOpen, int groupCount)
    {
        layoutInfo();
        // Полоса целиком, а не «по содержимому»: структура панели не должна прыгать
        // при каждом клике, иначе взгляд каждый раз ищет, куда делась сводка.
        UiWidgets.card(batch, infoRect.x, infoRect.y, infoRect.width, infoRect.height);
        float left = infoRect.x + 8f;
        float right = infoRect.x + infoRect.width - 8f;

        if (selected == null || selected.IsDead())
        {
            drawEmptyInspector(batch);
            return;
        }

        Rectangle networkButton = GetNeuroNetBounds(selected);
        if (networkButton != null)
        {
            UiWidgets.button(batch, GameFonts.body(), networkButton,
                    networkOpen ? "Нейросеть: открыта" : "Нейросеть", Gdx.input.getX(),
                    Gdx.graphics.getHeight() - Gdx.input.getY(),
                    pressedBounds != null && pressedBounds.overlaps(networkButton), UiTheme.STEEL);
            if (infoRect.height < BUTTON_HEIGHT + INSPECTOR_FOOTER + 100f)
            {
                return;
            }
        }

        float contentBottom;
        if (selected instanceof BuildingCore)
        {
            contentBottom = ShowCoreInfo(batch, (BuildingCore) selected, world, left, right);
        }
        else if (selected instanceof BuildingTower)
        {
            contentBottom = ShowTowerInfo(batch, (BuildingTower) selected, world, left, right);
        }
        else if (selected instanceof BuildingCapturableNeutral)
        {
            contentBottom = ShowCapturableNeutralInfo(batch, (BuildingCapturableNeutral) selected, world, left, right);
        }
        else if (selected instanceof BuildingBarbarianCamp)
        {
            contentBottom = ShowCampInfo(batch, (BuildingBarbarianCamp) selected, left, right);
        }
        else if (selected instanceof BattleUnitCommon)
        {
            contentBottom = ShowUnitStats(batch, (BattleUnitCommon) selected, world, left, right);
        }
        else
        {
            return;
        }

        drawPortrait(batch, selected, contentBottom);
        drawInspectorFooter(batch, selected, left, right, groupCount);
    }

    // Портрет выбранного объекта: карточка башни — три строки, и без рисунка под ними
    // повисала бы пустая тёмная полоса. Текстура та же, что на поле, поэтому портрет
    // заодно подтверждает, что выбран именно тот спрайт, который игрок видел.
    private void drawPortrait(SpriteBatch batch, BattleObject object, float contentBottom)
    {
        Texture texture = object.getMainTexture();
        if (texture == null)
        {
            return;
        }

        float bottom = infoRect.y + INSPECTOR_FOOTER + 10f;
        float available = contentBottom - bottom;
        if (available < PORTRAIT_MIN_ROOM)
        {
            return;
        }

        float size = Math.min(available - 20f, PORTRAIT_SIZE);
        size = Math.min(size, infoRect.width - 46f);
        float centerX = infoRect.x + infoRect.width / 2f;
        float centerY = bottom + available / 2f;

        // Пропорции спрайта сохранены, рамка повторяет их: квадратная плашка под
        // нестандартную текстуру превратила бы её в растянутую колоду.
        float scale = Math.min(size / texture.getWidth(), size / texture.getHeight());
        float drawWidth = texture.getWidth() * scale;
        float drawHeight = texture.getHeight() * scale;

        UiWidgets.card(batch, centerX - drawWidth / 2f - 10f, centerY - drawHeight / 2f - 10f,
                drawWidth + 20f, drawHeight + 20f, UiTheme.CARD_ALT, UiTheme.EDGE_SOFT);
        batch.setColor(Color.WHITE);
        batch.draw(texture, centerX - drawWidth / 2f, centerY - drawHeight / 2f, drawWidth, drawHeight);
    }

    // Пустое состояние инспектора: кольцо-мишень, подпись и сводка боя. Длинная тёмная
    // полоса без содержимого выглядит сломанной, а эти строки отвечают на единственный
    // вопрос игрока без выбранного объекта — «что вообще происходит на поле».
    private void drawEmptyInspector(SpriteBatch batch)
    {
        BitmapFont font = GameFonts.body();
        BitmapFont hint = GameFonts.small();
        float centerX = infoRect.x + infoRect.width / 2f;
        float left = infoRect.x + 10f;
        float width = infoRect.width - 20f;
        float ringSize = 92f;

        int units = 0;
        int towers = 0;
        int cores = 0;
        int generation = 0;
        for (int i = 0; i < standings.size(); i++)
        {
            Standing standing = standings.get(i);
            units += standing.units;
            towers += standing.towers;
            if (standing.coreAlive)
            {
                cores++;
            }
            generation = Math.max(generation, standing.generation);
        }

        String title = "Никого не выбрано";
        String caption = "Кликните юнита или здание";
        float summaryHeight = SUMMARY_ROWS * STAT_ROW;
        float blockHeight = ringSize + 18f + GameFonts.heightOf(font) + 6f
                + GameFonts.heightOf(hint) + 20f + summaryHeight;
        float blockTop = infoRect.y + infoRect.height / 2f + blockHeight / 2f;

        batch.setColor(UiTheme.withAlpha(UiTheme.ACCENT, 0.35f, tmpColor));
        batch.draw(UiTheme.ring(96), centerX - ringSize / 2f, blockTop - ringSize, ringSize, ringSize);
        batch.setColor(UiTheme.withAlpha(UiTheme.ACCENT, 0.22f, tmpColor));
        batch.draw(UiTheme.circle(18), centerX - 9f, blockTop - ringSize - 14f, 18f, 18f);
        batch.setColor(Color.WHITE);

        float titleY = blockTop - ringSize - 18f;
        font.setColor(UiTheme.TITLE);
        font.draw(batch, title, centerX - GameFonts.widthOf(font, title) / 2f, titleY);
        font.setColor(Color.WHITE);

        // Подпись мелким шрифтом: в 20 px она шире карточки и лезет за её край.
        hint.setColor(UiTheme.LABEL);
        hint.draw(batch, caption, centerX - GameFonts.widthOf(hint, caption) / 2f,
                titleY - GameFonts.heightOf(font) - 6f);
        hint.setColor(Color.WHITE);

        float dividerY = titleY - GameFonts.heightOf(font) - 6f - GameFonts.heightOf(hint) - 12f;
        UiWidgets.divider(batch, left, dividerY, width);

        float y = dividerY - 20f;
        y = SummaryRow(batch, hint, left, y, width, "Юнитов в бою", String.valueOf(units), UiTheme.VALUE);
        y = SummaryRow(batch, hint, left, y, width, "Башен", String.valueOf(towers), UiTheme.VALUE);
        y = SummaryRow(batch, hint, left, y, width, "Живых ядер", String.valueOf(cores),
                cores > 0 ? UiTheme.HP_HIGH : UiTheme.HP_LOW);
        SummaryRow(batch, hint, left, y, width, "Поколение", String.valueOf(generation), UiTheme.ACCENT);
    }

    // Строка сводки: метка слева, значение справа, шаг как у карточки юнита.
    private float SummaryRow(SpriteBatch batch, BitmapFont font, float x, float y, float width,
                             String label, String value, Color valueColor)
    {
        UiWidgets.statRow(batch, font, x, y, width, label, value, valueColor);
        return y - STAT_ROW;
    }

    // Служебная строка внизу инспектора: позиция объекта в мире. Короткие карточки
    // (башня, ядро) оставляли бы под собой пустоту, а координаты на большой карте
    // иначе сверяют только по мини-карте. Справа — размер отряда, когда выбран не один
    // объект: карточка показывает одного юнита, а приказ пойдёт всем.
    private void drawInspectorFooter(SpriteBatch batch, BattleObject object, float left, float right, int groupCount)
    {
        BitmapFont font = GameFonts.small();
        float y = infoRect.y + 16f;
        UiWidgets.divider(batch, left, y + GameFonts.heightOf(font) + 6f, right - left);

        String position = "X " + Math.round(object.getX()) + "  ·  Y " + Math.round(object.getY());
        font.setColor(UiTheme.LABEL);
        font.draw(batch, position, left, y);
        font.setColor(UiTheme.EDGE_SOFT);
        String size = Math.round(object.getWidth()) + "×" + Math.round(object.getHeight());
        if (groupCount > 1)
        {
            size = "Отряд " + groupCount;
        }
        font.draw(batch, size, right - GameFonts.widthOf(font, size), y);
        font.setColor(Color.WHITE);
    }

    // Подсказки по управлению внизу панели: в прототипе нет меню, где их можно
    // найти, поэтому они всегда на виду.
    public void ShowHints(SpriteBatch batch)
    {
        layoutInfo();
        // Плашка под текстом: по кладке тонкая серая строка разбирается только вблизи.
        UiWidgets.card(batch, hintsRect.x, hintsRect.y, hintsRect.width, hintsRect.height);
        BitmapFont font = GameFonts.small();
        float y = hintsRect.y + hintsRect.height - 12f;

        font.setColor(UiTheme.LABEL);
        for (int i = 0; i < HINTS.length; i++)
        {
            font.draw(batch, UiWidgets.fitText(font, HINTS[i], hintsRect.width - 20f), hintsRect.x + 10f, y);
            y -= HINT_ROW;
        }
        font.setColor(Color.WHITE);
    }

    // ------------------------------------------------------------------ содержимое

    // Информация о выделенном юните: класс, фракция, здоровье, фитнесс, приказ,
    // окружение и значения сенсоров.
    private float ShowUnitStats(SpriteBatch batch, BattleUnitCommon unit, GameWorld world, float x, float right)
    {
        float width = right - x;
        float y = DrawHeader(batch, unit, x, right, width);

        y = DrawHealthRow(batch, unit, x, width, y);

        UiWidgets.divider(batch, x, y + 8f, width);
        y -= 14f;

        BitmapFont font = GameFonts.body();
        y = StatRow(batch, font, x, y, width, "Фитнесс", String.valueOf(unit.getFit()), UiTheme.ACCENT);
        y = StatRow(batch, font, x, y, width, "Поколение", String.valueOf(unit.getGenerationNumber()), UiTheme.TITLE);
        y = StatRow(batch, font, x, y, width, "Действие", ActionName(unit), UiTheme.TITLE);
        // Счётчик застревания — метрика обучения, игроку она ничего не говорит,
        // поэтому вне режима отладки строка уступает место полезным данным.
        if (GameWorld.getDebugMode())
        {
            y = StatRow(batch, font, x, y, width, "Застревание", String.valueOf(Math.round(unit.getStuck())),
                    unit.getStuck() > BattleUnitCommon.STUCK_THRESHOLD * 0.5f ? UiTheme.HP_LOW : UiTheme.VALUE);
        }
        y = StatRow(batch, font, x, y, width, "Союзников рядом",
                String.valueOf(world.CountAllies(unit, unit.getSightRange())), UiTheme.VALUE);
        y = StatRow(batch, font, x, y, width, "Врагов рядом",
                String.valueOf(world.CountEnemies(unit, unit.getSightRange())), UiTheme.HP_LOW);

        BattleObject target = unit.getTargetObject();
        if (target != null)
        {
            y = StatRow(batch, font, x, y, width, "Цель", TargetLabel(target),
                target.IsEnemy(unit) ? UiTheme.HP_LOW : UiTheme.HP_HIGH);
        }

        return DrawSensors(batch, unit, world, x, right, y);
    }

    // Строка метрика/значение с вертикальным шагом (возвращает Y следующей строки).
    // За нижний край карточки строка не уходит: на низком окне список длиннее места,
    // а лезть на подсказки хуже, чем не показать последние две метрики.
    private float StatRow(SpriteBatch batch, BitmapFont font, float x, float y, float width,
                          String label, String value, Color valueColor)
    {
        if (y - GameFonts.heightOf(font) < infoRect.y + INSPECTOR_FOOTER)
        {
            return y;
        }
        UiWidgets.statRow(batch, font, x, y, width, label, value, valueColor);
        return y - STAT_ROW;
    }

    // Заголовок карточки: имя объекта; ниже — фракция с названием команды в скобках.
    // Возвращает Y следующей строки.
    private float DrawHeader(SpriteBatch batch, BattleObject object, float x, float right, float width)
    {
        BitmapFont title = GameFonts.title();
        BitmapFont small = GameFonts.small();
        float top = infoRect.y + infoRect.height - 24f;
        if (NeuroNetOverlay.IsAvailable(object))
        {
            top -= BUTTON_HEIGHT + SECTION_GAP;
        }
        String name = ClassName(object);

        // Значок фракции живёт на строке под заголовком, поэтому заголовок занимает
        // всю ширину. Длинное имя («Сторожевая башня») в заголовочный кегль не влезает,
        // а многоточие в названии читается как обрезанный баг — отступаем на основной.
        BitmapFont head = GameFonts.widthOf(title, name) <= width ? title : GameFonts.body();

        head.setColor(UiTheme.TITLE);
        head.draw(batch, UiWidgets.fitText(head, name, width), x, top);
        head.setColor(Color.WHITE);

        float subY = top - GameFonts.heightOf(head) - 4f;
        // Команда стоит в скобках рядом с названием фракции, поэтому вторая строка
        // нужна только тогда, когда команды нет: по пустому месту нельзя отличить
        // «команды нет» от «панель её не показывает».
        if (object.getFraction() != null)
        {
            Color color = object.getFraction().getColor();
            String label = FactionLabel(object);
            if (GameFonts.widthOf(small, label) > width - 18f)
            {
                label = UiWidgets.fitText(small, label, width - 18f);
            }
            float textX = right - GameFonts.widthOf(small, label);
            UiWidgets.factionDot(batch, textX - 8f, subY - GameFonts.heightOf(small) * 0.32f, 9f, color);
            small.setColor(color);
            small.draw(batch, label, textX, subY);
            small.setColor(Color.WHITE);
        }

        if (object.getFraction() == null || object.getFraction().getTeamName() == null)
        {
            small.setColor(UiTheme.LABEL);
            small.draw(batch, TeamLine(object), x, subY);
            small.setColor(Color.WHITE);
        }
        return subY - GameFonts.heightOf(small) - 10f;
    }

    // Полоса здоровья с числами: цвет сразу говорит о состоянии, числа оставляют точность.
    private float DrawHealthRow(SpriteBatch batch, BattleObject object, float x, float width, float y)
    {
        return DrawHealthRow(batch, object, x, width, y, "Здоровье");
    }

    // Та же полоса с другой подписью: у захватываемого здания ноль означает переход
    // к захватчику, а не гибель, и называть эту шкалу «здоровьем» значит обещать снос.
    private float DrawHealthRow(SpriteBatch batch, BattleObject object, float x, float width, float y, String caption)
    {
        float ratio = object.getMaxHealth() > 0 ? (float) object.getHealth() / object.getMaxHealth() : 0f;
        UiTheme.healthColor(ratio, tmpColor);

        BitmapFont font = GameFonts.body();
        float textHeight = GameFonts.heightOf(font);
        font.setColor(UiTheme.LABEL);
        font.draw(batch, caption, x, y);
        font.setColor(tmpColor);
        String value = object.getHealth() + " / " + object.getMaxHealth();
        font.draw(batch, value, x + width - GameFonts.widthOf(font, value), y);
        font.setColor(Color.WHITE);

        // Полоса под строкой, а не сквозь неё: y — верх текста, строка занимает
        // [y - высота, y], и прежние y - 20 хватало ровно середину букв.
        float barTop = y - textHeight - 8f;
        UiWidgets.bar(batch, x, barTop - HEALTH_BAR, width, HEALTH_BAR, ratio, tmpColor);
        return barTop - HEALTH_BAR - 12f;
    }

    // Сенсоры в две колонки с микрощупом значения: список из ~30 пунктов столбцом
    // не помещается ни в один разумный экран, а в две колонки — почти всегда да.
    // Возвращает Y первой свободной строки под списком.
    private float DrawSensors(SpriteBatch batch, BattleUnitCommon unit, GameWorld world, float x, float right, float y)
    {
        BitmapFont font = GameFonts.small();
        float bottom = infoRect.y + INSPECTOR_FOOTER;
        float titleY = y - 6f;
        // Если от заголовка до первой строки не остаётся места, секция не рисуется
        // вовсе: обрезанная подпись «Сенсоры» выглядит как ошибка вёрстки.
        if (titleY - GameFonts.heightOf(font) * 2f < bottom)
        {
            return y;
        }
        UiWidgets.sectionTitle(batch, font, x, titleY, "Сенсоры", UiTheme.ACCENT);

        // Разделитель — под строкой заголовка, а не через неё: y здесь верх текста,
        // строка занимает [y - высота, y].
        float dividerY = titleY - GameFonts.heightOf(font) - 5f;
        UiWidgets.divider(batch, x, dividerY, right - x);
        y = dividerY - 7f;

        ArrayList<SensorCommon> sensors = unit.CreateSensors();
        float columnWidth = (right - x - 10f) / 2f;
        float rowHeight = 17f;
        float lastRowY = y;

        for (int i = 0; i < sensors.size(); i++)
        {
            float rowY = y - (i / 2) * rowHeight;
            if (rowY < bottom)
            {
                // Ниже карточки сенсоры не уходят: остаток просто не рисуем.
                return lastRowY - rowHeight;
            }
            lastRowY = rowY;

            SensorCommon sensor = sensors.get(i);
            int value = sensor.CheckSensor(unit, world);
            float cellX = x + (i % 2) * (columnWidth + 10f);

            font.setColor(UiTheme.LABEL);
            font.draw(batch, UiWidgets.fitText(font, sensor.GetName(), columnWidth - 28f), cellX, rowY);

            String text = String.valueOf(value);
            font.setColor(value > 0 ? UiTheme.VALUE : UiTheme.EDGE_SOFT);
            font.draw(batch, text, cellX + columnWidth - GameFonts.widthOf(font, text), rowY);
            font.setColor(Color.WHITE);

            UiTheme.rect(batch, cellX, rowY - 5f, columnWidth, 2f,
                    UiTheme.withAlpha(UiTheme.EDGE_SOFT, 0.45f, tmpColor));
            UiTheme.rect(batch, cellX, rowY - 5f, columnWidth * Math.max(0f, Math.min(1f, value / 100f)), 2f,
                    UiTheme.withAlpha(UiTheme.ACCENT, 0.85f, tmpColor));
        }

        return lastRowY - rowHeight;
    }

    // Информация о выделенном ядре: здоровье, экономика волн (золото и кулдаун)
    // и по классу юнитов — лучший фитнесс в бою рядом с фитнессом сохранённой сети.
    private float ShowCoreInfo(SpriteBatch batch, BuildingCore core, GameWorld world, float x, float right)
    {
        float width = right - x;
        float y = DrawHeader(batch, core, x, right, width);
        y = DrawHealthRow(batch, core, x, width, y);

        // Цвет золота сразу говорит, хватает ли на следующую волну; кулдаун —
        // сколько секунд осталось до выпуска («0 c» — волна готова). Цена волны
        // зависит от численности фракции, поэтому она берётся из мира.
        BitmapFont font = GameFonts.body();
        int waveCost = world.GetWaveCost(core.getFraction());
        y = StatRow(batch, font, x, y, width, "Золото",
                GoldLine(core.getGold(), waveCost),
                core.getGold() >= waveCost ? UiTheme.VALUE : UiTheme.HP_LOW);
        y = StatRow(batch, font, x, y, width, "Кулдаун", Seconds(core.getProductionCooldown()), UiTheme.LABEL);

        UiWidgets.divider(batch, x, y + 10f, width);
        y -= 8f;

        BitmapFont small = GameFonts.small();
        UiWidgets.sectionTitle(batch, font, x, y, "Чемпионы", UiTheme.ACCENT);

        // Шапки колонок — на той же строке, что и заголовок: отдельная строка под
        // подписи стоила бы ещё двадцати пикселей, а на низком окне их негде взять.
        float savedColumn = right;
        float aliveColumn = right - 62f;
        float captionY = y - (GameFonts.heightOf(font) - GameFonts.heightOf(small)) / 2f;
        small.setColor(UiTheme.LABEL);
        small.draw(batch, "в бою", aliveColumn - GameFonts.widthOf(small, "в бою"), captionY);
        small.draw(batch, "в файле", savedColumn - GameFonts.widthOf(small, "в файле"), captionY);
        small.setColor(Color.WHITE);

        float bottom = infoRect.y + INSPECTOR_FOOTER;
        float rowY = y - 28f;
        for (int i = 0; i < NET_ROWS.length; i++)
        {
            NetRow row = NET_ROWS[i];
            if (rowY < bottom)
            {
                return rowY;
            }

            int bestFit = BestFit(world, row.unitClass, core.getFraction());
            int savedFit = row.savedFit.applyAsInt(core);

            font.setColor(UiTheme.LABEL);
            font.draw(batch, row.caption, x, rowY);

            font.setColor(bestFit > 0 ? UiTheme.VALUE : UiTheme.EDGE_SOFT);
            String alive = String.valueOf(bestFit);
            font.draw(batch, alive, aliveColumn - GameFonts.widthOf(font, alive), rowY);

            font.setColor(savedFit > 0 ? UiTheme.ACCENT : UiTheme.EDGE_SOFT);
            String saved = String.valueOf(savedFit);
            font.draw(batch, saved, savedColumn - GameFonts.widthOf(font, saved), rowY);
            font.setColor(Color.WHITE);

            rowY -= 22f;
        }

        return rowY;
    }

    // Информация о выделенной сторожевой башне: класс, здоровье, параметры автоатаки
    // и кто сейчас в её радиусе. Без этих строк карточка здания — три строки текста
    // над сотнями пикселей тёмной пустоты.
    private float ShowTowerInfo(SpriteBatch batch, BuildingTower tower, GameWorld world, float x, float right)
    {
        float width = right - x;
        float y = DrawHeader(batch, tower, x, right, width);
        y = DrawHealthRow(batch, tower, x, width, y);

        UiWidgets.divider(batch, x, y + 8f, width);
        y -= 14f;

        BitmapFont font = GameFonts.body();
        y = StatRow(batch, font, x, y, width, "Урон", String.valueOf(BuildingTower.ATTACK_DAMAGE), UiTheme.VALUE);
        y = StatRow(batch, font, x, y, width, "Радиус атаки", String.valueOf(BuildingTower.ATTACK_RANGE), UiTheme.VALUE);
        y = StatRow(batch, font, x, y, width, "Перезарядка", Seconds(BuildingTower.ATTACK_INTERVAL), UiTheme.VALUE);
        y = StatRow(batch, font, x, y, width, "Возрождение", Seconds(BuildingTower.RESPAWN_TIME), UiTheme.LABEL);

        return ShowTargetsInRadius(batch, tower, world, BuildingTower.ATTACK_RANGE, x, right, y);
    }

    // ------------------------------------------------------------------ нейтральные здания

    // Карточка захватываемого нейтрального здания — по образцу башни: заголовок,
    // прочность, состояние владения и то, на что здание влияет прямо сейчас. Курсор
    // такое здание выделял и раньше, но панель на нём молчала: ветки ядро/башня/юнит
    // не покрывали ни шахту, ни колодец, ни баллисту, и под выделением висела тёмная
    // пустая плашка.
    private float ShowCapturableNeutralInfo(SpriteBatch batch, BuildingCapturableNeutral building,
                                           GameWorld world, float x, float right)
    {
        float width = right - x;
        float y = DrawHeader(batch, building, x, right, width);
        y = DrawHealthRow(batch, building, x, width, y, "Прочность");

        UiWidgets.divider(batch, x, y + 8f, width);
        y -= 14f;

        BitmapFont font = GameFonts.body();
        y = StatRow(batch, font, x, y, width, "Владелец", OwnerLine(building),
                building.IsOwned() ? UiTheme.VALUE : UiTheme.LABEL);
        y = StatRow(batch, font, x, y, width, "Защита", ProtectionLine(building.getProtectionTimer()),
                building.IsCaptureProtected() ? UiTheme.HP_HIGH : UiTheme.LABEL);

        if (building instanceof BuildingBallista)
        {
            return ShowBallistaRows(batch, (BuildingBallista) building, world, x, right, y);
        }
        if (building instanceof BuildingCannon)
        {
            return ShowCannonRows(batch, (BuildingCannon) building, world, x, right, y);
        }
        if (building instanceof BuildingLifeWell)
        {
            return ShowLifeWellRows(batch, (BuildingLifeWell) building, world, x, right, y);
        }
        if (building instanceof BuildingMedicalTent)
        {
            return ShowMedicalTentRows(batch, (BuildingMedicalTent) building, world, x, right, y);
        }
        if (building instanceof BuildingOutpost)
        {
            return ShowOutpostRows(batch, (BuildingOutpost) building, world, x, right, y);
        }
        if (building instanceof BuildingEngineersWorkshop)
        {
            return ShowEngineersWorkshopRows(batch, (BuildingEngineersWorkshop) building, world, x, right, y);
        }
        if (building instanceof BuildingGoldMine)
        {
            return ShowGoldMineRows(batch, (BuildingGoldMine) building, world, x, right, y);
        }
        return y;
    }

    // Баллиста унаследовала параметры выстрела от башни (константы заданы через
    // BuildingTower), поэтому и карточка у неё строится из тех же величин.
    private float ShowBallistaRows(SpriteBatch batch, BuildingBallista ballista, GameWorld world,
                                   float x, float right, float y)
    {
        BitmapFont font = GameFonts.body();
        float width = right - x;
        y = StatRow(batch, font, x, y, width, "Урон", String.valueOf(BuildingBallista.ATTACK_DAMAGE), UiTheme.VALUE);
        y = StatRow(batch, font, x, y, width, "Радиус атаки", String.valueOf(BuildingBallista.ATTACK_RANGE), UiTheme.VALUE);
        y = StatRow(batch, font, x, y, width, "Перезарядка", Seconds(BuildingBallista.ATTACK_INTERVAL), UiTheme.VALUE);
        y = StatRow(batch, font, x, y, width, "Орудие", ActivationLine(ballista.IsOwned()),
                ballista.IsOwned() ? UiTheme.HP_HIGH : UiTheme.LABEL);

        // Нейтральная баллиста не стреляет (BuildingBallista.Update), и список врагов
        // под строкой «спит» читался бы как работающее орудие.
        if (!ballista.IsOwned())
        {
            return y;
        }
        return ShowTargetsInRadius(batch, ballista, world, BuildingBallista.ATTACK_RANGE, x, right, y);
    }

    // Пушка бьёт площадным взрывом по случайному видимому врагу, поэтому карточка называет
    // урон в центре и радиус взрыва, а не радиус обстрела: цель выбирается по туману
    // владельца, а не по дистанции до здания.
    private float ShowCannonRows(SpriteBatch batch, BuildingCannon cannon, GameWorld world,
                                float x, float right, float y)
    {
        BitmapFont font = GameFonts.body();
        float width = right - x;
        y = StatRow(batch, font, x, y, width, "Урон в центре", String.valueOf(BuildingCannon.CENTER_DAMAGE), UiTheme.VALUE);
        y = StatRow(batch, font, x, y, width, "Радиус взрыва", String.valueOf(BuildingCannon.BLAST_RADIUS), UiTheme.VALUE);
        y = StatRow(batch, font, x, y, width, "Перезарядка", Seconds(BuildingCannon.ATTACK_INTERVAL), UiTheme.VALUE);
        y = StatRow(batch, font, x, y, width, "Орудие", ActivationLine(cannon.IsOwned()),
                cannon.IsOwned() ? UiTheme.HP_HIGH : UiTheme.LABEL);

        if (!cannon.IsOwned())
        {
            return y;
        }
        y = StatRow(batch, font, x, y, width, "Следующий выстрел",
                NextShotLine(cannon.getSecondsToNextShot()), UiTheme.HP_MID);
        BattleObject target = cannon.getAttackTarget();
        return StatRow(batch, font, x, y, width, "Цель", target != null ? ClassName(target) : "нет", UiTheme.HP_LOW);
    }

    // Колодец лечит одного самого раненого союзника — карточка показывает и зону,
    // и кого именно он держит в канале, иначе «радиус 250» неотличим от молчаливой
    // очереди из жрецов.
    private float ShowLifeWellRows(SpriteBatch batch, BuildingLifeWell well, GameWorld world,
                                   float x, float right, float y)
    {
        BitmapFont font = GameFonts.body();
        float width = right - x;
        y = StatRow(batch, font, x, y, width, "Радиус лечения", String.valueOf(BuildingLifeWell.HEAL_RANGE), UiTheme.VALUE);
        y = StatRow(batch, font, x, y, width, "Лечение", PerSecond(BuildingLifeWell.HEAL_PER_SECOND), UiTheme.HP_HIGH);
        if (!well.IsOwned())
        {
            return StatRow(batch, font, x, y, width, "Колодец", ActivationLine(false), UiTheme.LABEL);
        }

        y = StatRow(batch, font, x, y, width, "Союзников рядом",
                String.valueOf(world.CountAllies(well, BuildingLifeWell.HEAL_RANGE)), UiTheme.VALUE);
        BattleUnitCommon healed = well.getHealTarget();
        return StatRow(batch, font, x, y, width, "Лечит", healed == null ? NO_VALUE : ClassName(healed),
                healed == null ? UiTheme.LABEL : UiTheme.HP_HIGH);
    }

    // Палатка не лечит точку, а ускоряет реген всей фракции, поэтому карточка показывает
    // и долю за одну палатку, и сколько палаток держит владелец: «+30%» само по себе
    // неотличимо от «+30%, но ни одной палатки у тебя нет».
    private float ShowMedicalTentRows(SpriteBatch batch, BuildingMedicalTent tent, GameWorld world,
                                      float x, float right, float y)
    {
        BitmapFont font = GameFonts.body();
        float width = right - x;
        y = StatRow(batch, font, x, y, width, "Бонус за палатку", RegenBonusLine(), UiTheme.HP_HIGH);

        // Нейтральная палатка реген не ускоряет: бонус просыпается вместе с владельцем.
        if (!tent.IsOwned())
        {
            return StatRow(batch, font, x, y, width, "Палатка", ActivationLine(false), UiTheme.LABEL);
        }

        Fraction owner = tent.getFraction();
        y = StatRow(batch, font, x, y, width, "Палаток у владельца",
                String.valueOf(world.CountOwnedMedicalTents(owner)), UiTheme.VALUE);
        return StatRow(batch, font, x, y, width, "Реген юнитов",
                PerSecond(BattleUnitCommon.HEALTH_REGEN_PER_SECOND
                        * world.GetFactionRegenMultiplier(owner)),
                UiTheme.HP_HIGH);
    }

    // Аванпост не лечит и не бьёт: его смысл — якорь спавна волн владельца, поэтому
    // карточка отвечает на два вопроса «работает ли точка» и «сколько таких точек у тебя».
    private float ShowOutpostRows(SpriteBatch batch, BuildingOutpost outpost, GameWorld world,
                                  float x, float right, float y)
    {
        BitmapFont font = GameFonts.body();
        float width = right - x;
        y = StatRow(batch, font, x, y, width, "Точка спавна волн",
                ActivationLine(outpost.IsOwned()),
                outpost.IsOwned() ? UiTheme.HP_HIGH : UiTheme.LABEL);

        // Нейтральный аванпост волн не спавнит: якорь просыпается вместе с владельцем.
        if (!outpost.IsOwned())
        {
            return y;
        }
        return StatRow(batch, font, x, y, width, "Аванпостов у владельца",
                String.valueOf(world.GetOwnedOutposts(outpost.getFraction()).size()), UiTheme.VALUE);
    }

    // Мастерская чинит не точку, а все здания фракции (BattleBuildingCommon.Update), поэтому
    // карточка показывает и скорость за одну мастерскую, и сколько их у владельца: «+1 /сек»
    // неотличимо от «+1 /сек, но мастерской у тебя ни одной».
    private float ShowEngineersWorkshopRows(SpriteBatch batch, BuildingEngineersWorkshop workshop,
                                            GameWorld world, float x, float right, float y)
    {
        BitmapFont font = GameFonts.body();
        float width = right - x;
        y = StatRow(batch, font, x, y, width, "Реген за мастерскую", WorkshopRegenLine(), UiTheme.HP_HIGH);

        // Нейтральная мастерская здания не чинит: ремонт просыпается вместе с владельцем.
        if (!workshop.IsOwned())
        {
            return StatRow(batch, font, x, y, width, "Мастерская", ActivationLine(false), UiTheme.LABEL);
        }

        Fraction owner = workshop.getFraction();
        y = StatRow(batch, font, x, y, width, "Мастерских у владельца",
                String.valueOf(world.CountOwnedEngineersWorkshops(owner)), UiTheme.VALUE);
        return StatRow(batch, font, x, y, width, "Реген зданий",
                PerSecond(world.GetFactionBuildingRegenPerSecond(owner)), UiTheme.HP_HIGH);
    }

    // Шахта отдаёт доход ядру владельца (GameWorld.CreditGoldToCore), поэтому строка
    // называет и текущий запас ядра: игрок смотрит на шахту, чтобы понять, кормит ли
    // она того, кто её захватил.
    private float ShowGoldMineRows(SpriteBatch batch, BuildingGoldMine mine, GameWorld world,
                                   float x, float right, float y)
    {
        BitmapFont font = GameFonts.body();
        float width = right - x;
        boolean owned = mine.IsOwned();
        y = StatRow(batch, font, x, y, width, "Доход", IncomeLine(BuildingGoldMine.GOLD_PER_SECOND, owned),
                owned ? UiTheme.VALUE : UiTheme.LABEL);

        BattleBuildingCommon core = owned ? world.FindOwnCore(mine) : null;
        return StatRow(batch, font, x, y, width, "Золото ядра",
                core == null ? NO_VALUE : String.valueOf(((BuildingCore) core).getGold()),
                core == null ? UiTheme.LABEL : UiTheme.VALUE);
    }

    // Лагерь варваров не захватывается и не производит — его смысл в угрозе: выстоявший
    // лагерь становится ядром фракции варваров. Карточка отвечает на вопрос «сколько
    // времени у игрока на штурм».
    private float ShowCampInfo(SpriteBatch batch, BuildingBarbarianCamp camp, float x, float right)
    {
        float width = right - x;
        float y = DrawHeader(batch, camp, x, right, width);
        y = DrawHealthRow(batch, camp, x, width, y);

        UiWidgets.divider(batch, x, y + 8f, width);
        y -= 14f;

        BitmapFont font = GameFonts.body();
        float remaining = Math.max(0f, BuildingBarbarianCamp.CAMP_TRANSFORM_TIME - camp.getTransformTimer());
        y = StatRow(batch, font, x, y, width, "До ядра варваров", TransformLine(remaining),
                camp.IsTransformReady() ? UiTheme.HP_LOW : UiTheme.LABEL);
        // У остальных нейтральных зданий здесь «Владелец» и «Защита»: лагерь ни захватить,
        // ни потерять нельзя — он либо стоит, либо снесён, либо уже стал ядром.
        y = StatRow(batch, font, x, y, width, "Захват", "недоступен", UiTheme.LABEL);
        y = StatRow(batch, font, x, y, width, "Разрушение", "возможно", UiTheme.HP_LOW);
        return y;
    }

    // Цели в радиусе, ближние первыми — тот же выбор, который здание делает само
    // (BuildingTower.FindTarget, BuildingBallista.FindTarget). Игрок смотрит на здание,
    // чтобы понять, прикрывает ли оно что-нибудь, и «0 врагов» отвечает на этот вопрос
    // не хуже списка.
    private float ShowTargetsInRadius(SpriteBatch batch, BattleObject origin, GameWorld world,
                                      float range, float x, float right, float y)
    {
        BitmapFont font = GameFonts.small();
        float width = right - x;
        float titleY = y - 4f;
        UiWidgets.sectionTitle(batch, font, x, titleY, "Цели в радиусе", UiTheme.HP_LOW);
        float rowY = titleY - GameFonts.heightOf(font) - 10f;

        ArrayList<BattleObject> targets = EnemiesInRange(origin, world, range);
        if (targets.isEmpty())
        {
            font.setColor(UiTheme.LABEL);
            font.draw(batch, "врагов нет", x + 12f, rowY);
            font.setColor(Color.WHITE);
            return rowY - ATTACK_TARGET_ROW;
        }

        float bottom = infoRect.y + INSPECTOR_FOOTER;
        for (int i = 0; i < targets.size() && i < ATTACK_TARGET_ROWS; i++)
        {
            if (rowY - GameFonts.heightOf(font) < bottom)
            {
                break;
            }
            drawTargetRow(batch, font, targets.get(i), x, right, width, rowY);
            rowY -= ATTACK_TARGET_ROW;
        }
        return rowY;
    }

    // Одна строка списка целей: значок фракции, имя, оставшееся здоровье.
    private void drawTargetRow(SpriteBatch batch, BitmapFont font, BattleObject target,
                               float x, float right, float width, float y)
    {
        Color faction = target.getFraction() != null ? target.getFraction().getColor() : UiTheme.LABEL;
        UiWidgets.factionDot(batch, x + 5f, y - GameFonts.heightOf(font) * 0.34f, 8f, faction);

        font.setColor(UiTheme.VALUE);
        font.draw(batch, UiWidgets.fitText(font, ClassName(target), width - 80f), x + 16f, y);

        String health = target.getHealth() + "/" + target.getMaxHealth();
        font.setColor(UiTheme.HP_LOW);
        font.draw(batch, health, right - GameFonts.widthOf(font, health), y);
        font.setColor(Color.WHITE);
    }

    // Живые враги здания в радиусе его атаки, отсортированы по расстоянию (ближние первыми).
    private ArrayList<BattleObject> EnemiesInRange(final BattleObject origin, GameWorld world, final float range)
    {
        ArrayList<BattleObject> found = new ArrayList<BattleObject>();
        for (PlacedObject object : world.GetUnits())
        {
            if (!(object instanceof BattleUnitCommon) || object.IsDead())
            {
                continue;
            }

            BattleObject candidate = (BattleObject) object;
            if (origin.IsEnemy(candidate) && origin.GetDistance(candidate) <= range)
            {
                found.add(candidate);
            }
        }

        Collections.sort(found, new Comparator<BattleObject>()
        {
            @Override
            public int compare(BattleObject left, BattleObject right)
            {
                return Float.compare(origin.GetDistance(left), origin.GetDistance(right));
            }
        });
        return found;
    }

    // Секунды службы: «1.0 c» и «3.0 мин» читаются быстрее, чем «180.0», и не
    // заставляют игрока переводить такты в голове.
    private static String Seconds(float seconds)
    {
        if (seconds < 60f)
        {
            return (Math.round(seconds * 10f) / 10f) + " c";
        }
        return (Math.round(seconds / 60f * 10f) / 10f) + " мин";
    }

    // Темп в игровую секунду: целое значение пишется без дробного нуля — «6.0 /сек»
    // выглядит заданнее, чем записано в константе.
    public static String PerSecond(float value)
    {
        return (value == Math.floor(value) ? String.valueOf((int) value) : String.valueOf(value)) + " /сек";
    }

    // Лучший фитнесс заданного класса юнитов указанной фракции (по живым юнитам).
    private int BestFit(GameWorld world, Class<? extends BattleUnitCommon> unitClass, Fraction fraction)
    {
        ArrayList<? extends BattleUnitCommon> top = world.GetTopAliveUnits(unitClass, 1, fraction);
        if (!top.isEmpty())
        {
            return top.get(0).getFit();
        }
        return 0;
    }

    // Сводка пересобирается по таймеру, а не каждый кадр: юнитов на поле сотни,
    // а цифры меняются заметно реже, чем рисуется кадр.
    private void RebuildStandings(GameWorld world)
    {
        standings.clear();
        for (PlacedObject object : world.GetUnits())
        {
            if (object.IsDead() || !(object instanceof BattleObject))
            {
                continue;
            }
            BattleObject battleObject = (BattleObject) object;
            Fraction fraction = battleObject.getFraction();
            if (fraction == null)
            {
                continue;
            }

            Standing standing = null;
            for (int i = 0; i < standings.size(); i++)
            {
                if (standings.get(i).faction == fraction)
                {
                    standing = standings.get(i);
                    break;
                }
            }
            if (standing == null)
            {
                standing = new Standing(fraction);
                standings.add(standing);
            }

            if (battleObject instanceof BuildingCore)
            {
                standing.coreAlive = true;
            }
            else if (battleObject instanceof BuildingTower)
            {
                standing.towers++;
            }
            else if (battleObject instanceof BattleUnitCommon)
            {
                BattleUnitCommon unit = (BattleUnitCommon) battleObject;
                standing.units++;
                standing.generation = Math.max(standing.generation, unit.getGenerationNumber());
                standing.fit = Math.max(standing.fit, unit.getFit());
            }
        }

        Collections.sort(standings, new Comparator<Standing>()
        {
            @Override
            public int compare(Standing left, Standing right)
            {
                return Integer.compare(right.units + right.towers, left.units + left.towers);
            }
        });
    }

    // Одна фракция в сводке.
    private static final class Standing
    {
        private final Fraction faction;
        private int units;
        private int towers;
        private int generation;
        private int fit;
        private boolean coreAlive;

        private Standing(Fraction faction)
        {
            this.faction = faction;
        }
    }

    // Строка таблицы чемпионов ядра: подпись, класс юнита и способ прочитать
    // фитнесс сохранённой сети этого класса.
    private static final class NetRow
    {
        private final String caption;
        private final Class<? extends BattleUnitCommon> unitClass;
        private final ToIntFunction<BuildingCore> savedFit;

        private NetRow(String caption, Class<? extends BattleUnitCommon> unitClass,
                       ToIntFunction<BuildingCore> savedFit)
        {
            this.caption = caption;
            this.unitClass = unitClass;
            this.savedFit = savedFit;
        }
    }

    // Название класса объекта: у зданий и юнитов свои методы, общий только здесь.
    private static String ClassName(BattleObject object)
    {
        if (object instanceof BattleUnitCommon)
        {
            return ((BattleUnitCommon) object).GetClassName();
        }
        if (object instanceof BattleBuildingCommon)
        {
            return ((BattleBuildingCommon) object).GetClassName();
        }
        return object.getClass().getSimpleName();
    }

    // Фракция без команды играет сама за себя (Team.SameTeam), и молчать об этом
    // нельзя: по пустому месту не отличить «команды нет» от «панель её не показывает».
    public static String TeamLine(BattleObject object)
    {
        Fraction fraction = object.getFraction();
        if (fraction == null)
        {
            return "Команда: " + NO_TEAM;
        }
        String teamName = fraction.getTeamName();
        return "Команда: " + ((teamName == null) ? NO_TEAM : teamName);
    }

    // Строка «Фракция» для панели: имя фракции объекта (команда — см. TeamLine).
    // Возвращается ровно тот текст, который панель рисует, поэтому его можно
    // проверить тестом без запуска отрисовки.
    public static String FractionLine(BattleObject object)
    {
        return "Фракция: " + FractionName(object);
    }

    // Название команды в скобках рядом с названием фракции. Пустая строка, когда
    // команды нет (об этом говорит строка «Команда: нет») или когда команда названа
    // как фракция: повторять одно и то же слово дважды смысла нет.
    public static String TeamSuffix(Fraction fraction)
    {
        if (fraction == null || fraction.getTeamName() == null)
        {
            return "";
        }
        String teamName = fraction.getTeamName();
        return teamName.equals(fraction.getName()) ? "" : " (" + teamName + ")";
    }

    // Подпись фракции с командой в скобках — тот текст, который панель рисует в
    // заголовке карточки и в строке сводки. Возвращается целиком, чтобы формат
    // можно было проверить тестом без запуска отрисовки.
    public static String FactionLabel(BattleObject object)
    {
        return FractionName(object) + TeamSuffix(object.getFraction());
    }

    // Имя фракции объекта или «Нет», если фракция отсутствует (строка цели тоже).
    public static String FractionName(BattleObject object)
    {
        if (object.getFraction() != null)
        {
            return object.getFraction().getName();
        }
        return NO_FACTION;
    }

    // Строка золота ядра: накопленное и цена следующей волны — «1500 / 2000». Цена
    // приезжает из мира, а не из константы: лидеру нужен двойной порог, и без него
    // строка обещала бы волну там, где ядро ещё копил бы.
    public static String GoldLine(int gold, int waveCost)
    {
        return gold + " / " + waveCost;
    }

    // Владелец нейтрального здания: у необойдённых шахты, колодца и баллисты стоит
    // служебная фракция Neutral, и называть её именем означало бы показать хозяина там,
    // где его ещё нет.
    public static String OwnerLine(BattleObject object)
    {
        Fraction owner = object.getFraction();
        if (owner == null || owner == GameWorld.NEUTRAL_FRACTION)
        {
            return NO_OWNER;
        }
        return owner.getName();
    }

    // Остаток неуязвимости после захвата: «нет» отделяет «ещё не захвачено» от
    // «захвачено, но удары пока проходят мимо».
    public static String ProtectionLine(float remainingSeconds)
    {
        return remainingSeconds > 0f ? Seconds(remainingSeconds) : NO_TEAM;
    }

    // Доход шахты: нейтральное здание золота не приносит, и «+8 /сек» над ним было бы
    // обещанием, которое мир не выполняет.
    public static String IncomeLine(int goldPerSecond, boolean owned)
    {
        return owned ? "+" + goldPerSecond + " /сек" : "нет владельца";
    }

    // Доля регена за одну палатку: берётся из константы здания, а не из литерала «30»,
    // иначе ребаланс BuildingMedicalTent.REGEN_BONUS_PER_TENT разойдётся с карточкой.
    public static String RegenBonusLine()
    {
        return "+" + Math.round(BuildingMedicalTent.REGEN_BONUS_PER_TENT * 100) + "%";
    }

    // Ремонт за одну мастерскую: та же скорость, что стоит в константе здания, а не литерал
    // «1», иначе ребаланс BuildingEngineersWorkshop разойдётся с тем, что показывает панель.
    public static String WorkshopRegenLine()
    {
        return "+" + PerSecond(BuildingEngineersWorkshop.BUILDING_REGEN_PER_WORKSHOP);
    }

    // Орудие баллисты и лечение колодца просыпаются вместе с владельцем (см.
    // BuildingBallista.Update, BuildingLifeWell.Update) — «спит» говорит именно об этом.
    public static String ActivationLine(boolean owned)
    {
        return owned ? "работает" : "спит";
    }

    // Отсчёт превращения лагеря: ноль — ядро варваров появится в ближайший тик, и
    // «0.0 c» не передаёт наступившую угрозу.
    public static String TransformLine(float remainingSeconds)
    {
        return remainingSeconds > 0f ? Seconds(remainingSeconds) : "превратится сейчас";
    }

    // Перезарядка пушки: ноль — залп уже идёт в этом тике, и «0.0 c» скрыло бы его
    // за секунду до того, как взрыв появится на поле.
    public static String NextShotLine(float remainingSeconds)
    {
        if (remainingSeconds > 0f)
        {
            return Seconds(remainingSeconds);
        }
        return "выстрелит сейчас";
    }

    // Возвращает название выполняемого действия юнита или «—», если команд нет.
    private String ActionName(BattleUnitCommon unit)
    {
        CommandUnit command = unit.GetCurrentCommand();
        if (command != null)
        {
            return command.GetName();
        }
        return "—";
    }

    // Краткое описание цели: класс, фракция и здоровье.
    private String TargetLabel(BattleObject target)
    {
        return ClassName(target) + " (" + FractionName(target) + ", " + target.getHealth() + "/"
                + target.getMaxHealth() + ")";
    }
}
