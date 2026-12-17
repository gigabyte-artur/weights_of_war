package ru.gigabyteartur.weights_of_war.ui;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.freetype.FreeTypeFontGenerator;
import com.badlogic.gdx.graphics.g2d.freetype.FreeTypeFontGenerator.FreeTypeFontParameter;

// Шрифты интерфейса: набор фиксированных размеров вместо временной смены масштаба
// общего BitmapFont в каждом чужом вызове (font.getData().setScale(...)).
//
// Масштаб у BitmapFont общий на весь объект: «уменьшить, нарисовать подпись,
// восстановить» работает, пока вызовы не переплетаются, но молча ломает соседний
// текст при любом раннем выходе. Отдельный шрифт на каждый размер делает такую
// ошибку невозможной, а кегль задаётся при генерации — вместе с кириллицей и обводкой.
public final class GameFonts
{
    // Пути к шрифту с кириллицей: Windows — основной, остальные — на случай переноса
    // проекта на Linux/macOS.
    private final static String[] FONT_PATHS = {
        "C:\\Windows\\Fonts\\arialbd.ttf",
        "C:\\Windows\\Fonts\\arial.ttf",
        "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf",
        "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf",
        "/System/Library/Fonts/Helvetica.ttc"
    };

    private final static String CYRILLIC =
        "АБВГДЕЁЖЗИЙКЛМНОПРСТУФХЦЧШЩЪЫЬЭЮЯ"
        + "абвгдеёжзийклмнопрстуфхцчшщъыьэюя"
        + "№—–«»•·:;,.!?()[]{}'\"/%$*+=<>\\|~^`@_0123456789"
        // Многоточие отдельно: им UiWidgets обрезает длинные строки, и без этого
        // глифа обрезка выглядит как отсутствующий символ.
        + "…";

    private static BitmapFont banner;     // Заголовки-баннеры поверх поля боя.
    private static BitmapFont title;      // Заголовки секций командной панели.
    private static BitmapFont body;       // Основной текст панели.
    private static BitmapFont small;      // Подписи, значения сенсоров, подсказки.
    private static BitmapFont tag;        // Метки в мире (номер волны) — с обводкой.

    private GameFonts()
    {
    }

    // Крупный баннер события боя («Бой начался», итог партии).
    public static BitmapFont banner()
    {
        if (banner == null)
        {
            banner = generate(52, 4);
        }
        return banner;
    }

    // Заголовок секции панели.
    public static BitmapFont title()
    {
        if (title == null)
        {
            title = generate(26, 0);
        }
        return title;
    }

    // Основной текст панели.
    public static BitmapFont body()
    {
        if (body == null)
        {
            body = generate(20, 0);
        }
        return body;
    }

    // Мелкий текст: значения сенсоров, подсказки клавиш.
    public static BitmapFont small()
    {
        if (small == null)
        {
            small = generate(15, 0);
        }
        return small;
    }

    // Метка в мировых координатах: рисуется поверх спрайта, поэтому нужен контраст
    // с любой подложкой — отсюда чёрная обводка.
    public static BitmapFont tag()
    {
        if (tag == null)
        {
            tag = generate(15, 2);
        }
        return tag;
    }

    // Ширина текста в пикселях (для выравнивания по правому краю и обрезки).
    public static float widthOf(BitmapFont font, String text)
    {
        GlyphLayout layout = new GlyphLayout();
        layout.setText(font, text);
        return layout.width;
    }

    // Высота строки шрифта в пикселях.
    public static float heightOf(BitmapFont font)
    {
        return font.getLineHeight();
    }

    // Генерирует шрифт нужного размера; если системного TTF нет — остаётся
    // дефолтный BitmapFont, масштабированный под тот же кегль.
    private static BitmapFont generate(int size, int borderWidth)
    {
        for (String path : FONT_PATHS)
        {
            try
            {
                FreeTypeFontGenerator generator = new FreeTypeFontGenerator(Gdx.files.absolute(path));
                FreeTypeFontParameter param = new FreeTypeFontParameter();
                param.size = size;
                param.characters = FreeTypeFontGenerator.DEFAULT_CHARS + CYRILLIC;
                if (borderWidth > 0)
                {
                    param.borderWidth = borderWidth;
                    param.borderColor = new Color(0f, 0f, 0f, 0.85f);
                }
                BitmapFont font = generator.generateFont(param);
                generator.dispose();
                return font;
            }
            catch (Exception e)
            {
                // Пробуем следующий путь.
            }
        }

        BitmapFont font = new BitmapFont();
        font.getData().setScale(size / 15f);
        return font;
    }

    // Освобождает созданные шрифты (вызывается при закрытии приложения).
    public static void dispose()
    {
        BitmapFont[] fonts = {banner, title, body, small, tag};
        for (BitmapFont created : fonts)
        {
            if (created != null)
            {
                created.dispose();
            }
        }
        banner = null;
        title = null;
        body = null;
        small = null;
        tag = null;
    }
}
