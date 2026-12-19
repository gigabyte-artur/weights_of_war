package ru.gigabyteartur.weights_of_war.buildings;

import com.badlogic.gdx.Gdx;
import ru.gigabyteartur.weights_of_war.GameWorld;
import ru.gigabyteartur.weights_of_war.TextureCache;

// Нейтральный лагерь варваров: пассивное здание, которое никто не защищает и которое
// ничего не производит. Пока оно стоит, мир считает его угрозой: если лагерь прожил
// CAMP_TRANSFORM_TIME игровых секунд и не был разрушен, мир превращает его в ядро
// фракции варваров (см. GameWorld.TransformCampToCore). Разрушенный лагерь в ядро
// не превращается — отсчёт идёт только по живым лагерям.
public class BuildingBarbarianCamp extends BattleBuildingCommon
{
    public final static int DEFAULT_WIDTH = 80;          // Ширина лагеря.
    public final static int DEFAULT_HEIGHT = 80;         // Высота лагеря.
    public final static int DEFAULT_MAX_HEALTH = 400;    // Прочность лагеря.
    public final static float CAMP_TRANSFORM_TIME = 180f; // Игровых секунд до превращения в ядро (3 минуты).

    private float transformTimer = 0f;                   // Отсчёт до превращения, игровые секунды.

    public BuildingBarbarianCamp()
    {
        super();
        SetDefaultSize();
    }

    public BuildingBarbarianCamp(int x, int y)
    {
        super(x, y);
        SetDefaultSize();
    }

    @Override
    public void SetMainTexture()
    {
        mainTexture = TextureCache.GetTexture("barbarian_camp.png");
    }

    @Override
    public String GetClassName()
    {
        return "Лагерь варваров";
    }

    @Override
    public void Update(GameWorld world)
    {
        // Реген прочности от мастерских инженера — в базовом классе здания. У варварской
        // фракции мастерских нет, поэтому для лагеря счётчик даёт ноль.
        super.Update(world);

        if (IsDead())
        {
            return;
        }
        // Отсчёт идёт в игровом времени, как у башни и шахты: при скорости 2
        // три игровые минуты длятся полторы реальные.
        transformTimer += Gdx.graphics.getDeltaTime() * world.getGameSpeed();
    }

    // Лагерь пережил CAMP_TRANSFORM_TIME и готов стать ядром.
    public boolean IsTransformReady()
    {
        return !IsDead() && transformTimer >= CAMP_TRANSFORM_TIME;
    }

    // Отсчёт до превращения в игровых секундах — для тестов и отладки.
    public float getTransformTimer()
    {
        return transformTimer;
    }

    // Установка размеров и здоровья по умолчанию.
    private void SetDefaultSize()
    {
        setWidthHeight(DEFAULT_WIDTH, DEFAULT_HEIGHT);
        setMaxHealth(DEFAULT_MAX_HEALTH);
        setInitialHealth(DEFAULT_MAX_HEALTH);
    }
}