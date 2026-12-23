package ru.gigabyteartur.weights_of_war.ui;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;

// Кратковременные метки в мировых координатах: подтверждение приказа, вспышка
// лечения, короткое кольцо удара.
//
// Игрок кликает по полю, а без отклика не понимает, дошёл ли приказ до юнита:
// юнит может стоять в очереди команд или упереться в затор. Метка появляется
// мгновенно в точке клика и живёт меньше секунды.
public final class Effects
{
    private final static int CAPACITY = 64;                                   // Максимум живых меток; сверх — самые старые.
    private final static float MOVE_LIFE = 0.85f;                             // Время жизни метки приказа, сек.
    private final static float MOVE_RADIUS = 10f;                             // Стартовый радиус кольца приказа, единиц.
    private final static float MOVE_GROWTH = 90f;                             // Скорость расхождения кольца приказа, единиц/сек.
    private final static float HEAL_LIFE = 0.7f;                              // Время жизни вспышки лечения, сек.
    private final static float HEAL_RADIUS = 6f;                              // Стартовый радиус вспышки лечения, единиц.
    private final static float HEAL_GROWTH = 22f;                             // Расхождение вспышки лечения: мягкое, почти стоящее.
    private final static float HIT_LIFE = 0.32f;                              // Время жизни кольца удара, сек.
    private final static float HIT_RADIUS = 9f;                               // Стартовый радиус кольца удара, единиц.
    private final static float HIT_GROWTH = 40f;                              // Расхождение кольца удара.
    private final static float BLAST_LIFE = 0.55f;                            // Время жизни кольца взрыва, сек.
    // Кольцо стартует с половины радиуса поражения и к концу жизни доходит ровно до него:
    // край кольца = граница урона, а не произвольная «красивая» окружность.
    private final static float BLAST_START = 0.55f;                           // Доля радиуса на старте кольца.

    private final static Color HEAL_COLOR = new Color(0.45f, 0.92f, 0.55f, 1f);
    private final static Color BLAST_COLOR = new Color(1f, 0.55f, 0.22f, 1f);

    private final static float[] xs = new float[CAPACITY];
    private final static float[] ys = new float[CAPACITY];
    private final static float[] ages = new float[CAPACITY];
    private final static float[] lives = new float[CAPACITY];
    private final static float[] radii = new float[CAPACITY];
    private final static float[] growths = new float[CAPACITY];
    private final static Color[] tints = new Color[CAPACITY];
    private final static Color fadeColor = new Color();                       // Переиспользуемый цвет затухания.

    private static int count = 0;
    private static int cursor = 0;

    private Effects()
    {
    }

    // Кольцо похода: то же подтверждение, что даёт классическая RTS на точку приказа.
    public static void spawnMove(float worldX, float worldY)
    {
        add(worldX, worldY, MOVE_LIFE, MOVE_RADIUS, MOVE_GROWTH, UiTheme.ACCENT);
    }

    // Мягкая зелёная вспышка над лечимым юнитом.
    public static void spawnHeal(float worldX, float worldY)
    {
        add(worldX, worldY, HEAL_LIFE, HEAL_RADIUS, HEAL_GROWTH, HEAL_COLOR);
    }

    // Красное кольцо удара — короткое и узкое: полоска здоровья уже показывает урон,
    // здесь нужно только «попадание прямо сейчас», а не пятно на половину отряда.
    public static void spawnHit(float worldX, float worldY)
    {
        add(worldX, worldY, HIT_LIFE, HIT_RADIUS, HIT_GROWTH, UiTheme.HP_LOW);
    }

    // Взрыв снаряда: оранжевое кольцо вокруг точки попадания. radius — настоящий радиус
    // поражения, чтобы игрок видел границу урона, а не декоративное пятно: куда лег залп
    // и кого он задел вместе со своими, иначе урон по площади происходит незамеченным.
    public static void spawnBlast(float worldX, float worldY, float radius)
    {
        add(worldX, worldY, BLAST_LIFE, radius * BLAST_START,
                radius * (1f - BLAST_START) / BLAST_LIFE, BLAST_COLOR);
    }

    private static void add(float wx, float wy, float seconds, float startRadius, float growth, Color tint)
    {
        // Кольцевой курсор: при переполнении затирается самая старая слот-позиция,
        // а не случайная — иначе пропали бы только что поставленные метки.
        int slot = count < CAPACITY ? count : cursor;
        cursor = (cursor + 1) % CAPACITY;
        if (count < CAPACITY)
        {
            count++;
        }

        xs[slot] = wx;
        ys[slot] = wy;
        ages[slot] = 0f;
        lives[slot] = seconds;
        radii[slot] = startRadius;
        growths[slot] = growth;
        tints[slot] = tint;
    }

    // Продвигает анимацию; вызывается раз в кадр до отрисовки мира.
    public static void update(float delta)
    {
        for (int i = 0; i < count; i++)
        {
            ages[i] += delta;
            radii[i] += growths[i] * delta;

            if (ages[i] >= lives[i])
            {
                // Удаление swap-with-last: меток мало, порядок отрисовки не важен.
                count--;
                xs[i] = xs[count];
                ys[i] = ys[count];
                ages[i] = ages[count];
                lives[i] = lives[count];
                radii[i] = radii[count];
                growths[i] = growths[count];
                tints[i] = tints[count];
                i--;
            }
        }
    }

    // Рисует метки в мировом батче (проекция камеры мира уже установлена).
    public static void draw(SpriteBatch batch)
    {
        for (int i = 0; i < count; i++)
        {
            float t = lives[i] > 0f ? Math.min(1f, ages[i] / lives[i]) : 1f;
            float fade = 1f - t;
            float size = radii[i] * 2f;

            batch.setColor(UiTheme.withAlpha(tints[i], 0.75f * fade * fade, fadeColor));
            batch.draw(UiTheme.ring(48), xs[i] - size / 2f, ys[i] - size / 2f, size, size);

            // Ядро вспышки держится первую треть жизни: кольцо уже расходится,
            // а точка приказа ещё читается.
            if (t < 0.4f)
            {
                float core = radii[i] * 0.7f;
                batch.setColor(UiTheme.withAlpha(tints[i], 0.5f * (1f - t / 0.4f), fadeColor));
                batch.draw(UiTheme.glow(32), xs[i] - core / 2f, ys[i] - core / 2f, core, core);
            }
        }
        batch.setColor(Color.WHITE);
    }

    // Сбрасывает метки: новая партия не должна начинаться со старых колец.
    public static void clear()
    {
        count = 0;
        cursor = 0;
    }
}
