package ru.gigabyteartur.weights_of_war;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import ru.gigabyteartur.weights_of_war.buildings.BattleBuildingCommon;
import ru.gigabyteartur.weights_of_war.buildings.BuildingBarbarianCamp;
import ru.gigabyteartur.weights_of_war.buildings.BuildingBallista;
import ru.gigabyteartur.weights_of_war.buildings.BuildingCannon;
import ru.gigabyteartur.weights_of_war.buildings.BuildingCore;
import ru.gigabyteartur.weights_of_war.buildings.BuildingEngineersWorkshop;
import ru.gigabyteartur.weights_of_war.buildings.BuildingGoldMine;
import ru.gigabyteartur.weights_of_war.buildings.BuildingLifeWell;
import ru.gigabyteartur.weights_of_war.buildings.BuildingMedicalTent;
import ru.gigabyteartur.weights_of_war.buildings.BuildingOutpost;
import ru.gigabyteartur.weights_of_war.buildings.BuildingTower;
import ru.gigabyteartur.weights_of_war.ui.UiTheme;
import ru.gigabyteartur.weights_of_war.ui.UiWidgets;

// Мини-карта командной панели: занимает верхнюю область панели, отображает все
// живые объекты мира (юниты — точка, башни — квадрат, шахты — квадрат с золотой
// точкой, ядра — квадрат с обводкой),
// затемняет область вне текущего вида камеры и позволяет кликом центрировать
// камеру мира на выбранной точке.
//
// Ориентация: север мира (+Y) находится сверху мини-карты, как и на экране боя.
// Оба перевода координат сосредоточены в WorldToMinimap / MinimapToWorld, поэтому
// точки объектов, рамка видимости и обработка клика не могут разойтись.
public class MiniMap
{
    public final static int MAX_SIZE = 250;                                   // Предельный размер поля мини-карты (квадрат), px.
    private final static int MIN_SIZE = 176;                                  // Меньше — точки фракций сливаются в кашу.
    public final static float MARGIN = 10f;                                   // Отступ мини-карты от краёв панели, px.
    public final static float PADDING = 7f;                                   // Поле между рамкой карточки и полем карты, px.

    public final static float VIEW_RECT_LINE_WIDTH = 2f;                       // Толщина линии рамки видимой области, px.

    private final static Color INSIDE_VIEW = new Color(0.75f, 0.82f, 1f, 0.07f); // Холодная подсветка области вида.

    private final static float UNIT_DOT = 3.5f;                                //Side юнита-точки, px.
    private final static float TOWER_SQUARE = 6f;                              // Сторона квадрата башни, px.
    private final static float CAMP_SQUARE = 7f;                               // Сторона квадрата лагеря варваров, px.
    private final static float MINE_SQUARE = 8f;                               // Сторона квадрата золотой шахты, px.
    private final static float MINE_DOT = 2.5f;                                // Золотая точка внутри квадрата шахты, px.
    private final static float CORE_SQUARE = 10f;                              // Сторона квадрата ядра, px.
    private final static int GRID_DIVISIONS = 4;                               // Клеток сетки по каждой оси.

    private final Rectangle viewRect = new Rectangle();                        // Переиспользуемый прямоугольник рамки вида.
    private final Rectangle bounds = new Rectangle();                          // Переиспользуемая граница поля карты.
    private final Vector2 point = new Vector2();                               // Переиспользуемая точка при отрисовке объектов.
    private final Color tmpColor = new Color();                                // Переиспользуемый цвет.

    // Прямоугольник поля мини-карты в экранных координатах (верх командной панели).
    public Rectangle GetBounds()
    {
        return new Rectangle(bounds().x, bounds().y, bounds().width, bounds().height);
    }

    // Размер поля: на низком окне мини-карта уступает место сводке и карточке
    // выбранного объекта — иначе на 720 px в панель не встаёт ни список чемпионов,
    // ни подсказки. Широкая панель не даёт расти дальше, поэтому потолок жёсткий.
    public static int size()
    {
        int byHeight = Math.round(Gdx.graphics.getHeight() * 0.30f) - (int) (MARGIN + PADDING * 2f);
        return Math.max(MIN_SIZE, Math.min(MAX_SIZE, byHeight));
    }

    // То же, что GetBounds, но без выделения: для внутренней отрисовки каждый кадр.
    // Отступ считается от рамки карточки, а не от поля карты, иначе верхняя граница
    // карточки впритык уходит за край экрана.
    private Rectangle bounds()
    {
        int size = size();
        bounds.set((GameWorld.COMMAND_PANEL_WIDTH - size) / 2f,
                Gdx.graphics.getHeight() - MARGIN - PADDING - size, size, size);
        return bounds;
    }

    // Y-координата верха области под мини-картой: кнопки и информация о выбранном
    // объекте выводятся ниже этой границы, чтобы не залезать на мини-карту.
    public static float GetBelowTop()
    {
        return Gdx.graphics.getHeight() - MARGIN - PADDING * 2f - size();
    }

    // Рисует мини-карту: карточку, сетку, точки объектов, затемнение вне вида
    // камеры и рамку видимой области. visibleWorld — мировой прямоугольник камеры (может быть null).
    public void Show(SpriteBatch batch, GameWorld world, Rectangle visibleWorld, BattleObject selected)
    {
        Rectangle map = bounds();
        float x = map.x;
        float y = map.y;
        float w = map.width;
        float h = map.height;

        UiTheme.card(batch, x - PADDING, y - PADDING, w + PADDING * 2f, h + PADDING * 2f,
                UiTheme.CARD_DARK, UiTheme.EDGE_SOFT, 8, 1);

        // Поле карты чуть светлее рамки — иначе карточка и карта сливаются в чёрное пятно.
        UiTheme.rect(batch, x, y, w, h, UiTheme.MINIMAP_BG);
        drawGrid(batch, x, y, w, h);

        Rectangle view = viewRectOnMap(map, world, visibleWorld);
        if (view != null)
        {
            UiTheme.rect(batch, view.x, view.y, view.width, view.height, INSIDE_VIEW);
        }

        for (PlacedObject object : world.GetUnits())
        {
            if (object.IsDead() || !(object instanceof BattleObject))
            {
                continue;
            }

            BattleObject battleObject = (BattleObject) object;
            WorldToMinimap(map, world,
                    object.getX() + object.getWidth() / 2f,
                    object.getY() + object.getHeight() / 2f,
                    point);

            Color faction = battleObject.getFraction() != null ? battleObject.getFraction().getColor() : Color.WHITE;
            drawMarker(batch, battleObject, point.x, point.y, faction);
        }

        if (selected != null && !selected.IsDead())
        {
            WorldToMinimap(map, world,
                    selected.getX() + selected.getWidth() / 2f,
                    selected.getY() + selected.getHeight() / 2f,
                    point);
            float ringSize = CORE_SQUARE + 8f;
            batch.setColor(UiTheme.withAlpha(UiTheme.TITLE, 0.9f, tmpColor));
            batch.draw(UiTheme.ring(32), point.x - ringSize / 2f, point.y - ringSize / 2f, ringSize, ringSize);
            batch.setColor(Color.WHITE);
        }

        // Затемнение идёт поверх точек: под светлой кладкой точки вне вида такие же
        // яркие, как внутри, и «затемни всё кроме камеры» ничего не сообщало бы.
        if (view != null)
        {
            dimOutsideView(batch, x, y, w, h, view);
            drawViewFrame(batch, view);
        }
    }

    // Ядро — самое важное строение, поэтому у него крупный квадрат с обводкой; шахта —
    // квадрат с золотой точкой (владение видно по цвету квадрата, а не по точке);
    // башня — квадрат поменьше; юнит — точка. Различение работает и как легенда:
    // иконки те же, что игрок видит на поле.
    private void drawMarker(SpriteBatch batch, BattleObject object, float cx, float cy, Color faction)
    {
        if (object instanceof BuildingCore)
        {
            float half = CORE_SQUARE / 2f;
            UiTheme.rect(batch, cx - half, cy - half, CORE_SQUARE, CORE_SQUARE,
                    UiTheme.withAlpha(faction, 0.95f, tmpColor));
            UiTheme.rect(batch, cx - half + 1f, cy - half + 1f, CORE_SQUARE - 2f, 1f, UiTheme.CARD_DARK);
            UiTheme.rect(batch, cx - half + 1f, cy + half - 2f, CORE_SQUARE - 2f, 1f, UiTheme.CARD_DARK);
            UiTheme.rect(batch, cx - half, cy - half + 1f, 1f, CORE_SQUARE - 2f, UiTheme.CARD_DARK);
            UiTheme.rect(batch, cx + half - 1f, cy - half + 1f, 1f, CORE_SQUARE - 2f, UiTheme.CARD_DARK);
            return;
        }

        if (object instanceof BuildingGoldMine)
        {
            float half = MINE_SQUARE / 2f;
            UiTheme.rect(batch, cx - half, cy - half, MINE_SQUARE, MINE_SQUARE,
                    UiTheme.withAlpha(faction, 0.9f, tmpColor));
            UiWidgets.factionDot(batch, cx, cy, MINE_DOT, UiTheme.ACCENT);
            return;
        }

        // Колодец жизни — квадрат шахты, но с точкой здоровья: обе точки спорного
        // нейтрального здания читаются одним силуэтом и разным акцентом.
        if (object instanceof BuildingLifeWell)
        {
            float half = MINE_SQUARE / 2f;
            UiTheme.rect(batch, cx - half, cy - half, MINE_SQUARE, MINE_SQUARE,
                    UiTheme.withAlpha(faction, 0.9f, tmpColor));
            UiWidgets.factionDot(batch, cx, cy, MINE_DOT, UiTheme.HP_HIGH);
            return;
        }

        // Баллиста — тот же квадрат, но с красной точкой: спорное нейтральное здание,
        // которое стреляет, читается акцентом цвета.
        if (object instanceof BuildingBallista)
        {
            float half = MINE_SQUARE / 2f;
            UiTheme.rect(batch, cx - half, cy - half, MINE_SQUARE, MINE_SQUARE,
                    UiTheme.withAlpha(faction, 0.9f, tmpColor));
            UiWidgets.factionDot(batch, cx, cy, MINE_DOT, UiTheme.HP_LOW);
            return;
        }

        // Медицинская палатка — тот же квадрат, но с белой точкой: она не бьёт и не лечит
        // точку, а ускоряет реген всей фракции, и силуэт спорного нейтрального здания
        // обязана отличать от шахты, колодца и баллисты.
        if (object instanceof BuildingMedicalTent)
        {
            float half = MINE_SQUARE / 2f;
            UiTheme.rect(batch, cx - half, cy - half, MINE_SQUARE, MINE_SQUARE,
                    UiTheme.withAlpha(faction, 0.9f, tmpColor));
            UiWidgets.factionDot(batch, cx, cy, MINE_DOT, UiTheme.TITLE);
            return;
        }

        // Аванпост — тот же квадрат, но с янтарной точкой: спорное нейтральное здание
        // якоря спавна волн обязано отличаться от шахты, колодца, баллисты и палатки.
        if (object instanceof BuildingOutpost)
        {
            float half = MINE_SQUARE / 2f;
            UiTheme.rect(batch, cx - half, cy - half, MINE_SQUARE, MINE_SQUARE,
                    UiTheme.withAlpha(faction, 0.9f, tmpColor));
            UiWidgets.factionDot(batch, cx, cy, MINE_DOT, UiTheme.HP_MID);
            return;
        }

        // Мастерская инженера — тот же квадрат, но со стальной точкой: она не бьёт, не
        // лечит точку и не спавнит волны, а чинит здания фракции, и обязана отличаться от
        // шахты, колодца, баллисты, палатки и аванпоста.
        if (object instanceof BuildingEngineersWorkshop)
        {
            float half = MINE_SQUARE / 2f;
            UiTheme.rect(batch, cx - half, cy - half, MINE_SQUARE, MINE_SQUARE,
                    UiTheme.withAlpha(faction, 0.9f, tmpColor));
            UiWidgets.factionDot(batch, cx, cy, MINE_DOT, UiTheme.STEEL);
            return;
        }

        // Пушка — тот же квадрат, но с латунной точкой: единственное нейтральное здание,
        // которое бьёт по площади и по своим тоже, и обязано отличаться от баллисты.
        if (object instanceof BuildingCannon)
        {
            float half = MINE_SQUARE / 2f;
            UiTheme.rect(batch, cx - half, cy - half, MINE_SQUARE, MINE_SQUARE,
                    UiTheme.withAlpha(faction, 0.9f, tmpColor));
            UiWidgets.factionDot(batch, cx, cy, MINE_DOT, UiTheme.EDGE);
            return;
        }

        if (object instanceof BuildingTower)
        {
            UiTheme.rect(batch, cx - TOWER_SQUARE / 2f, cy - TOWER_SQUARE / 2f,
                    TOWER_SQUARE, TOWER_SQUARE, UiTheme.withAlpha(faction, 0.9f, tmpColor));
            return;
        }

        if (object instanceof BuildingBarbarianCamp)
        {
            UiTheme.rect(batch, cx - CAMP_SQUARE / 2f, cy - CAMP_SQUARE / 2f,
                    CAMP_SQUARE, CAMP_SQUARE, UiTheme.withAlpha(faction, 0.9f, tmpColor));
            return;
        }

        UiWidgets.factionDot(batch, cx, cy, UNIT_DOT, UiTheme.withAlpha(faction, 0.95f, tmpColor));
    }

    // Сетка: помогает соотнести точку карты с четвертью поля, не превращая фон в шум.
    private void drawGrid(SpriteBatch batch, float x, float y, float w, float h)
    {
        for (int i = 1; i < GRID_DIVISIONS; i++)
        {
            float gx = x + w * i / GRID_DIVISIONS;
            float gy = y + h * i / GRID_DIVISIONS;
            UiTheme.rect(batch, gx, y, 1f, h, UiTheme.GRID);
            UiTheme.rect(batch, x, gy, w, 1f, UiTheme.GRID);
        }
    }

    // Всё, что вне текущего вида камеры, уходит под затемнение: сразу видно,
    // куда надо вести камеру, без разглядывания тонкой рамки.
    private void dimOutsideView(SpriteBatch batch, float x, float y, float w, float h, Rectangle view)
    {
        UiTheme.rect(batch, x, view.y + view.height, w, y + h - (view.y + view.height), UiTheme.OUTSIDE_VIEW);
        UiTheme.rect(batch, x, y, w, view.y - y, UiTheme.OUTSIDE_VIEW);
        UiTheme.rect(batch, x, view.y, view.x - x, view.height, UiTheme.OUTSIDE_VIEW);
        UiTheme.rect(batch, view.x + view.width, view.y, x + w - (view.x + view.width), view.height, UiTheme.OUTSIDE_VIEW);
    }

    // Рамка видимой области: латунная линия с утолщёнными углами.
    private void drawViewFrame(SpriteBatch batch, Rectangle view)
    {
        float line = Math.min(VIEW_RECT_LINE_WIDTH, Math.min(view.width, view.height) / 2f);
        Color frame = UiTheme.ACCENT;

        UiTheme.rect(batch, view.x, view.y, view.width, line, frame);
        UiTheme.rect(batch, view.x, view.y + view.height - line, view.width, line, frame);
        UiTheme.rect(batch, view.x, view.y, line, view.height, frame);
        UiTheme.rect(batch, view.x + view.width - line, view.y, line, view.height, frame);

        float corner = Math.min(14f, Math.min(view.width, view.height) / 3f);
        UiTheme.rect(batch, view.x, view.y, corner, line + 1f, UiTheme.TITLE);
        UiTheme.rect(batch, view.x + view.width - corner, view.y, corner, line + 1f, UiTheme.TITLE);
        UiTheme.rect(batch, view.x, view.y + view.height - line - 1f, corner, line + 1f, UiTheme.TITLE);
        UiTheme.rect(batch, view.x + view.width - corner, view.y + view.height - line - 1f, corner, line + 1f, UiTheme.TITLE);
    }

    // Рамка вида в координатах мини-карты; null, если видимой области нет или она
    // целиком вышла за пределы карты.
    private Rectangle viewRectOnMap(Rectangle map, GameWorld world, Rectangle visibleWorld)
    {
        if (visibleWorld == null)
        {
            return null;
        }
        Rectangle view = WorldRectToMinimap(map, world, visibleWorld, viewRect);
        if (view.width <= 0f || view.height <= 0f)
        {
            return null;
        }
        return view;
    }

    // Переводит мировую точку в координаты мини-карты: X масштабируется по ширине карты,
    // Y — по высоте без инверсии, поэтому север мира (+Y) попадает в верх мини-карты.
    // Размер карты берётся у мира: сценарии живут не только на стандартной карте.
    public static Vector2 WorldToMinimap(Rectangle bounds, GameWorld world, float worldX, float worldY, Vector2 out)
    {
        return out.set(
                bounds.x + worldX / world.getWorldRight() * bounds.width,
                bounds.y + worldY / world.getWorldTop() * bounds.height);
    }

    // Переводит точку мини-карты (экранные координаты, Y снизу вверх) обратно в мир.
    // Обратна WorldToMinimap: клик по точке возвращает ровно ту часть карты, которую она изображает.
    public static Vector2 MinimapToWorld(Rectangle bounds, GameWorld world, float screenX, float screenY, Vector2 out)
    {
        return out.set(
                (screenX - bounds.x) / bounds.width * world.getWorldRight(),
                (screenY - bounds.y) / bounds.height * world.getWorldTop());
    }

    // Переводит мировой прямоугольник (видимую область камеры) в координаты мини-карты.
    // Часть прямоугольника за пределами карты обрезается по границам мини-карты.
    public static Rectangle WorldRectToMinimap(Rectangle bounds, GameWorld world, Rectangle worldRect, Rectangle out)
    {
        float left = bounds.x + worldRect.x / world.getWorldRight() * bounds.width;
        float right = bounds.x + (worldRect.x + worldRect.width) / world.getWorldRight() * bounds.width;
        float bottom = bounds.y + worldRect.y / world.getWorldTop() * bounds.height;
        float top = bounds.y + (worldRect.y + worldRect.height) / world.getWorldTop() * bounds.height;

        float maxX = bounds.x + bounds.width;
        float maxY = bounds.y + bounds.height;
        left = Math.max(bounds.x, Math.min(left, maxX));
        right = Math.max(bounds.x, Math.min(right, maxX));
        bottom = Math.max(bounds.y, Math.min(bottom, maxY));
        top = Math.max(bounds.y, Math.min(top, maxY));

        return out.set(Math.min(left, right), Math.min(bottom, top),
                Math.abs(right - left), Math.abs(top - bottom));
    }

    // Обрабатывает клик по мини-карте: если клик попал в её границы, возвращает
    // мировые координаты соответствующей точки карты, иначе null.
    public Vector2 ScreenClickToWorld(GameWorld world, int screenX, int flippedY)
    {
        Rectangle map = bounds();
        if (!map.contains(screenX, flippedY))
        {
            return null;
        }
        return MinimapToWorld(map, world, screenX, flippedY, new Vector2());
    }
}
