package ru.gigabyteartur.weights_of_war.ui;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.Texture.TextureFilter;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import java.util.HashMap;

// Палитра и процедурные маски интерфейса.
//
// Карточки, кольца и мягкие блики генерируются пиксельно один раз на размер и
// кешируются: ShapeRenderer не умеет ни скругления, ни сглаживания, а рисовать их
// каждый кадр пиксельными циклами — прямой путь к просадке FPS. Маска тянется
// батчем вместе со спрайтами, то есть стоит столько же, сколько один quad.
public final class UiTheme
{
    // Затемнение светлой кладки панели: по белому кирпичу тёмные плашки читаются
    // как выбитые в камне, а светлый текст на них не спорит с фоном.
    public final static Color SCRIM = new Color(0.07f, 0.06f, 0.09f, 0.45f);

    public final static Color CARD = new Color(0.10f, 0.09f, 0.13f, 0.90f);
    public final static Color CARD_ALT = new Color(0.15f, 0.14f, 0.19f, 0.92f);
    public final static Color CARD_DARK = new Color(0.05f, 0.05f, 0.07f, 0.94f);

    public final static Color EDGE = new Color(0.45f, 0.38f, 0.27f, 0.95f);       // латунная окантовка
    public final static Color EDGE_SOFT = new Color(0.26f, 0.25f, 0.31f, 0.90f);
    public final static Color SHADOW = new Color(0f, 0f, 0f, 0.55f);

    public final static Color TITLE = new Color(0.97f, 0.94f, 0.87f, 1f);         // тёплая слоновая кость
    public final static Color LABEL = new Color(0.62f, 0.61f, 0.70f, 1f);
    public final static Color VALUE = new Color(0.93f, 0.94f, 0.97f, 1f);
    public final static Color ACCENT = new Color(0.86f, 0.68f, 0.33f, 1f);        // латунь
    // Сталь: акцент мастерской инженера. Латунь, зелёный, красный, слоновая кость и янтарь
    // уже заняты остальными спорными нейтральными зданиями на миникарте.
    public final static Color STEEL = new Color(0.42f, 0.70f, 0.84f, 1f);

    public final static Color HP_HIGH = new Color(0.33f, 0.79f, 0.38f, 1f);
    public final static Color HP_MID = new Color(0.96f, 0.74f, 0.22f, 1f);
    public final static Color HP_LOW = new Color(0.88f, 0.25f, 0.23f, 1f);

    public final static Color BTN = new Color(0.17f, 0.16f, 0.21f, 0.94f);
    public final static Color BTN_HOVER = new Color(0.26f, 0.25f, 0.33f, 0.96f);
    public final static Color BTN_PRESS = new Color(0.11f, 0.10f, 0.14f, 0.98f);

    public final static Color MINIMAP_BG = new Color(0.05f, 0.06f, 0.09f, 0.95f);
    public final static Color GRID = new Color(0.60f, 0.68f, 0.82f, 0.10f);
    public final static Color OUTSIDE_VIEW = new Color(0f, 0f, 0f, 0.42f);        // вне видимой области

    // Рабочий цвет для внутренних вычислений (healthColor/withAlpha не аллоцируют).
    private final static Color scratch = new Color();

    private final static HashMap<String, Texture> textures = new HashMap<String, Texture>();

    private static Texture whitePixel;

    private UiTheme()
    {
    }

    // Белый пиксель — базовый примитив для прямоугольников и линий.
    public static Texture pixel()
    {
        if (whitePixel == null)
        {
            Pixmap pixmap = new Pixmap(1, 1, Pixmap.Format.RGBA8888);
            pixmap.drawPixel(0, 0, rgba(255, 255, 255, 255));
            whitePixel = new Texture(pixmap);
            pixmap.dispose();
        }
        return whitePixel;
    }

    // Сплошной прямоугольник.
    public static void rect(SpriteBatch batch, float x, float y, float w, float h, Color color)
    {
        batch.setColor(color);
        batch.draw(pixel(), x, y, w, h);
    }

    // Карточка с фаской: снаружи — цвет рамки, внутри — цвет заполнения.
    public static void card(SpriteBatch batch, float x, float y, float w, float h,
                            Color fill, Color border, int radius, int borderWidth)
    {
        if (w <= 0f || h <= 0f)
        {
            return;
        }
        int r = Math.max(0, Math.min(radius, (int) Math.min(w, h) / 2));

        if (borderWidth > 0 && border != null)
        {
            batch.setColor(border);
            batch.draw(roundedRect((int) w, (int) h, r), x, y, w, h);
        }

        float innerW = Math.max(0f, w - borderWidth * 2f);
        float innerH = Math.max(0f, h - borderWidth * 2f);
        if (innerW > 0f && innerH > 0f)
        {
            int innerRadius = Math.max(0, r - borderWidth);
            batch.setColor(fill);
            batch.draw(roundedRect((int) innerW, (int) innerH, innerRadius),
                    x + borderWidth, y + borderWidth, innerW, innerH);
        }
        batch.setColor(Color.WHITE);
    }

    // Маска скруглённого прямоугольника: белый цвет, альфа = покрытие кромки.
    public static Texture roundedRect(int w, int h, int radius)
    {
        w = Math.max(1, w);
        h = Math.max(1, h);
        int r = Math.max(0, Math.min(radius, Math.min(w, h) / 2));
        String key = "card:" + w + "x" + h + "x" + r;

        Texture cached = textures.get(key);
        if (cached != null)
        {
            return cached;
        }

        Pixmap pixmap = new Pixmap(w, h, Pixmap.Format.RGBA8888);
        clearTransparent(pixmap);
        float halfW = w / 2f;
        float halfH = h / 2f;
        for (int y = 0; y < h; y++)
        {
            for (int x = 0; x < w; x++)
            {
                // Знаковое расстояние до границы скруглённого прямоугольника:
                // sd < 0 внутри, sd > 0 снаружи. Взять его надо именно как SDF,
                // а не как «расстояние до внутренней области минус радиус»: при
                // r = 0 второй вариант даёт нулевое расстояние повсюду, а маска —
                // а маска выходит полупрозрачной.
                float qx = Math.abs(x + 0.5f - halfW) - halfW + r;
                float qy = Math.abs(y + 0.5f - halfH) - halfH + r;
                float ox = Math.max(qx, 0f);
                float oy = Math.max(qy, 0f);
                float sd = (float) Math.sqrt(ox * ox + oy * oy) + Math.min(Math.max(qx, qy), 0f) - r;

                int alpha = coverage(sd);
                if (alpha > 0)
                {
                    pixmap.drawPixel(x, y, rgba(255, 255, 255, alpha));
                }
            }
        }

        return put(key, pixmap, TextureFilter.Nearest);
    }

    // Мягкое светящееся пятно (круг с убывающей альфой) — подсветка меток приказа.
    public static Texture glow(int size)
    {
        size = Math.max(4, size);
        String key = "glow:" + size;
        Texture cached = textures.get(key);
        if (cached != null)
        {
            return cached;
        }

        Pixmap pixmap = new Pixmap(size, size, Pixmap.Format.RGBA8888);
        clearTransparent(pixmap);
        float center = (size - 1) / 2f;
        for (int y = 0; y < size; y++)
        {
            for (int x = 0; x < size; x++)
            {
                float dx = x - center;
                float dy = y - center;
                float d = (float) Math.sqrt(dx * dx + dy * dy) / center;
                if (d >= 1f)
                {
                    continue;
                }
                float falloff = 1f - d;
                int alpha = (int) Math.round(255f * falloff * falloff * falloff);
                if (alpha > 0)
                {
                    pixmap.drawPixel(x, y, rgba(255, 255, 255, alpha));
                }
            }
        }

        return put(key, pixmap, TextureFilter.Linear);
    }

    // Кольцо единичной толщины: рисуется с масштабом, поэтому при разрастании метки
    // приказа штрих тоже тонет — именно то, что нужно для «расходящегося круга».
    public static Texture ring(int size)
    {
        size = Math.max(8, size);
        String key = "ring:" + size;
        Texture cached = textures.get(key);
        if (cached != null)
        {
            return cached;
        }

        Pixmap pixmap = new Pixmap(size, size, Pixmap.Format.RGBA8888);
        clearTransparent(pixmap);
        float center = (size - 1) / 2f;
        float radius = center - 2f;
        float thickness = Math.max(1.5f, size / 24f);
        for (int y = 0; y < size; y++)
        {
            for (int x = 0; x < size; x++)
            {
                float dx = x - center;
                float dy = y - center;
                float sd = Math.abs((float) Math.sqrt(dx * dx + dy * dy) - radius) - thickness / 2f;
                int alpha = coverage(sd);
                if (alpha > 0)
                {
                    pixmap.drawPixel(x, y, rgba(255, 255, 255, alpha));
                }
            }
        }

        return put(key, pixmap, TextureFilter.Linear);
    }

    // Круг с гладкой кромкой (маркер фракции, точка мини-карты).
    public static Texture circle(int size)
    {
        size = Math.max(3, size);
        String key = "circle:" + size;
        Texture cached = textures.get(key);
        if (cached != null)
        {
            return cached;
        }

        Pixmap pixmap = new Pixmap(size, size, Pixmap.Format.RGBA8888);
        clearTransparent(pixmap);
        float center = (size - 1) / 2f;
        for (int y = 0; y < size; y++)
        {
            for (int x = 0; x < size; x++)
            {
                float dx = x - center;
                float dy = y - center;
                float sd = (float) Math.sqrt(dx * dx + dy * dy) - center;
                int alpha = coverage(sd);
                if (alpha > 0)
                {
                    pixmap.drawPixel(x, y, rgba(255, 255, 255, alpha));
                }
            }
        }

        return put(key, pixmap, TextureFilter.Linear);
    }

    // Крестик закрытия окна: две диагональные риски. Маской, а не глифом «×» — в
    // набор шрифта входит только ASCII (DEFAULT_CHARS) плюс кириллица, и без своего
    // знака кнопка остаётся пустым квадратом, в который игрок тыкается вслепую.
    public static Texture closeMark(int size)
    {
        size = Math.max(8, size);
        String key = "close:" + size;
        Texture cached = textures.get(key);
        if (cached != null)
        {
            return cached;
        }

        Pixmap pixmap = new Pixmap(size, size, Pixmap.Format.RGBA8888);
        clearTransparent(pixmap);
        float center = (size - 1) / 2f;
        float arm = center - 1.5f;
        float thickness = Math.max(1.5f, size / 8f);
        for (int y = 0; y < size; y++)
        {
            for (int x = 0; x < size; x++)
            {
                float px = x - center;
                float py = y - center;
                float sd = Math.min(DistanceToSegment(px, py, -arm, -arm, arm, arm),
                        DistanceToSegment(px, py, -arm, arm, arm, -arm)) - thickness / 2f;
                int alpha = coverage(sd);
                if (alpha > 0)
                {
                    pixmap.drawPixel(x, y, rgba(255, 255, 255, alpha));
                }
            }
        }

        return put(key, pixmap, TextureFilter.Linear);
    }

    // Расстояние от точки до отрезка: та же signed-distance схема, что у круга и
    // кольца, поэтому кромка крестика сглажена, а не «лесенкой».
    private static float DistanceToSegment(float x, float y, float ax, float ay, float bx, float by)
    {
        float dx = bx - ax;
        float dy = by - ay;
        float length2 = dx * dx + dy * dy;
        float t = length2 == 0f ? 0f : Math.max(0f, Math.min(1f, ((x - ax) * dx + (y - ay) * dy) / length2));
        float ox = ax + t * dx - x;
        float oy = ay + t * dy - y;
        return (float) Math.sqrt(ox * ox + oy * oy);
    }

    // Горизонтальный градиент «плотный -> прозрачный»: тень у правого края панели.
    public static Texture edgeShadow(int width)
    {
        width = Math.max(2, width);
        String key = "edge:" + width;
        Texture cached = textures.get(key);
        if (cached != null)
        {
            return cached;
        }

        Pixmap pixmap = new Pixmap(width, 1, Pixmap.Format.RGBA8888);
        for (int x = 0; x < width; x++)
        {
            float t = 1f - (float) x / (width - 1);
            pixmap.drawPixel(x, 0, rgba(0, 0, 0, Math.round(255f * t * t)));
        }

        return put(key, pixmap, TextureFilter.Linear);
    }

    // Прозрачность, растущая к центру полосы (для vignette-полос у краёв поля).
    public static void fadeBand(SpriteBatch batch, float x, float y, float w, float h, boolean fromLeft, Color color)
    {
        Texture gradient = edgeShadow(Math.max(2, (int) (fromLeft ? w : h)));
        // Проще повернуть маску, чем генерировать четыре разных градиента:
        // для вертикальной полосы используется тот же профиль по длине.
        batch.setColor(color);
        if (fromLeft)
        {
            batch.draw(gradient, x, y, w, h);
        }
        else
        {
            batch.draw(gradient, x + w, y, -w, h);
        }
        batch.setColor(Color.WHITE);
    }

    // Знаковое расстояние -> альфа кромки 0..255 (одна пиксельная грань).
    private static int coverage(float signedDistance)
    {
        float t = 0.5f - signedDistance;
        if (t <= 0f)
        {
            return 0;
        }
        if (t >= 1f)
        {
            return 255;
        }
        // smoothstep: плавная кромка вместо лестницы.
        t = t * t * (3f - 2f * t);
        return Math.round(255f * t);
    }

    private static int rgba(int r, int g, int b, int a)
    {
        return (r << 24) | (g << 16) | (b << 8) | a;
    }

    // Pixmap этого релиза не имеет clear(): буфер обнуляют записью полностью
    // прозрачного пикселя, иначе маска стартует с неопределённым содержимым.
    private static void clearTransparent(Pixmap pixmap)
    {
        for (int y = 0; y < pixmap.getHeight(); y++)
        {
            for (int x = 0; x < pixmap.getWidth(); x++)
            {
                pixmap.drawPixel(x, y, 0);
            }
        }
    }

    private static Texture put(String key, Pixmap pixmap, TextureFilter filter)
    {
        Texture texture = new Texture(pixmap);
        texture.setFilter(filter, filter);
        pixmap.dispose();
        textures.put(key, texture);
        return texture;
    }

    // Полоса здоровья: цвет заполнения по текущему соотношению (без аллокаций).
    public static Color healthColor(float ratio, Color out)
    {
        float clamped = Math.max(0f, Math.min(1f, ratio));
        if (clamped >= 0.5f)
        {
            // 0.5 -> янтарь, 1.0 -> зелёный.
            out.set(HP_MID);
            return out.lerp(HP_HIGH, (clamped - 0.5f) * 2f);
        }
        // 0.0 -> красный, 0.5 -> янтарь.
        out.set(HP_LOW);
        return out.lerp(HP_MID, clamped * 2f);
    }

    // Тот же цвет с другой прозрачностью (исходный не меняется).
    public static Color withAlpha(Color source, float alpha, Color out)
    {
        return out.set(source.r, source.g, source.b, alpha);
    }

    // Осветление цвета к белому (акцент на значении-максимуме).
    public static Color lighten(Color source, float amount, Color out)
    {
        out.set(source);
        return out.lerp(scratch.set(1f, 1f, 1f, source.a), Math.max(0f, Math.min(1f, amount)));
    }

    // Освобождает сгенерированные маски.
    public static void dispose()
    {
        for (Texture texture : textures.values())
        {
            texture.dispose();
        }
        textures.clear();
        if (whitePixel != null)
        {
            whitePixel.dispose();
            whitePixel = null;
        }
    }
}
