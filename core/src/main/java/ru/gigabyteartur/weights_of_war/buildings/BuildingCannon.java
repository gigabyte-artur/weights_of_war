package ru.gigabyteartur.weights_of_war.buildings;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import ru.gigabyteartur.weights_of_war.BattleObject;
import ru.gigabyteartur.weights_of_war.GameWorld;
import ru.gigabyteartur.weights_of_war.PlacedObject;
import ru.gigabyteartur.weights_of_war.TextureCache;
import ru.gigabyteartur.weights_of_war.units.BattleUnitCommon;
import ru.gigabyteartur.weights_of_war.units.UnitSwordman;
import ru.gigabyteartur.weights_of_war.ui.Effects;
import java.util.ArrayList;

// Пушка: нейтральное захватываемое здание. Золота не даёт — вместо этого захваченная
// пушка раз в ATTACK_INTERVAL бьёт по случайному видимому владельцу врагу (юниту или
// зданию) площадным взрывом: урон максимален в центре и линейно гаснет к краю радиуса,
// задевая всех без разбора — и своих тоже. Невидимый враг не цель: орудие стреляет только
// туда, куда смотрит хозяин (туман войны владельца).
public class BuildingCannon extends BuildingCapturableNeutral
{
    public final static int DEFAULT_WIDTH = 80;              // Ширина пушки.
    public final static int DEFAULT_HEIGHT = 80;             // Высота пушки.
    public final static int DEFAULT_MAX_HEALTH = 500;        // Прочность пушки: её нельзя снизить навсегда.
    public final static float ATTACK_INTERVAL = 30f;         // Интервал между выстрелами, игровых секунд.
    public final static int BLAST_RADIUS = 200;              // Радиус взрыва, px.
    // Урон в центре задан через здоровье мечника, а не литералом: «втрое больше прочности
    // мечника» должно переживать ребаланс мечника без рассинхронизации.
    public final static int CENTER_DAMAGE = 3 * UnitSwordman.DEFAULT_HP;

    private float attackTimer = 0f;                      // Таймер между выстрелами.
    private BattleObject attackTarget;                   // Цель последнего выстрела (или null).

    public BuildingCannon()
    {
        super();
        SetDefaultSize();
    }

    public BuildingCannon(int x, int y)
    {
        super(x, y);
        SetDefaultSize();
    }

    @Override
    public void SetMainTexture()
    {
        mainTexture = TextureCache.GetTexture("cannon.png");
    }

    @Override
    public String GetClassName()
    {
        return "Пушка";
    }

    @Override
    public void Update(GameWorld world)
    {
        super.Update(world);

        // Нейтральная пушка не стреляет: орудие просыпается вместе с владельцем.
        if (!IsOwned())
        {
            attackTimer = 0f;
            attackTarget = null;
            return;
        }

        attackTimer += Gdx.graphics.getDeltaTime() * world.getGameSpeed();
        if (attackTimer >= ATTACK_INTERVAL)
        {
            attackTimer -= ATTACK_INTERVAL;
            Fire(world);
        }
    }

    // Выбор случайной видимой цели и взрыв по ней.
    private void Fire(GameWorld world)
    {
        BattleObject target = PickRandomVisibleEnemy(world);
        // Цель записывается и когда её нет: иначе отладочная линия висела бы на прошлой
        // жертве до следующего выстрела, хотя орудие уже никого не держит.
        attackTarget = target;
        if (target == null)
        {
            return;
        }
        Detonate(world, target.getX() + target.getWidth() / 2f, target.getY() + target.getHeight() / 2f);
    }

    // Случайный живой враг (юнит или здание), видимый владельцу; null, если таких нет.
    private BattleObject PickRandomVisibleEnemy(GameWorld world)
    {
        ArrayList<BattleObject> candidates = new ArrayList<>();
        for (PlacedObject object : world.GetUnits())
        {
            if (!(object instanceof BattleObject) || object.IsDead())
            {
                continue;
            }
            BattleObject candidate = (BattleObject) object;
            if (candidate == this || candidate.getFraction() == null)
            {
                continue;
            }
            if (!(candidate instanceof BattleUnitCommon) && !(candidate instanceof BattleBuildingCommon))
            {
                continue;
            }
            if (!IsEnemy(candidate) || !world.IsVisible(getFraction(), candidate))
            {
                continue;
            }
            candidates.add(candidate);
        }

        BattleObject target = null;
        if (!candidates.isEmpty())
        {
            target = candidates.get(world.GetRandom().nextInt(candidates.size()));
        }
        return target;
    }

    // Взрыв центром в (cx, cy): урон по всем юнитам и зданиям в радиусе, линейно убывая
    // от CENTER_DAMAGE в центре до нуля на границе. Захватываемое нейтральное здание
    // взрывом не уничтожается — его прочность клампится к единице.
    private void Detonate(GameWorld world, float cx, float cy)
    {
        // Метка ложится до расчёта урона: залп виден игроку даже тогда, когда в радиусе
        // не оказался никто — иначе «промах» и «взрыв не застал жертв» неразличимы.
        Effects.spawnBlast(cx, cy, BLAST_RADIUS);
        for (PlacedObject object : world.GetUnits())
        {
            if (!(object instanceof BattleObject) || object.IsDead())
            {
                continue;
            }
            BattleObject victim = (BattleObject) object;
            if (!(victim instanceof BattleUnitCommon) && !(victim instanceof BattleBuildingCommon))
            {
                continue;
            }

            int damage = BlastDamageAt(victim, cx, cy);
            if (damage <= 0)
            {
                continue;
            }

            int newHealth;
            if (victim instanceof BuildingCapturableNeutral)
            {
                newHealth = Math.max(1, victim.getHealth() - damage);
            }
            else
            {
                newHealth = Math.max(0, victim.getHealth() - damage);
            }
            victim.setHealth(newHealth);

            if (victim instanceof BattleUnitCommon)
            {
                ((BattleUnitCommon) victim).MarkAttacked();
            }
        }
    }

    // Урон взрыва в точке victim: линейный спад от центра (cx, cy) к границе радиуса.
    private int BlastDamageAt(BattleObject victim, float cx, float cy)
    {
        float dx = victim.getX() + victim.getWidth() / 2f - cx;
        float dy = victim.getY() + victim.getHeight() / 2f - cy;
        float distance = (float) Math.sqrt(dx * dx + dy * dy);

        int damage = 0;
        if (distance < BLAST_RADIUS)
        {
            damage = Math.round(CENTER_DAMAGE * (1f - distance / BLAST_RADIUS));
        }
        return damage;
    }

    // Цель последнего выстрела (или null, если орудие никого не держит).
    public BattleObject getAttackTarget()
    {
        return attackTarget;
    }

    // Игровых секунд до следующего залпа. Ноль у спящего орудия: без владельца таймер не
    // идёт, и «30 c» над нейтральной пушкой обещало бы выстрел, которого не будет.
    public float getSecondsToNextShot()
    {
        if (!IsOwned())
        {
            return 0f;
        }
        return Math.max(0f, ATTACK_INTERVAL - attackTimer);
    }

    // Отладка: пунктир к последней цели — взрыв бьёт по ней, а не вокруг самой пушки.
    @Override
    public void DrawDebugOverlay(SpriteBatch batch, GameWorld world)
    {
        DrawDottedLineTo(batch, attackTarget, Color.RED);
    }

    // Установка размеров и здоровья по умолчанию.
    private void SetDefaultSize()
    {
        setWidthHeight(DEFAULT_WIDTH, DEFAULT_HEIGHT);
        setMaxHealth(DEFAULT_MAX_HEALTH);
        setInitialHealth(DEFAULT_MAX_HEALTH);
    }
}
