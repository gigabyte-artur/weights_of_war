package ru.gigabyteartur.weights_of_war.buildings;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import ru.gigabyteartur.weights_of_war.GameWorld;
import ru.gigabyteartur.weights_of_war.TextureCache;
import ru.gigabyteartur.weights_of_war.units.BattleUnitCommon;
import ru.gigabyteartur.weights_of_war.units.UnitPriest;

// Колодец жизни: нейтральное здание, захватываемое как золотая шахта. Золота не даёт —
// вместо этого захваченный колодец каналом лечит самого раненого союзного юнита
// в радиусе действия.
public class BuildingLifeWell extends BuildingCapturableNeutral
{
    public final static int DEFAULT_WIDTH = 80;              // Ширина колодца.
    public final static int DEFAULT_HEIGHT = 80;             // Высота колодца.
    public final static int DEFAULT_MAX_HEALTH = 500;        // Прочность колодца: её нельзя снизить навсегда.
    public final static int HEAL_RANGE = 250;                // Радиус действия, px.
    // Скорость лечения задана через жреца, а не литералом: «вшестеро быстрее жреца»
    // должно переживать ребаланс жреца, не рассинхронизируясь с ним.
    public final static float HEAL_PER_SECOND = 6f * UnitPriest.HEAL_PER_SECOND;

    private float healAccum = 0f;                      // Накопленный дробный объём лечения.
    private BattleUnitCommon healTarget;               // Текущая цель канала (или null).

    public BuildingLifeWell()
    {
        super();
        SetDefaultSize();
    }

    public BuildingLifeWell(int x, int y)
    {
        super(x, y);
        SetDefaultSize();
    }

    @Override
    public void SetMainTexture()
    {
        mainTexture = TextureCache.GetTexture("lifewell.png");
    }

    @Override
    public String GetClassName()
    {
        return "Колодец жизни";
    }

    @Override
    public void Update(GameWorld world)
    {
        super.Update(world);

        // Нейтральный колодец не лечит: целебная сила просыпается вместе с владельцем.
        if (!IsOwned())
        {
            healTarget = null;
            healAccum = 0f;
            return;
        }

        // Цель берётся заново каждый тик, как у жреца: самый раненый союзник в радиусе,
        // которого ещё не окружили достаточно лечащих жрецов.
        BattleUnitCommon target = world.FindMostWoundedAlly(this, HEAL_RANGE,
                UnitPriest.MAX_HEALERS_PER_TARGET);
        healTarget = target;
        if (target == null)
        {
            // Канала нет — накопленное не переходит следующей цели в подарок.
            healAccum = 0f;
            return;
        }

        healAccum += HEAL_PER_SECOND * Gdx.graphics.getDeltaTime() * world.getGameSpeed();
        int healToApply = (int) healAccum;
        if (healToApply <= 0)
        {
            return;
        }
        healAccum -= healToApply;

        // Оверхила нет: недостающее здоровье ограничивает лечение, а остаток копится
        // для следующего целого HP, а не для следующей цели.
        int missingHealth = target.getMaxHealth() - target.getHealth();
        int healed = Math.min(healToApply, missingHealth);
        if (healed > 0)
        {
            target.setHealth(target.getHealth() + healed);
        }
    }

    // Текущая цель лечения (или null, если канал никого не держит).
    public BattleUnitCommon getHealTarget()
    {
        return healTarget;
    }

    // Отладка: зелёный круг — радиус лечения, пунктир — кого колодец держит в канале.
    @Override
    public void DrawDebugOverlay(SpriteBatch batch, GameWorld world)
    {
        DrawDebugRadius(batch, HEAL_RANGE, Color.GREEN);
        DrawDottedLineTo(batch, healTarget, Color.GREEN);
    }

    // Установка размеров и здоровья по умолчанию.
    private void SetDefaultSize()
    {
        setWidthHeight(DEFAULT_WIDTH, DEFAULT_HEIGHT);
        setMaxHealth(DEFAULT_MAX_HEALTH);
        setInitialHealth(DEFAULT_MAX_HEALTH);
        // Обзор не задаётся, как у шахты: нейтральная фракция колодца делит туман войны
        // с варварскими ядрами, поэтому лишние 250 px видимости достались бы варварам.
    }
}
