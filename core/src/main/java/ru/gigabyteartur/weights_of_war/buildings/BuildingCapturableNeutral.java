package ru.gigabyteartur.weights_of_war.buildings;

import com.badlogic.gdx.Gdx;
import ru.gigabyteartur.weights_of_war.Fraction;
import ru.gigabyteartur.weights_of_war.GameWorld;

// Нейтральное здание, которое нельзя разрушить: ноль здоровья означает не гибель,
// а переход под контроль фракции, нанёсшей последний удар. Здание остаётся в мире
// с полным здоровьем и получает короткую неуязвимость, чтобы штурмующие не выбили
// его из рук в тот же кадр.
public abstract class BuildingCapturableNeutral extends BattleBuildingCommon
{
    public final static float CAPTURE_PROTECTION_TIME = 30f; // Неуязвимость после захвата, игровых секунд.

    private float protectionTimer = 0f;                      // Остаток неуязвимости, игровые секунды.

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
        // Отсчёт идёт в игровом времени, как доход шахты и таймер башни: при скорости 2
        // неуязвимость длится 15 реальных секунд.
        if (protectionTimer > 0f)
        {
            protectionTimer = Math.max(0f, protectionTimer
                    - Gdx.graphics.getDeltaTime() * world.getGameSpeed());
        }
    }

    // Захват: здание переходит к фракции атакующего и встаёт с полным здоровьем.
    // Возвращает false, если захватчику не принадлежит сторона (фракции нет) —
    // тогда здание остаётся нейтральным и разрушение не происходит.
    public boolean Capture(Fraction captor)
    {
        if (captor == null || captor == GameWorld.NEUTRAL_FRACTION)
        {
            return false;
        }
        setFraction(captor);
        setHealth(getMaxHealth());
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
}
