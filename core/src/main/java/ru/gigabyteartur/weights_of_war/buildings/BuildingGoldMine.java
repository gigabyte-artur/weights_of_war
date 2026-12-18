package ru.gigabyteartur.weights_of_war.buildings;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import ru.gigabyteartur.weights_of_war.Fraction;
import ru.gigabyteartur.weights_of_war.GameWorld;
import ru.gigabyteartur.weights_of_war.TextureCache;

// Золотая шахта: неразрушаемое нейтральное здание (правила захвата — в базовом классе).
// Владелец получает GOLD_PER_SECOND золота в игровую секунду на своё ядро.
public class BuildingGoldMine extends BuildingCapturableNeutral
{
    public final static int DEFAULT_WIDTH = 80;          // Ширина шахты.
    public final static int DEFAULT_HEIGHT = 80;         // Высота шахты.
    public final static int DEFAULT_MAX_HEALTH = 500;    // Прочность шахты: её нельзя снизить навсегда.
    public final static int GOLD_PER_SECOND = 8;         // Золото владельцу в игровую секунду.

    private float goldRemainder = 0f;                    // Накопленная дробная часть начислений.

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
        super.Update(world);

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

    // Захват сбрасывает накопленный дробный остаток: меньше единицы золота, и новому
    // хозяину он достался бы без его труда.
    @Override
    public boolean Capture(Fraction captor)
    {
        if (!super.Capture(captor))
        {
            return false;
        }
        goldRemainder = 0f;
        return true;
    }

    // Накопленный дробный остаток золота — для тестов скорости начисления.
    public float getGoldRemainder()
    {
        return goldRemainder;
    }

    // Отладка: у шахты нет радиуса действия — её «цель» то же ядро, что получает доход
    // (CreditGoldToCore). Пунктир показывает, куда золото течёт прямо сейчас, и пропадает,
    // если ядро владельца разрушено: начислений в этот момент нет.
    @Override
    public void DrawDebugOverlay(SpriteBatch batch, GameWorld world)
    {
        DrawDottedLineTo(batch, IsOwned() ? world.FindOwnCore(this) : null, Color.GOLD);
    }

    // Установка размеров и здоровья по умолчанию.
    private void SetDefaultSize()
    {
        setWidthHeight(DEFAULT_WIDTH, DEFAULT_HEIGHT);
        setMaxHealth(DEFAULT_MAX_HEALTH);
        setInitialHealth(DEFAULT_MAX_HEALTH);
    }
}
