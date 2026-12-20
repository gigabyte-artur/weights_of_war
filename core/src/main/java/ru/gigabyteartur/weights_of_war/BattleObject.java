package ru.gigabyteartur.weights_of_war;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import ru.gigabyteartur.weights_of_war.ui.Effects;
import ru.gigabyteartur.weights_of_war.ui.UiTheme;
import ru.gigabyteartur.weights_of_war.ui.UiWidgets;

// Базовый класс для боевых объектов (юнитов и зданий).
public abstract class BattleObject extends PlacedObject
{
    private final static float FLASH_LIFE = 0.3f;         // Время жизни вспышки урона/лечения, сек.
    private final static int FLASH_MIN_DELTA = 3;         // Минимум изменения здоровья, показываемого вспышкой.

    private int health = 100;                             // здоровье объекта.
    private int maxHealth = 100;                          // максимальное здоровье объекта.
    private int armor = 0;                                // броня объекта.
    private int sightRange = 0;                           // радиус обзора объекта.
    private Fraction fraction;                            // фракция объекта.
    private boolean selected = false;                     // Флаг выделения объекта.
    private float flash = 0f;                             // Остаток вспышки события (см. setHealth).
    private boolean flashIsHeal;                          // True — лечение, false — урон.
    private boolean pendingEvent = false;                 // Событие ещё не показано в мире (см. DrawSprite).
    private Fraction lastAttackerFraction;                // Чей это был удар (см. RecordAttacker).
    private String lastAttackerClass;                     // Класс атакующего — «Лучник», «Баллиста».

    // Переиспользуемые цвета: отрисовка идёт по сотням объектов за кадр, и каждый
    // new Color() в цикле — это мусор, который плодит паузы сборки.
    private final static Color tmpColor = new Color();
    private final static Color tmpFill = new Color();
    private final static Color tmpTint = new Color();
    private final static Color WHITE = new Color(1f, 1f, 1f, 1f);
    // Заливка круга обзора: белый на 5%, чтобы зона не затеняла спрайты под ней.
    private final static Color VISIBILITY_FILL = new Color(1f, 1f, 1f, 0.05f);

    public BattleObject()
    {
        super();
    }

    public BattleObject(int x, int y)
    {
        super(x, y);
    }

    public int getHealth()
    {
        return health;
    }

    // Меняет здоровье и запоминает событие: полоска здоровья обновляется почти
    // незаметно, а короткая вспышка спрайта показывает удар или лечение сразу.
    // Медленная регенерация (1 HP/сек) вспышкой не оплачивается — иначе весь отряд
    // пульсирует зелёным, и настоящее попадание теряется среди шума.
    public void setHealth(int health)
    {
        int delta = health - this.health;
        if (delta != 0 && Math.abs(delta) >= FLASH_MIN_DELTA)
        {
            flash = FLASH_LIFE;
            flashIsHeal = delta > 0;
            pendingEvent = true;
        }
        this.health = health;
    }

    // Здоровье, заданное конструктором: это не боевое событие, ни вспышки, ни метки.
    public void setInitialHealth(int health)
    {
        this.health = health;
    }

    // Запоминает, кто нанёс удар. Летопись читает эту отметку в том же тике, где
    // объект умер: скан видит только итог здоровья и сам по себе не знает виновника.
    public void RecordAttacker(Fraction attackerFraction, String attackerClass)
    {
        lastAttackerFraction = attackerFraction;
        lastAttackerClass = attackerClass;
    }

    public Fraction GetLastAttackerFraction()
    {
        return lastAttackerFraction;
    }

    public String GetLastAttackerClass()
    {
        return lastAttackerClass;
    }

    public int getMaxHealth()
    {
        return maxHealth;
    }

    public void setMaxHealth(int maxHealth)
    {
        this.maxHealth = maxHealth;
    }

    public int getArmor()
    {
        return armor;
    }

    public void setArmor(int armor)
    {
        this.armor = armor;
    }

    public int getSightRange()
    {
        return sightRange;
    }

    public void setSightRange(int sightRange)
    {
        this.sightRange = sightRange;
    }

    public Fraction getFraction()
    {
        return fraction;
    }

    public void setFraction(Fraction fraction)
    {
        this.fraction = fraction;
    }

    // Возвращает, выделен ли объект.
    public boolean isSelected()
    {
        return selected;
    }

    // Устанавливает флаг выделения объекта.
    public void setSelected(boolean selected)
    {
        this.selected = selected;
    }

    // Объект считается мёртвым, если здоровье меньше или равно 0.
    @Override
    public boolean IsDead()
    {
        return health <= 0;
    }

    // Определяет, является ли другой объект врагом. Отношение задаёт команда (Team):
    // фракции одной команды — союзники, без команды каждая сама за себя.
    public boolean IsEnemy(BattleObject object)
    {
        return Team.AreEnemies(fraction, object.fraction);
    }

    // Союзник — объект той же команды (или та же фракция, если команды нет).
    public boolean IsAlly(BattleObject object)
    {
        return !IsEnemy(object);
    }

    // Возвращает евклидово расстояние до другого боевого объекта.
    public float GetDistance(BattleObject object)
    {
        int dx = object.getX() - getX();
        int dy = object.getY() - getY();
        return (float) Math.sqrt(dx * dx + dy * dy);
    }

    // Возвращает кандидата как BattleObject, если это живой боевой объект (не сам this),
    // находящийся в пределах области видимости по осям (radius); иначе возвращает null.
    public BattleObject FindSightCandidate(PlacedObject unit, int radius)
    {
        if (unit == this || !(unit instanceof BattleObject) || unit.IsDead())
        {
            return null;
        }
        BattleObject candidate = (BattleObject) unit;
        if (Math.abs(getX() - candidate.getX()) > radius ||
            Math.abs(getY() - candidate.getY()) > radius)
        {
            return null;
        }
        return candidate;
    }

    // Возвращает квадрат евклидова расстояния до другого объекта (без извлечения корня,
    // для дешёвого сравнения расстояний).
    public float GetDistanceSquared(PlacedObject object)
    {
        float dx = object.getX() - getX();
        float dy = object.getY() - getY();
        return dx * dx + dy * dy;
    }

    // Возвращает текстуру для отрисовки. Подклассы могут выбирать вариант по режиму отладки.
    protected Texture getDrawTexture()
    {
        return mainTexture;
    }

    // Белая текстура круга для отладочных радиусов (общая, создаётся лениво).
    private static Texture radiusCircle;

    private static Texture getRadiusCircle()
    {
        if (radiusCircle == null)
        {
            int size = 64;
            Pixmap pixmap = new Pixmap(size, size, Pixmap.Format.RGBA8888);
            pixmap.setColor(Color.WHITE);
            pixmap.fillCircle(size / 2, size / 2, size / 2);
            radiusCircle = new Texture(pixmap);
            pixmap.dispose();
        }
        return radiusCircle;
    }

    // Отрисовка полупрозрачного круга заданного радиуса вокруг центра объекта.
    // Прозрачность берётся из цвета: круг обзора юнита почти незаметен, зона здания
    // читается цветной заливкой.
    protected void DrawRadiusCircle(SpriteBatch batch, int radius, Color color)
    {
        if (radius <= 0)
        {
            return;
        }

        float centerX = getX() + getWidth() / 2f;
        float centerY = getY() + getHeight() / 2f;
        float diameter = radius * 2f;

        batch.setColor(color);
        batch.draw(getRadiusCircle(), centerX - radius, centerY - radius, diameter, diameter);
        batch.setColor(WHITE);
    }

    // Круг обзора объекта в отладке: у объекта без обзора (sightRange 0) не рисуется ничего.
    public void DrawVisibilityCircle(SpriteBatch batch)
    {
        DrawRadiusCircle(batch, getSightRange(), VISIBILITY_FILL);
    }

    // Рисует пунктирную линию от центра объекта к центру цели заданным цветом.
    protected void DrawDottedLineTo(SpriteBatch batch, BattleObject target, Color color)
    {
        if (target == null || target.IsDead())
        {
            return;
        }

        float x1 = getX() + getWidth() / 2f;
        float y1 = getY() + getHeight() / 2f;
        float x2 = target.getX() + target.getWidth() / 2f;
        float y2 = target.getY() + target.getHeight() / 2f;

        float dx = x2 - x1;
        float dy = y2 - y1;
        float distance = (float) Math.sqrt(dx * dx + dy * dy);
        if (distance <= 0f)
        {
            return;
        }

        float dashLength = 8f;
        float gapLength = 6f;
        float thickness = 3f;

        float ux = dx / distance;
        float uy = dy / distance;
        float rotation = (float) Math.toDegrees(Math.atan2(dy, dx));

        batch.setColor(color);

        float t = 0f;
        while (t < distance)
        {
            float segment = Math.min(dashLength, distance - t);
            float cx = x1 + ux * (t + segment / 2f);
            float cy = y1 + uy * (t + segment / 2f);

            batch.draw(getWhitePixel(), cx, cy - thickness / 2f, 0f, thickness / 2f, segment, thickness, 1f, 1f, rotation, 0, 0, 1, 1, false, false);

            t += segment + gapLength;
        }

        batch.setColor(WHITE);
    }

    // Отрисовка боевого объекта.
    @Override
    public void Show(SpriteBatch batch)
    {
        DrawSprite(batch);
        DrawFactionCircle(batch);
        DrawHealthBar(batch);
        if (selected)
        {
            DrawSelectionFrame(batch);
        }
    }

    // Спрайт объекта с подсветкой последнего события. Вспышка гаснет за треть секунды,
    // поэтому удар виден даже тогда, когда полоска здоровья почти не сдвинулась.
    //
    // Затухание считается здесь, а не в Update: Show вызывается ровно раз за кадр,
    // а Update у зданий и юнитов идёт игровой логикой и может не вызываться вовсе.
    private void DrawSprite(SpriteBatch batch)
    {
        // Метка события в мире ставится здесь, а не в setHealth: интерфейс остаётся
        // наблюдателем, и headless-прогон не трогает пул текстур.
        if (pendingEvent)
        {
            pendingEvent = false;
            float centerX = getX() + getWidth() / 2f;
            float centerY = getY() + getHeight() / 2f;
            if (flashIsHeal)
            {
                Effects.spawnHeal(centerX, centerY);
            }
            else
            {
                Effects.spawnHit(centerX, centerY);
            }
        }

        if (flash > 0f)
        {
            flash = Math.max(0f, flash - Gdx.graphics.getDeltaTime());
        }

        if (flash > 0f)
        {
            batch.setColor(eventTint(tmpTint, flash / FLASH_LIFE));
        }
        else
        {
            batch.setColor(WHITE);
        }
        batch.draw(getDrawTexture(), getX(), getY(), getWidth(), getHeight());
        batch.setColor(WHITE);
    }

    // Цвет тонировки спрайта: strength = 1 даёт чистый цвет события, 0 — белый.
    private Color eventTint(Color out, float strength)
    {
        if (flashIsHeal)
        {
            out.set(0.6f, 1f, 0.66f, 1f);
        }
        else
        {
            out.set(1f, 0.45f, 0.4f, 1f);
        }
        return out.lerp(WHITE, 1f - Math.max(0f, Math.min(1f, strength)));
    }

    // Отрисовка угловых скобок вокруг выделенного объекта.
    //
    // Сплошная рамка резала силуэт и сливалась с полоской здоровья, поэтому остаются
    // только четыре угла: объект виден целиком, а выделение читается мгновенно.
    // Цвет — фракционный, по нему видно и «кто это», и «что выбрано» одним взглядом.
    protected void DrawSelectionFrame(SpriteBatch batch)
    {
        float inset = -3f;
        float x = getX() + inset;
        float y = getY() + inset;
        float w = getWidth() - inset * 2f;
        float h = getHeight() - inset * 2f;
        float thickness = 2f;
        float corner = Math.max(4f, Math.min(w, h) * 0.32f);
        Color color = getFraction() != null ? getFraction().getColor() : UiTheme.ACCENT;
        Color shadow = UiTheme.withAlpha(UiTheme.SHADOW, 0.9f, tmpColor);

        drawCorner(batch, x, y, corner, corner, thickness, color, shadow);
        drawCorner(batch, x + w, y, -corner, corner, thickness, color, shadow);
        drawCorner(batch, x, y + h, corner, -corner, thickness, color, shadow);
        drawCorner(batch, x + w, y + h, -corner, -corner, thickness, color, shadow);
    }

    // Угол из двух плеч: сначала тёмная подложка (на светлой траве чистый цвет
    // теряется), поверх — цветная линия той же формы.
    private void drawCorner(SpriteBatch batch, float cx, float cy, float armX, float armY,
                            float thickness, Color color, Color shadow)
    {
        float sx = armX < 0 ? -1f : 1f;
        float sy = armY < 0 ? -1f : 1f;

        drawArms(batch, cx - sx, cy - sy, armX + sx, armY + sy, thickness + 2f, shadow);
        drawArms(batch, cx, cy, armX, armY, thickness, color);
    }

    // Два плеча угла. Знаки armX/armY задают, в какую сторону от угла (cx, cy)
    // они идут, поэтому один метод рисует все четыре угла рамки.
    private void drawArms(SpriteBatch batch, float cx, float cy, float armX, float armY,
                          float thickness, Color color)
    {
        float lenX = Math.abs(armX);
        float lenY = Math.abs(armY);
        float horizontalX = armX < 0 ? cx - lenX : cx;
        float horizontalY = armY < 0 ? cy - thickness : cy;
        float verticalX = armX < 0 ? cx - thickness : cx;
        float verticalY = armY < 0 ? cy - lenY : cy;

        UiTheme.rect(batch, horizontalX, horizontalY, lenX, thickness, color);
        UiTheme.rect(batch, verticalX, verticalY, thickness, lenY, color);
    }

    // Отрисовка полоски здоровья под объектом.
    protected void DrawHealthBar(SpriteBatch batch)
    {
        float barWidth = getWidth();
        float barHeight = 4f;
        float barX = getX();
        float barY = getY() - barHeight - 3f;

        float healthRatio = (getMaxHealth() > 0) ? (float) getHealth() / getMaxHealth() : 0f;
        healthRatio = Math.max(0f, Math.min(1f, healthRatio));
        Color fill = UiTheme.healthColor(healthRatio, tmpFill);
        float filled = barWidth * healthRatio;

        // Тёмная подложка на пиксель шире заполнения: полоса собирается в plaque,
        // а не висит цветной риской над травой.
        UiTheme.rect(batch, barX - 1f, barY - 1f, barWidth + 2f, barHeight + 2f,
                UiTheme.withAlpha(UiTheme.CARD_DARK, 0.9f, tmpColor));
        UiTheme.rect(batch, barX, barY, filled, barHeight, fill);
        if (filled > 1f)
        {
            UiTheme.rect(batch, barX, barY + barHeight - 1f, filled, 1f, UiTheme.lighten(fill, 0.4f, tmpColor));
        }
        batch.setColor(WHITE);
    }

    // Отрисовка значка цвета фракции в левом верхнем углу объекта.
    protected void DrawFactionCircle(SpriteBatch batch)
    {
        if (getFraction() == null)
        {
            return;
        }

        float circleSize = 7f;
        float circleX = getX() + circleSize / 2f;
        float circleY = getY() + getHeight() - circleSize / 2f;

        UiWidgets.factionDot(batch, circleX, circleY, circleSize, getFraction().getColor());
    }

    // Белая текстура 1x1 для отрисовки прямоугольников (общая со всем интерфейсом).
    protected static Texture getWhitePixel()
    {
        return UiTheme.pixel();
    }
}
