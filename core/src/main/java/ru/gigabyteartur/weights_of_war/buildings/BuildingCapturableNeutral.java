package ru.gigabyteartur.weights_of_war.buildings;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import ru.gigabyteartur.weights_of_war.Fraction;
import ru.gigabyteartur.weights_of_war.GameWorld;
import ru.gigabyteartur.weights_of_war.ui.UiTheme;

// Нейтральное здание, которое нельзя разрушить: ноль здоровья означает не гибель,
// а переход под контроль фракции, нанёсшей последний удар. Здание остаётся в мире
// с полным здоровьем и получает короткую неуязвимость, чтобы штурмующие не выбили
// его из рук в тот же кадр.
public abstract class BuildingCapturableNeutral extends BattleBuildingCommon
{
    public final static float CAPTURE_PROTECTION_TIME = 30f; // Неуязвимость после захвата, игровых секунд.
    // Обзор нового владельца, px. Один на все захватываемые здания: награда за штурм не
    // должна требовать баланса шести отдельных чисел. Между юнитовым 150 и башенным 300.
    public final static int CAPTURED_SIGHT_RANGE = 250;
    // Заливка круга радиуса слабее юнитовой: зданий на карте мало, и их зоны должны
    // читаться сразу, но не спорить со спрайтами и полосками здоровья.
    private final static float RADIUS_FILL_ALPHA = 0.12f;

    private float protectionTimer = 0f;                      // Остаток неуязвимости, игровые секунды.

    // Scratch-цвет заливки: отрисовка идёт каждый кадр, new Color() в цикле — мусор.
    private final static Color radiusFill = new Color();

    public BuildingCapturableNeutral()
    {
        super();
    }

    public BuildingCapturableNeutral(int x, int y)
    {
        super(x, y);
    }

    @Override
    public void Update(GameWorld world)
    {
        // Ремонт здания мастерами фракции — в базовом классе здания.
        super.Update(world);

        // Отсчёт идёт в игровом времени, как доход шахты и таймер башни: при скорости 2
        // неуязвимость длится 15 реальных секунд.
        if (protectionTimer > 0f)
        {
            protectionTimer = Math.max(0f, protectionTimer
                    - Gdx.graphics.getDeltaTime() * world.getGameSpeed());
        }
    }

    // Захват: здание переходит к фракции атакующего, встаёт с полным здоровьем и даёт
    // владельцу обзор своей окрестности. Возвращает false, если захватчику не принадлежит
    // сторона (фракции нет) — тогда здание остаётся нейтральным и разрушение не происходит.
    public boolean Capture(Fraction captor)
    {
        if (captor == null || captor == GameWorld.NEUTRAL_FRACTION)
        {
            return false;
        }
        setFraction(captor);
        setHealth(getMaxHealth());
        // Обзор включается здесь, а не в конструкторе: нейтральное здание носит
        // NEUTRAL_FRACTION — ту же фракцию, что лагеря варваров, — и зрение досталось бы
        // стороне, у которой на карте нет ни одного юнита. При перехвате радиус тот же,
        // а прежний хозяин слепнет сам: здание уходит из его сетки видимости вместе с
        // фракцией (FogOfWar.FindAllyObjects).
        setSightRange(CAPTURED_SIGHT_RANGE);
        // Новый владелец получает отсрочку: здание неуязвимо, пока штурмующие
        // не дождутся конца защиты.
        protectionTimer = CAPTURE_PROTECTION_TIME;
        return true;
    }

    // Здание защищено от урона после захвата: удары проходят мимо до конца таймера.
    public boolean IsCaptureProtected()
    {
        return protectionTimer > 0f;
    }

    // Остаток неуязвимости в игровых секундах — командная панель показывает stopwatch,
    // а не только факт защиты, иначе «защищено» висит без ответа «сколько ещё».
    public float getProtectionTimer()
    {
        return protectionTimer;
    }

    // Принадлежит ли здание реальной фракции (не нейтральной).
    public boolean IsOwned()
    {
        Fraction owner = getFraction();
        return owner != null && owner != GameWorld.NEUTRAL_FRACTION;
    }

    // Отладочные данные здания на карте: зона действия и активная цель. Рисуют только те
    // здания, у которых есть на что влиять; у шахты это канал золота, у колодца и баллисты
    // — радиус. По умолчанию пусто, чтобы новое нейтральное здание не обязали что-то показывать.
    public void DrawDebugOverlay(SpriteBatch batch, GameWorld world)
    {
    }

    // Круг зоны действия в цвет действия: та же логика, что у юнитового круга обзора,
    // только цвет говорит о назначении радиуса, а не о видимости.
    protected void DrawDebugRadius(SpriteBatch batch, int radius, Color color)
    {
        DrawRadiusCircle(batch, radius, UiTheme.withAlpha(color, RADIUS_FILL_ALPHA, radiusFill));
    }
}
