package ru.gigabyteartur.weights_of_war.ui;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.math.Rectangle;
import java.util.ArrayList;
import ru.gigabyteartur.weights_of_war.GameWorld;
import ru.gigabyteartur.weights_of_war.RtsCameraController;
import ru.gigabyteartur.weights_of_war.chronicle.ChronicleEvent;

// Летопись поверх поля боя: тосты о самых свежих событиях и окно со всей лентой.
//
// Тосты живут в реальном времени, а не в игровом: на скорости 60 событие
// пяти минут боя пролетело бы за пару кадров, и прочитать его было бы нельзя.
// Координаты — экраные, как у всей командной панели (X от левого края, Y вверх).
public class ChronicleOverlay
{
    public final static int MAX_TOASTS = 3;              // Сколько тостов висит одновременно.
    public final static float TOAST_LIFE = 4f;           // Время жизни тоста, реальных секунд.
    public final static float AUTO_SHOW_DELAY = 2.5f;    // Пауза перед автопоказом ленты по итогам боя.
    public final static float ROW_HEIGHT = 22f;          // Строка ленты, px.

    private final static float WINDOW_WIDTH = 520f;      // Ширина окна, px.
    private final static float WINDOW_HEIGHT = 420f;     // Высота окна, px.
    private final static float TOAST_WIDTH = 380f;       // Ширина тоста, px.
    private final static float TOAST_HEIGHT = 34f;       // Высота тоста, px.
    private final static float TOAST_GAP = 8f;           // Зазор между тостами, px.
    private final static float TOAST_TOP = 84f;          // Отступ верхнего тоста от верхнего края экрана, px.
    private final static float FADE_TAIL = 0.6f;         // Затухание тоста в конце жизни, сек.
    private final static float HEADER_HEIGHT = 46f;      // Шапка окна над списком, px.
    private final static float FOOTER_HEIGHT = 26f;      // Служебная строка под списком, px.
    private final static float TIME_COLUMN = 58f;        // Ширина колонки времени, px.
    private final static float ROW_GAP = 6f;             // Зазор между временем и значком фракции, px.
    private final static float SIDE_PADDING = 14f;       // Поле окна по горизонтали, px.

    private final GameWorld world;
    private final RtsCameraController cameraController;
    private final ArrayList<Toast> toasts = new ArrayList<Toast>();
    private final Rectangle windowBounds = new Rectangle();
    private final Rectangle listBounds = new Rectangle();
    private final Rectangle closeBounds = new Rectangle();
    private final Color tmpColor = new Color();
    private final Color tmpColor2 = new Color();

    private int consumed = 0;                            // Сколько событий ленты уже прошли в тосты.
    private boolean open = false;
    private float autoShowTimer = -1f;                   // Осталось до автопоказа; отрицательное — не ожидается.

    public ChronicleOverlay(GameWorld world, RtsCameraController cameraController)
    {
        this.world = world;
        this.cameraController = cameraController;
    }

    // Продвигает таймеры тостов и автопоказ. Дельта — реальное время кадра.
    public void Update(float delta)
    {
        for (int i = toasts.size() - 1; i >= 0; i--)
        {
            Toast toast = toasts.get(i);
            toast.age += delta;
            if (toast.age >= TOAST_LIFE)
            {
                toasts.remove(i);
            }
        }

        RaiseNewToasts();

        if (autoShowTimer < 0f)
        {
            return;
        }
        autoShowTimer -= delta;
        if (autoShowTimer <= 0f)
        {
            autoShowTimer = -1f;
            open = true;
        }
    }

    // Переключает окно: игрок сам зовёт ленту и убирает её. Ручное переключение
    // отменяет автопоказ — иначе окно выпрыгнуло бы сразу после того, как его закрыли.
    public void Toggle()
    {
        autoShowTimer = -1f;
        open = !open;
    }

    public boolean IsOpen()
    {
        return open;
    }

    // Итог боя: лента нужна ровно тогда, когда смотреть на ареной уже не на что,
    // но не мгновенно — последний бой должен доиграть на глазах.
    public void OnGameOver()
    {
        if (!open)
        {
            autoShowTimer = AUTO_SHOW_DELAY;
        }
    }

    // Esc закрытого окна не тратится: он остаётся выходом из игры.
    public boolean HandleKey(int keycode)
    {
        if (open && keycode == Input.Keys.ESCAPE)
        {
            open = false;
            autoShowTimer = -1f;
            return true;
        }
        return false;
    }

    // Клик принадлежит окну, если оно открыто: иначе под плашкой выбор отряда
    // продолжал бы работать, и игрок снимал бы выделение, не заметив этого.
    public boolean HandleClick(float x, float y)
    {
        if (!open)
        {
            return false;
        }
        layout();
        if (closeBounds.contains(x, y))
        {
            open = false;
            autoShowTimer = -1f;
            return true;
        }
        ChronicleEvent event = EventAt(x, y);
        if (event != null && cameraController != null)
        {
            cameraController.centerOn(event.GetX(), event.GetY());
        }
        return windowBounds.contains(x, y);
    }

    // Событие под курсором или null, если курсор мимо строк ленты.
    public ChronicleEvent EventAt(float x, float y)
    {
        if (!open)
        {
            return null;
        }
        layout();
        if (!listBounds.contains(x, y))
        {
            return null;
        }

        ArrayList<ChronicleEvent> events = world.GetChronicle().GetEvents();
        int row = (int) ((listBounds.y + listBounds.height - y) / ROW_HEIGHT);
        int index = events.size() - 1 - row;
        if (row < 0 || index < 0 || index >= events.size())
        {
            return null;
        }
        return events.get(index);
    }

    // Область строк ленты — по ней проверяют попадание клика и рисуют сами строки.
    public Rectangle GetListBounds()
    {
        layout();
        return new Rectangle(listBounds.x, listBounds.y, listBounds.width, listBounds.height);
    }

    // Квадратик крестика: тот же прямоугольник, что слушает клик закрытия.
    public Rectangle GetCloseBounds()
    {
        layout();
        return new Rectangle(closeBounds.x, closeBounds.y, closeBounds.width, closeBounds.height);
    }

    public int GetToastCount()
    {
        return toasts.size();
    }

    // Тосты поверх арены, окно — поверх тостов: открытая лента перекрывает всё,
    // и в этот момент свежие события уже не нужны, они в ленте.
    public void Show(SpriteBatch batch)
    {
        layout();
        if (!toasts.isEmpty())
        {
            drawToasts(batch);
        }
        if (open)
        {
            drawWindow(batch);
        }
    }

    // --------------------------------------------------------------------- тосты

    // В тост идут только события на карте: начало и итог боя игрок видит и без ленты,
    // и всплывать ими — значит закрывать арену в тот момент, когда бой только начался.
    private void RaiseNewToasts()
    {
        ArrayList<ChronicleEvent> events = world.GetChronicle().GetEvents();
        while (consumed < events.size())
        {
            ChronicleEvent event = events.get(consumed++);
            if (!IsToastEvent(event.GetKind()))
            {
                continue;
            }
            toasts.add(new Toast(event));
            while (toasts.size() > MAX_TOASTS)
            {
                toasts.remove(0);
            }
        }
    }

    private static boolean IsToastEvent(ChronicleEvent.Kind kind)
    {
        return kind != ChronicleEvent.Kind.BATTLE_OPENED && kind != ChronicleEvent.Kind.BATTLE_CLOSED;
    }

    private void drawToasts(SpriteBatch batch)
    {
        BitmapFont font = GameFonts.small();
        float areaLeft = GameWorld.COMMAND_PANEL_WIDTH;
        float centerX = areaLeft + (Gdx.graphics.getWidth() - areaLeft) / 2f;
        float y = Gdx.graphics.getHeight() - TOAST_TOP;

        for (int i = toasts.size() - 1; i >= 0; i--)
        {
            Toast toast = toasts.get(i);
            float alpha = toast.age > TOAST_LIFE - FADE_TAIL
                    ? Math.max(0f, (TOAST_LIFE - toast.age) / FADE_TAIL) : 1f;
            drawToast(batch, font, toast.event, centerX, y, alpha);
            y -= TOAST_HEIGHT + TOAST_GAP;
        }
    }

    private void drawToast(SpriteBatch batch, BitmapFont font, ChronicleEvent event,
                           float centerX, float top, float alpha)
    {
        float left = centerX - TOAST_WIDTH / 2f;
        // Заливка и рамка пишут в РАЗНЫЕ scratch-цвета: один экземпляр на два аргумента
        // оставляет плашку цветом рамки, а текст рисуется тем же цветом и пропадает.
        UiTheme.card(batch, left, top - TOAST_HEIGHT, TOAST_WIDTH, TOAST_HEIGHT,
                UiTheme.withAlpha(UiTheme.CARD_DARK, 0.92f * alpha, tmpColor),
                UiTheme.withAlpha(TintColor(event), 0.8f * alpha, tmpColor2), 8, 1);

        float textTop = top - (TOAST_HEIGHT - GameFonts.heightOf(font)) / 2f;
        drawRowText(batch, font, event, left + 10f, textTop, TOAST_WIDTH - 34f, alpha);
    }

    // ----------------------------------------------------------------------- окно

    private void drawWindow(SpriteBatch batch)
    {
        UiWidgets.card(batch, windowBounds.x, windowBounds.y, windowBounds.width, windowBounds.height);

        BitmapFont titleFont = GameFonts.title();
        BitmapFont font = GameFonts.small();
        float left = windowBounds.x + SIDE_PADDING;
        float right = windowBounds.x + windowBounds.width - SIDE_PADDING;
        float titleY = windowBounds.y + windowBounds.height - 16f;
        UiWidgets.sectionTitle(batch, titleFont, left, titleY, "Летопись боя", UiTheme.ACCENT);

        drawCloseButton(batch, titleFont);
        UiWidgets.divider(batch, left, titleY - GameFonts.heightOf(titleFont) - 8f, right - left);

        ArrayList<ChronicleEvent> events = world.GetChronicle().GetEvents();
        if (events.isEmpty())
        {
            font.setColor(UiTheme.LABEL);
            font.draw(batch, "событий пока нет", left + 4f, listBounds.y + listBounds.height - 8f);
            font.setColor(Color.WHITE);
            return;
        }

        float rowTop = listBounds.y + listBounds.height;
        int rows = VisibleRowCount();
        int shown = Math.min(rows, events.size());
        for (int row = 0; row < shown; row++)
        {
            ChronicleEvent event = events.get(events.size() - 1 - row);
            float textTop = rowTop - row * ROW_HEIGHT - (ROW_HEIGHT - GameFonts.heightOf(font)) / 2f;
            float rowLeft = left + TIME_COLUMN + ROW_GAP;
            drawTime(batch, font, event, left, textTop);
            drawRowText(batch, font, event, rowLeft, textTop,
                    listBounds.x + listBounds.width - rowLeft - 12f, 1f);
        }

        if (events.size() > shown)
        {
            font.setColor(UiTheme.LABEL);
            font.draw(batch, "показаны последние " + shown + " из " + events.size(),
                    left + 4f, windowBounds.y + 16f);
            font.setColor(Color.WHITE);
        }
    }

    // Крестик в углу окна: Esc ленту закрывает, но мышью окно тоже должно
    // закрываться — игрок ищет значок, а не запоминает горячую клавишу.
    private void drawCloseButton(SpriteBatch batch, BitmapFont font)
    {
        float mouseX = Gdx.input.getX();
        float mouseY = Gdx.graphics.getHeight() - Gdx.input.getY();
        boolean hovered = UiWidgets.button(batch, font, closeBounds, "", mouseX, mouseY, false, UiTheme.HP_LOW);

        int mark = Math.round(Math.min(closeBounds.width, closeBounds.height) - 12f);
        batch.setColor(hovered ? UiTheme.TITLE : UiTheme.withAlpha(UiTheme.TITLE, 0.8f, tmpColor));
        batch.draw(UiTheme.closeMark(mark),
                closeBounds.x + (closeBounds.width - mark) / 2f,
                closeBounds.y + (closeBounds.height - mark) / 2f, mark, mark);
        batch.setColor(Color.WHITE);
    }

    // Значок фракции и текст события: значок читается раньше слова и позволяет найти
    // нужную строку, когда названий фракций в ленте несколько.
    private void drawRowText(SpriteBatch batch, BitmapFont font, ChronicleEvent event, float x, float textTop,
                             float maxWidth, float alpha)
    {
        Color tint = TintColor(event);
        float centerY = textTop - GameFonts.heightOf(font) * 0.34f;
        if (event.GetTintFraction() != null)
        {
            batch.setColor(UiTheme.withAlpha(tint, alpha, tmpColor));
            batch.draw(UiTheme.circle(9), x + 1f, centerY - 4.5f, 9f, 9f);
            batch.setColor(Color.WHITE);
        }

        String text = UiWidgets.fitText(font, event.Describe(), maxWidth);
        font.setColor(UiTheme.withAlpha(tint, alpha, tmpColor));
        font.draw(batch, text, x + 16f, textTop);
        font.setColor(Color.WHITE);
    }

    private void drawTime(SpriteBatch batch, BitmapFont font, ChronicleEvent event, float x, float textTop)
    {
        String time = ChronicleEvent.FormatTime(event.GetGameSeconds());
        font.setColor(UiTheme.LABEL);
        font.draw(batch, time, x + TIME_COLUMN - GameFonts.widthOf(font, time), textTop);
        font.setColor(Color.WHITE);
    }

    // Цвет строки: действующее лицо, а если его нет — тот, кого лишили. У выбывания
    // команды цвета нет вовсе, и строка остаётся серой.
    private static Color TintColor(ChronicleEvent event)
    {
        Color color = event.GetTintFraction() == null ? null : event.GetTintFraction().getColor();
        return color == null ? UiTheme.LABEL : color;
    }

    private int VisibleRowCount()
    {
        return Math.max(1, (int) (listBounds.height / ROW_HEIGHT));
    }

    // -------------------------------------------------------------------- геометрия

    // Окно центрируется по области арены, а не по экрану: иначе половина плашки
    // вставала бы над командной панелью.
    private void layout()
    {
        int screenWidth = Gdx.graphics.getWidth();
        int screenHeight = Gdx.graphics.getHeight();
        float areaLeft = GameWorld.COMMAND_PANEL_WIDTH;
        float areaWidth = Math.max(200f, screenWidth - areaLeft);

        float width = Math.min(WINDOW_WIDTH, areaWidth - 24f);
        float height = Math.min(WINDOW_HEIGHT, screenHeight - 48f);
        float x = areaLeft + (areaWidth - width) / 2f;
        float y = (screenHeight - height) / 2f;
        windowBounds.set(x, y, width, height);

        listBounds.set(x + SIDE_PADDING, y + FOOTER_HEIGHT, width - SIDE_PADDING * 2f,
                height - HEADER_HEIGHT - FOOTER_HEIGHT);
        closeBounds.set(x + width - 34f, y + height - 36f, 26f, 26f);
    }

    // Один тост: событие и сколько реальных секунд оно уже висит.
    private static final class Toast
    {
        private final ChronicleEvent event;
        private float age;

        private Toast(ChronicleEvent event)
        {
            this.event = event;
        }
    }
}
