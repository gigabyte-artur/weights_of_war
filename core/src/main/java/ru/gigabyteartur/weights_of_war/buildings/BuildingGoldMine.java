package ru.gigabyteartur.weights_of_war.buildings;

import com.badlogic.gdx.Gdx;
import ru.gigabyteartur.weights_of_war.Fraction;
import ru.gigabyteartur.weights_of_war.GameWorld;
import ru.gigabyteartur.weights_of_war.TextureCache;

// Золотая шахта: неразрушаемое здание. Нуль здоровья означает не гибель, а переход
// под контроль фракции, нанёсшей последний удар, — здание остаётся в мире с полным
// здоровьем. Владелец получает GOLD_PER_SECOND золота в игровую секунду на своё ядро.
public class BuildingGoldMine extends BattleBuildingCommon
{
    public final static int DEFAULT_WIDTH = 80;          // Ширина шахты.
    public final static int DEFAULT_HEIGHT = 80;         // Высота шахты.
    public final static int DEFAULT_MAX_HEALTH = 500;    // Прочность шахты: её нельзя снизить навсегда.
    public final static int GOLD_PER_SECOND = 8;         // Золото владельцу в игровую секунду.
    public final static float CAPTURE_PROTECTION_TIME = 30f; // Неуязвимость после захвата, игровых секунд.

    private float goldRemainder = 0f;                    // Накопленная дробная часть начислений.
    private float protectionTimer = 0f;                  // Остаток неуязвимости после захвата, игровые секунды.

    public BuildingGoldMine()
    {
        super();
        SetDefaultSize();
    }

    public BuildingGoldMine(int x, int y)
    {
        super(x, y);
        SetDefaultSize();
    }

    @Override
    public void SetMainTexture()
    {
        mainTexture = TextureCache.GetTexture("goldmine.png");
    }

    @Override
    public String GetClassName()
    {
        return "Золотая шахта";
    }

    @Override
    public void Update(GameWorld world)
    {
        // Отсчёт защиты идёт в игровом времени, как доход и таймеры башни:
        // при скорости 2 неуязвимость длится 15 реальных секунд.
        if (protectionTimer > 0f)
        {
            protectionTimer = Math.max(0f, protectionTimer
                    - Gdx.graphics.getDeltaTime() * world.getGameSpeed());
        }

        // Нейтральная шахта золота не приносит: владельцем считается только реальная фракция.
        if (!IsOwned())
        {
            return;
        }

        // Считается игровая секунда, а не реальная — как в производстве волн ядра:
        // при скорости 2 доход течёт вдвое быстрее. Дробный остаток копится, иначе
        // GOLD_PER_SECOND начислялся бы по разу на каждый кадр.
        goldRemainder += GOLD_PER_SECOND * Gdx.graphics.getDeltaTime() * world.getGameSpeed();
        int whole = (int) goldRemainder;
        if (whole <= 0)
        {
            return;
        }
        goldRemainder -= whole;
        world.CreditGoldToCore(getFraction(), whole);
    }

    // Захват: шахта переходит к фракции атакующего и встаёт с полным здоровьем.
    // Возвращает false, если захватчику не принадлежит сторона (фракции нет) —
    // тогда здание остаётся нейтральным и разрушение не происходит.
    public boolean Capture(Fraction captor)
    {
        if (captor == null || captor == GameWorld.NEUTRAL_FRACTION)
        {
            return false;
        }
        setFraction(captor);
        // Остаток прежнего владельцу не переходит: это меньше единицы золота, и новому
        // хозяину он достался бы без его труда.
        goldRemainder = 0f;
        setHealth(getMaxHealth());
        // Новый владелец получает отсрочку: шахта неуязвима, пока штурмующие
        // не дождутся конца защиты.
        protectionTimer = CAPTURE_PROTECTION_TIME;
        return true;
    }

    // Шахта защищена от урона после захвата: удары проходят мимо до конца таймера.
    public boolean IsCaptureProtected()
    {
        return protectionTimer > 0f;
    }

    // Принадлежит ли шахта реальной фракции (не нейтральной).
    public boolean IsOwned()
    {
        Fraction owner = getFraction();
        return owner != null && owner != GameWorld.NEUTRAL_FRACTION;
    }

    // Накопленный дробный остаток золота — для тестов скорости начисления.
    public float getGoldRemainder()
    {
        return goldRemainder;
    }

    // Установка размеров и здоровья по умолчанию.
    private void SetDefaultSize()
    {
        setWidthHeight(DEFAULT_WIDTH, DEFAULT_HEIGHT);
        setMaxHealth(DEFAULT_MAX_HEALTH);
        setInitialHealth(DEFAULT_MAX_HEALTH);
    }
}
