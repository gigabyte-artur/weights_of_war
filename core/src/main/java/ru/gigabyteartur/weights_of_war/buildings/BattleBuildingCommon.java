package ru.gigabyteartur.weights_of_war.buildings;

import com.badlogic.gdx.Gdx;
import ru.gigabyteartur.weights_of_war.BattleObject;
import ru.gigabyteartur.weights_of_war.GameWorld;

// Базовый класс здания.
public abstract class BattleBuildingCommon extends BattleObject
{
    // Накопленный дробный остаток ремонта, HP.
    private float healthRegenRemainder = 0f;

    public BattleBuildingCommon()
    {
        super();
        Init();
    }

    public BattleBuildingCommon(int x, int y)
    {
        super(x, y);
        Init();
    }

    @Override
    public void SetMainTexture()
    {

    }

    // Название класса здания.
    public abstract String GetClassName();

    // Прочность здания восстанавливает только мастерская инженера владельца: без неё
    // реген равен нулю, и здание держит весь полученный урон до конца боя. Наследники
    // обязаны вызвать этот метод, иначе их здание окажется вне ремонта.
    @Override
    public void Update(GameWorld world)
    {
        // Разрушенное здание не воскресает: у башни возрождение идёт по своему
        // RESPAWN_TIME, а мёртвое ядро означает поражение фракции.
        if (IsDead())
        {
            return;
        }

        float perSecond = world.GetFactionBuildingRegenPerSecond(getFraction());
        if (perSecond <= 0f)
        {
            return;
        }

        // Считается игровая секунда, как у дохода шахты и регена юнитов: при скорости 2
        // ремонт идёт вдвое быстрее. Дробный остаток копится, иначе HP начислялся бы
        // по разу на каждый кадр.
        healthRegenRemainder += perSecond * Gdx.graphics.getDeltaTime() * world.getGameSpeed();
        int regen = (int) healthRegenRemainder;
        if (regen <= 0)
        {
            return;
        }
        healthRegenRemainder -= regen;

        // Оверхила нет: потолок прочности ограничивает лечение, а остаток копится для
        // следующего целого HP.
        setHealth(Math.min(getMaxHealth(), getHealth() + regen));
    }

    // Инициализация здания: загружаем текстуру по умолчанию.
    private void Init()
    {
        SetMainTexture();
    }
}
