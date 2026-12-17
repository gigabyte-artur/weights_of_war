package ru.gigabyteartur.weights_of_war.ui;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.math.Rectangle;

// Виджеты командного интерфейса: карточки, кнопки, строки «метка — значение»,
// полосы значений и значки фракций.
//
// Всё рисуется в уже открытом SpriteBatch (никаких ShapeRenderer-проходов посреди
// батча: переход между ними сбрасывает пакет и стоит вызовов gl), поэтому порядок
// слоёв задаётся порядком вызовов, а не переключением рендереров.
public final class UiWidgets
{
    private final static int CARD_RADIUS = 7;                                 // Скругление карточек панели, px.
    private final static int BUTTON_RADIUS = 6;                               // Скругление кнопок, px.
    private final static int CARD_BORDER = 1;                                 // Толщина окантовки карточки, px.
    private final static int BUTTON_BORDER = 1;                               // Толщина окантовки кнопки, px.
    private final static String ELLIPSIS = "…";

    private final static GlyphLayout layout = new GlyphLayout();              // Переиспользуемый измеритель текста.
    private final static Color tmpColor = new Color();                        // Переиспользуемый цвет для градиентов/подложек.

    private UiWidgets()
    {
    }

    // Тёмная карточка-плашка с латунной окантовкой и мягкой тенью.
    public static void card(SpriteBatch batch, float x, float y, float w, float h)
    {
        card(batch, x, y, w, h, UiTheme.CARD, UiTheme.EDGE_SOFT);
    }

    // То же, но с явными цветами заполнения и рамки.
    public static void card(SpriteBatch batch, float x, float y, float w, float h, Color fill, Color border)
    {
        UiTheme.card(batch, x, y, w, h, fill, border, CARD_RADIUS, CARD_BORDER);
    }

    // Карточка с акцентной линейкой сверху — так секция отличается от просто плашки.
    public static void accentedCard(SpriteBatch batch, float x, float y, float w, float h, Color accent)
    {
        card(batch, x, y, w, h);
        if (accent != null && h > CARD_RADIUS * 2f)
        {
            UiTheme.rect(batch, x + CARD_RADIUS, y + h - CARD_BORDER - 2f, w - CARD_RADIUS * 2f, 2f,
                    UiTheme.withAlpha(accent, 0.75f, tmpColor));
        }
    }

    // Заголовок секции: короткая акцентная черта слева + светлый текст.
    // y — верх строки (шрифт рисуется вниз от него), поэтому черта центруется по
    // высоте строки, а не по самому y: иначе она повисает над заголовком.
    public static void sectionTitle(SpriteBatch batch, BitmapFont font, float x, float y, String title, Color accent)
    {
        float lineHeight = font.getLineHeight();
        float ruleHeight = Math.max(6f, lineHeight * 0.62f);
        UiTheme.rect(batch, x, y - (lineHeight + ruleHeight) / 2f, 3f, ruleHeight, accent);
        font.setColor(UiTheme.TITLE);
        font.draw(batch, title, x + 9f, y);
        font.setColor(Color.WHITE);
    }

    // Кнопка с состояниями: покой / наведение / нажатие. Возвращает true, если
    // курсор над кнопкой, — вызывающему не нужно заново мерить прямоугольник.
    public static boolean button(SpriteBatch batch, BitmapFont font, Rectangle bounds, String label,
                                 float mouseX, float mouseY, boolean pressed, Color accent)
    {
        boolean hovered = bounds.contains(mouseX, mouseY);
        Color fill = pressed ? UiTheme.BTN_PRESS : (hovered ? UiTheme.BTN_HOVER : UiTheme.BTN);
        Color border = (pressed || hovered) ? UiTheme.EDGE : UiTheme.EDGE_SOFT;

        UiTheme.card(batch, bounds.x, bounds.y, bounds.width, bounds.height, fill,
                border, BUTTON_RADIUS, BUTTON_BORDER);

        // Акцентная полоска по левому краю: читается как «это действие», и сразу
        // видно наведение, когда текста мало.
        if (accent != null && bounds.height > BUTTON_RADIUS * 2f)
        {
            UiTheme.rect(batch, bounds.x + BUTTON_BORDER, bounds.y + BUTTON_RADIUS,
                    3f, bounds.height - BUTTON_RADIUS * 2f,
                    pressed ? accent : UiTheme.withAlpha(accent, hovered ? 1f : 0.7f, tmpColor));
        }

        String text = fitText(font, label, bounds.width - 16f);
        layout.setText(font, text);
        float textX = bounds.x + (bounds.width - layout.width) / 2f;
        float textY = bounds.y + (bounds.height + layout.height) / 2f - 1f;

        // Нажатая кнопка «утоплена»: подпись съезжает на пиксель вниз.
        font.setColor(pressed ? UiTheme.LABEL : UiTheme.TITLE);
        font.draw(batch, text, textX, textY - (pressed ? 1f : 0f));
        font.setColor(Color.WHITE);
        return hovered;
    }

    // Строка «метка слева — значение справа» (правый край строки = x + width).
    public static void statRow(SpriteBatch batch, BitmapFont font, float x, float y, float width,
                               String label, String value)
    {
        statRow(batch, font, x, y, width, label, value, UiTheme.VALUE);
    }

    // То же, но цвет значения задаётся вызывающим (фракция, тревожное число и т.п.).
    public static void statRow(SpriteBatch batch, BitmapFont font, float x, float y, float width,
                               String label, String value, Color valueColor)
    {
        float valueWidth = GameFonts.widthOf(font, value);
        String fittedLabel = fitText(font, label, width - valueWidth - 12f);

        font.setColor(UiTheme.LABEL);
        font.draw(batch, fittedLabel, x, y);
        font.setColor(valueColor == null ? UiTheme.VALUE : valueColor);
        font.draw(batch, value, x + width - valueWidth, y);
        font.setColor(Color.WHITE);
    }

    // Разделитель между группами строк.
    public static void divider(SpriteBatch batch, float x, float y, float width)
    {
        UiTheme.rect(batch, x, y, width, 1f, UiTheme.withAlpha(UiTheme.EDGE_SOFT, 0.55f, tmpColor));
    }

    // Горизонтальная полоса значения с тёмной подложкой и риской-делением на 4 части.
    public static void bar(SpriteBatch batch, float x, float y, float width, float height,
                           float ratio, Color fillColor)
    {
        float clamped = Math.max(0f, Math.min(1f, ratio));

        UiTheme.rect(batch, x, y, width, height, UiTheme.CARD_DARK);
        if (clamped > 0f)
        {
            UiTheme.rect(batch, x, y, width * clamped, height, fillColor);
            // Светлая кромка сверху — полоса перестаёт выглядеть плоским пятном.
            UiTheme.rect(batch, x, y + height - 1f, width * clamped, 1f,
                    UiTheme.lighten(fillColor, 0.35f, tmpColor));
        }
        UiTheme.rect(batch, x, y, 1f, height, UiTheme.withAlpha(UiTheme.EDGE_SOFT, 0.8f, tmpColor));
        UiTheme.rect(batch, x + width - 1f, y, 1f, height, UiTheme.withAlpha(UiTheme.EDGE_SOFT, 0.8f, tmpColor));
    }

    // Круглый маркер фракции с тёмной обводкой: на светлой кладке чистый цвет
    // растворяется, обводка же держит форму значка.
    public static void factionDot(SpriteBatch batch, float centerX, float centerY, float diameter, Color color)
    {
        float r = diameter / 2f;
        batch.setColor(UiTheme.withAlpha(UiTheme.SHADOW, 0.9f, tmpColor));
        batch.draw(UiTheme.circle(Math.max(3, (int) (diameter + 3f))), centerX - r - 1.5f, centerY - r - 1.5f,
                diameter + 3f, diameter + 3f);
        batch.setColor(color);
        batch.draw(UiTheme.circle(Math.max(3, (int) diameter)), centerX - r, centerY - r, diameter, diameter);
        batch.setColor(Color.WHITE);
    }

    // Текст, обрезанный по ширине с многоточием (панель 300 px, имена сенсоров длиннее).
    public static String fitText(BitmapFont font, String text, float maxWidth)
    {
        if (text == null || text.isEmpty() || GameFonts.widthOf(font, text) <= maxWidth)
        {
            return text;
        }

        float ellipsisWidth = GameFonts.widthOf(font, ELLIPSIS);
        if (maxWidth <= ellipsisWidth)
        {
            return "";
        }

        int end = text.length();
        while (end > 0 && GameFonts.widthOf(font, text.substring(0, end) + ELLIPSIS) > maxWidth)
        {
            end--;
        }
        return text.substring(0, end) + ELLIPSIS;
    }
}
