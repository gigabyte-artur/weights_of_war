package ru.gigabyteartur.weights_of_war.buildings;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import ru.gigabyteartur.weights_of_war.GameWorld;
import ru.gigabyteartur.weights_of_war.PlacedObject;
import ru.gigabyteartur.weights_of_war.TextureCache;
import ru.gigabyteartur.weights_of_war.units.BattleUnitCommon;

// Баллиста: нейтральное здание, захватываемое как золотая шахта. Золота не даёт —
// вместо этого захваченная баллиста обстреливает ближайшего вражеского юнита
// в радиусе действия со скоростью башни.
public class BuildingBallista extends BuildingCapturableNeutral
{
    public final static int DEFAULT_WIDTH = 80;              // Ширина баллисты.
    public final static int DEFAULT_HEIGHT = 80;             // Высота баллисты.
    public final static int DEFAULT_MAX_HEALTH = 500;        // Прочность баллисты: её нельзя снизить навсегда.
    // Скорость атаки задана через башню, а не литералом: ребаланс башни должен
    // примениться к баллисте без рассинхронизации.
    public final static float ATTACK_INTERVAL = BuildingTower.ATTACK_INTERVAL;
    public final static int ATTACK_DAMAGE = BuildingTower.ATTACK_DAMAGE;
    public final static int ATTACK_RANGE = BuildingTower.ATTACK_RANGE;

    private float attackTimer = 0f;                      // Таймер между выстрелами.
    private BattleUnitCommon attackTarget;               // Цель последнего выстрела (или null).

    public BuildingBallista()
    {
        super();
        SetDefaultSize();
    }

    public BuildingBallista(int x, int y)
    {
        super(x, y);
        SetDefaultSize();
    }

    @Override
    public void SetMainTexture()
    {
        mainTexture = TextureCache.GetTexture("ballista.png");
    }

    @Override
    public String GetClassName()
    {
        return "Баллиста";
    }

    @Override
    public void Update(GameWorld world)
    {
        super.Update(world);

        // Нейтральная баллиста не стреляет: орудие просыпается вместе с владельцем.
        if (!IsOwned())
        {
            attackTimer = 0f;
            attackTarget = null;
            return;
        }

        // Автоатака ближайшего вражеского юнита в радиусе действия, как у башни.
        attackTimer += Gdx.graphics.getDeltaTime() * world.getGameSpeed();
        if (attackTimer >= ATTACK_INTERVAL)
        {
            attackTimer -= ATTACK_INTERVAL;
            AttackNearestEnemy(world);
        }
    }

    // Наносит урон ближайшему вражескому юниту в радиусе атаки.
    private void AttackNearestEnemy(GameWorld world)
    {
        BattleUnitCommon target = FindTarget(world);
        // Цель записывается и когда её нет: иначе отладочная линия висела бы на прошлой
        // жертве до следующего выстрела, хотя орудие уже никого не держит.
        attackTarget = target;
        if (target == null)
        {
            return;
        }
        target.setHealth(Math.max(0, target.getHealth() - ATTACK_DAMAGE));
        target.MarkAttacked();
    }

    // Находит ближайшего живого вражеского юнита в радиусе атаки.
    private BattleUnitCommon FindTarget(GameWorld world)
    {
        BattleUnitCommon nearest = null;
        float nearestDistance = Float.MAX_VALUE;
        for (PlacedObject object : world.GetUnits())
        {
            if (!(object instanceof BattleUnitCommon) || object.IsDead())
            {
                continue;
            }
            BattleUnitCommon candidate = (BattleUnitCommon) object;
            if (getFraction() == null || candidate.getFraction() == null || !IsEnemy(candidate))
            {
                continue;
            }
            float distance = GetDistance(candidate);
            if (distance <= ATTACK_RANGE && distance < nearestDistance)
            {
                nearestDistance = distance;
                nearest = candidate;
            }
        }
        return nearest;
    }

    // Цель последнего выстрела (или null, если орудие никого не держит).
    public BattleUnitCommon getAttackTarget()
    {
        return attackTarget;
    }

    // Отладка: красный круг — радиус обстрела, пунктир — кому он достался в последний тик.
    @Override
    public void DrawDebugOverlay(SpriteBatch batch, GameWorld world)
    {
        DrawDebugRadius(batch, ATTACK_RANGE, Color.RED);
        DrawDottedLineTo(batch, attackTarget, Color.RED);
    }

    // Установка размеров и здоровья по умолчанию.
    private void SetDefaultSize()
    {
        setWidthHeight(DEFAULT_WIDTH, DEFAULT_HEIGHT);
        setMaxHealth(DEFAULT_MAX_HEALTH);
        setInitialHealth(DEFAULT_MAX_HEALTH);
        // Обзор не задаётся, как у шахты: нейтральная фракция баллисты делит туман войны
        // с варварскими ядрами, поэтому лишняя видимость досталась бы варварам.
    }
}