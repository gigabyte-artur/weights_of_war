package ru.gigabyteartur.weights_of_war;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics;
import com.badlogic.gdx.graphics.Color;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ru.gigabyteartur.weights_of_war.buildings.BuildingCannon;
import ru.gigabyteartur.weights_of_war.buildings.BuildingCapturableNeutral;
import ru.gigabyteartur.weights_of_war.buildings.BuildingGoldMine;
import ru.gigabyteartur.weights_of_war.buildings.BuildingTower;
import ru.gigabyteartur.weights_of_war.testutil.TestUnit;
import ru.gigabyteartur.weights_of_war.ui.Effects;
import ru.gigabyteartur.weights_of_war.units.BattleUnitCommon;
import ru.gigabyteartur.weights_of_war.units.UnitSwordman;

import java.lang.reflect.Proxy;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

// Пушка: нейтральное захватываемое здание, раз в ATTACK_INTERVAL бьёт по случайному
// видимому владельцу врагу (юниту или зданию) площадным взрывом с линейным спадом урона.
public class BuildingCannonTest extends HeadlessGdxTest
{
    private static final float DT = 1f / 60f;
    // Скорость 6 при DT 1/60 даёт 0.1 игровой секунды за тик: 300 тиков = 30 секунд.
    private static final float SPEED = 6f;
    private static final int TICKS_ONE_SHOT = 305;

    private final Fraction red = new Fraction("Red", Color.RED);
    private final Fraction blue = new Fraction("Blue", Color.BLUE);

    private GameWorld world;

    @BeforeEach
    public void stubGraphics()
    {
        Gdx.graphics = (Graphics) Proxy.newProxyInstance(
                Graphics.class.getClassLoader(),
                new Class<?>[]{Graphics.class},
                (proxy, method, args) ->
                {
                    if (method.getName().equals("getDeltaTime"))
                    {
                        return DT;
                    }
                    Class<?> t = method.getReturnType();
                    if (t == int.class) return 0;
                    if (t == float.class) return 0f;
                    if (t == boolean.class) return false;
                    if (t == long.class) return 0L;
                    return null;
                });
        world = new GameWorld();
        world.setGameSpeed(SPEED);
    }

    // Нейтральная пушка не стреляет: орудие просыпается вместе с владельцем.
    @Test
    public void neutralCannonDoesNotFire()
    {
        BuildingCannon cannon = cannonAt(0, 0);
        UnitSwordman enemy = enemyAt(60, 0);
        world.AddUnit(cannon);
        world.AddUnit(enemy);
        world.UpdateFogOfWar();

        for (int tick = 0; tick < TICKS_ONE_SHOT; tick++)
        {
            cannon.Update(world);
        }

        assertEquals(100, enemy.getHealth(), "нейтральная пушка не стреляет");
        assertNull(cannon.getAttackTarget(), "нейтральное орудие цели не держит");
    }

    // Захваченная пушка стреляет ровно раз в 30 игровых секунд, а не каждый кадр.
    @Test
    public void ownedCannonFiresOncePerInterval()
    {
        BuildingCannon cannon = cannonAt(0, 0);
        UnitSwordman enemy = enemyAt(60, 0);
        world.AddUnit(cannon);
        world.AddUnit(enemy);
        cannon.Capture(red);
        world.UpdateFogOfWar();

        for (int tick = 0; tick < 290; tick++)
        {
            cannon.Update(world);
        }
        assertEquals(100, enemy.getHealth(), "до истечения 30 секунд выстрела нет");

        for (int tick = 0; tick < TICKS_ONE_SHOT - 290; tick++)
        {
            cannon.Update(world);
        }
        assertTrue(enemy.IsDead(), "по прошествии 30 секунд пушка стреляет");
    }

    // Нет видимого врага — выстрела нет: туман владельца ограничивает целеуказание.
    @Test
    public void cannonIgnoresEnemyBeyondVision()
    {
        BuildingCannon cannon = cannonAt(0, 0);
        UnitSwordman hidden = enemyAt(4000, 0);
        world.AddUnit(cannon);
        world.AddUnit(hidden);
        cannon.Capture(red);
        world.UpdateFogOfWar();

        for (int tick = 0; tick < TICKS_ONE_SHOT; tick++)
        {
            cannon.Update(world);
        }

        assertEquals(100, hidden.getHealth(), "невидимый враг не цель");
        assertNull(cannon.getAttackTarget());
    }

    // Взрыв задевает всех в радиусе, включая союзников владельца и здания (friendly-fire).
    @Test
    public void blastHitsAlliesAndBuildingsInRadius()
    {
        BuildingCannon cannon = cannonAt(0, 0);
        UnitSwordman enemy = enemyAt(100, 0);
        TestUnit ally = bigUnitAt(150, 0, red, 10000);
        BuildingTower ownTower = towerAt(120, 60, red);
        world.AddUnit(cannon);
        world.AddUnit(enemy);
        world.AddUnit(ally);
        world.AddUnit(ownTower);
        cannon.Capture(red);
        world.UpdateFogOfWar();

        fireOnce(cannon);

        assertTrue(enemy.IsDead(), "цель в центре взрыва погибает");
        assertEquals(10000 - expectedDamage(enemy, ally), ally.getHealth(),
                "союзник получает урон по спаду расстояния");
        assertEquals(300 - expectedDamage(enemy, ownTower), ownTower.getHealth(),
                "здание владельца получает урон по спаду расстояния");
    }

    // Радиус взрыва удвоен до 200 px: жертва в ~143 px от центра попадает под урон,
    // где при прежних 100 px она оставалась вне поражения. Ожидание считается литералом
    // 200, а не BuildingCannon.BLAST_RADIUS, иначе тест следовал бы за константой.
    @Test
    public void blastReachesVictimBeyondTheFormerRadius()
    {
        BuildingCannon cannon = cannonAt(0, 0);
        UnitSwordman enemy = enemyAt(100, 0);              // центр взрыва: (112.5, 12.5)
        TestUnit victim = bigUnitAt(250, 0, red, 10000);   // центр: (255, 5) → 142.7 px от взрыва
        world.AddUnit(cannon);
        world.AddUnit(enemy);
        world.AddUnit(victim);
        cannon.Capture(red);
        world.UpdateFogOfWar();

        fireOnce(cannon);

        float dx = 255f - 112.5f;
        float dy = 5f - 12.5f;
        float distance = (float) Math.sqrt(dx * dx + dy * dy);
        int expected = Math.round(BuildingCannon.CENTER_DAMAGE * (1f - distance / 200f));
        assertEquals(10000 - expected, victim.getHealth(),
                "жертва за пределами прежнего радиуса получает урон по спаду от 200 px");
    }

    // Урон спадает линейно от центра (3 здоровья мечника) к краю (0).
    @Test
    public void blastDamageFallsOffLinearly()
    {
        BuildingCannon cannon = cannonAt(0, 0);
        UnitSwordman enemy = enemyAt(100, 0);
        TestUnit near = bigUnitAt(120, 0, red, 10000);
        TestUnit mid = bigUnitAt(150, 0, red, 10000);
        TestUnit far = bigUnitAt(195, 0, red, 10000);
        TestUnit outside = bigUnitAt(400, 0, red, 10000);
        world.AddUnit(cannon);
        world.AddUnit(enemy);
        world.AddUnit(near);
        world.AddUnit(mid);
        world.AddUnit(far);
        world.AddUnit(outside);
        cannon.Capture(red);
        world.UpdateFogOfWar();

        fireOnce(cannon);

        assertEquals(10000 - expectedDamage(enemy, near), near.getHealth());
        assertEquals(10000 - expectedDamage(enemy, mid), mid.getHealth());
        assertEquals(10000 - expectedDamage(enemy, far), far.getHealth());
        assertEquals(10000, outside.getHealth(), "за радиусом взрыва урона нет");
        assertTrue(expectedDamage(enemy, near) > expectedDamage(enemy, mid)
                && expectedDamage(enemy, mid) > expectedDamage(enemy, far),
                "урон строго убывает от центра к краю");
    }

    // Захватываемое нейтральное здание нельзя уничтожить взрывом — только поцарапать.
    @Test
    public void blastCannotDestroyCapturableNeutral()
    {
        BuildingCannon cannon = cannonAt(0, 0);
        BuildingGoldMine mine = new BuildingGoldMine(120, 0);
        mine.setFraction(GameWorld.NEUTRAL_FRACTION);
        // Шахта стоит 500 прочности, а полный урон взрыва — 300: без предварительной
        // царапины кламп к единице не проверить, урон просто не доходит до нуля.
        mine.setHealth(50);
        world.AddUnit(cannon);
        world.AddUnit(mine);
        cannon.Capture(red);
        world.UpdateFogOfWar();

        fireOnce(cannon);

        assertSame(mine, cannon.getAttackTarget(), "нейтральное здание — враг всем, оно и цель");
        assertFalse(mine.IsDead(), "взрыв не разрушает захватываемое здание");
        assertEquals(1, mine.getHealth(), "прочность клампится к единице");
        assertSame(GameWorld.NEUTRAL_FRACTION, mine.getFraction(), "взрыв не захватывает здание");
    }

    // Цель выбирается случайно из видимых врагов, а не ближайший: один мир, один поток
    // случайности, много выстрелов подряд — оба врага должны хоть раз оказаться целью.
    // Перебор new Random(0..N) для этого не годится: у Java-LCG первый nextInt(2) на
    // подряд идущих сидах одинаков, и тест увидел бы только одного врага.
    @Test
    public void targetIsRandomAmongVisibleEnemies()
    {
        BuildingCannon cannon = cannonAt(0, 0);
        UnitSwordman near = enemyAt(60, 0);
        UnitSwordman far = enemyAt(180, 0);
        world.AddUnit(cannon);
        world.AddUnit(near);
        world.AddUnit(far);
        cannon.Capture(red);
        world.SetRandomForTests(new Random(20261223));
        world.UpdateFogOfWar();

        int nearShots = 0;
        int farShots = 0;
        for (int shot = 0; shot < 40; shot++)
        {
            // Перед раундом оба восстанавливаются: залп бьёт по площади и может добить
            // даже не выбранную цель, а тест измеряет только выбор цели.
            near.setHealth(UnitSwordman.DEFAULT_HP);
            far.setHealth(UnitSwordman.DEFAULT_HP);
            fireOnce(cannon);
            if (cannon.getAttackTarget() == near)
            {
                nearShots++;
            }
            if (cannon.getAttackTarget() == far)
            {
                farShots++;
            }
        }

        assertTrue(nearShots > 0 && farShots > 0, "оба видимых врага хоть раз становятся целью");
        assertTrue(nearShots < 40 && farShots < 40, "выбор не вырождается в одного врага");
    }

    // Перезарядка считается в игровых секундах и читается снаружи: панель показывает
    // остаток до следующего залпа, а не только статичный интервал.
    @Test
    public void reloadCountsDownInGameSeconds()
    {
        BuildingCannon cannon = cannonAt(0, 0);
        UnitSwordman enemy = enemyAt(100, 0);
        world.AddUnit(cannon);
        world.AddUnit(enemy);

        assertEquals(0f, cannon.getSecondsToNextShot(), 0.01f, "нейтральное орудие не копится");

        cannon.Capture(red);
        assertEquals(BuildingCannon.ATTACK_INTERVAL, cannon.getSecondsToNextShot(), 0.01f,
                "сразу после захвата копит полный интервал");

        for (int tick = 0; tick < 150; tick++)
        {
            cannon.Update(world);
        }
        assertEquals(15f, cannon.getSecondsToNextShot(), 0.01f, "половина интервала сыграна");
    }

    // Взрыв остаётся меткой в мировых координатах: кольцо размером с радиус поражения
    // стоит в центре попадания, а не на самой пушке.
    @Test
    public void blastLeavesWorldMarkerAtTargetCenter() throws Exception
    {
        Effects.clear();
        BuildingCannon cannon = cannonAt(0, 0);
        UnitSwordman enemy = enemyAt(100, 0);
        world.AddUnit(cannon);
        world.AddUnit(enemy);
        cannon.Capture(red);
        world.UpdateFogOfWar();

        fireOnce(cannon);

        float cx = enemy.getX() + enemy.getWidth() / 2f;
        float cy = enemy.getY() + enemy.getHeight() / 2f;
        assertTrue(hasMarkerAt(cx, cy, BuildingCannon.BLAST_RADIUS / 2f),
                "в центре взрыва встало кольцо размером с радиус поражения");
        Effects.clear();
    }

    // Кольцо удара (9 px) от кольца взрыва отличается размером, поэтому порог — половина
    // радиуса поражения: случайное попадание по тому же юниту тест не пройдёт.
    private boolean hasMarkerAt(float x, float y, float minRadius) throws Exception
    {
        int count = (Integer) EffectsField("count").get(null);
        float[] xs = (float[]) EffectsField("xs").get(null);
        float[] ys = (float[]) EffectsField("ys").get(null);
        float[] radii = (float[]) EffectsField("radii").get(null);
        for (int i = 0; i < count; i++)
        {
            if (Math.abs(xs[i] - x) < 1f && Math.abs(ys[i] - y) < 1f && radii[i] >= minRadius)
            {
                return true;
            }
        }
        return false;
    }

    private static java.lang.reflect.Field EffectsField(String name) throws Exception
    {
        java.lang.reflect.Field field = Effects.class.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    private void fireOnce(BuildingCannon cannon)
    {
        for (int tick = 0; tick < TICKS_ONE_SHOT; tick++)
        {
            cannon.Update(world);
        }
    }

    // Ожидаемый урон по спаду: линейно от CENTER_DAMAGE в центре цели до 0 на границе.
    private int expectedDamage(BattleObject blastCenter, BattleObject victim)
    {
        float dist = centerDistance(blastCenter, victim);
        if (dist >= BuildingCannon.BLAST_RADIUS)
        {
            return 0;
        }
        return Math.round(BuildingCannon.CENTER_DAMAGE * (1f - dist / BuildingCannon.BLAST_RADIUS));
    }

    private float centerDistance(BattleObject a, BattleObject b)
    {
        float dx = centerX(a) - centerX(b);
        float dy = centerY(a) - centerY(b);
        return (float) Math.sqrt(dx * dx + dy * dy);
    }

    private float centerX(BattleObject o) { return o.getX() + o.getWidth() / 2f; }
    private float centerY(BattleObject o) { return o.getY() + o.getHeight() / 2f; }

    private BuildingCannon cannonAt(int x, int y)
    {
        BuildingCannon cannon = new BuildingCannon(x, y);
        cannon.setFraction(GameWorld.NEUTRAL_FRACTION);
        return cannon;
    }

    private UnitSwordman enemyAt(int x, int y)
    {
        UnitSwordman enemy = new UnitSwordman(x, y);
        enemy.setFraction(blue);
        enemy.setHealth(UnitSwordman.DEFAULT_HP);
        return enemy;
    }

    private TestUnit bigUnitAt(int x, int y, Fraction fraction, int health)
    {
        TestUnit unit = new TestUnit(x, y);
        unit.setFraction(fraction);
        unit.setMaxHealth(health);
        unit.setHealth(health);
        return unit;
    }

    private BuildingTower towerAt(int x, int y, Fraction fraction)
    {
        BuildingTower tower = new BuildingTower(x, y);
        tower.setFraction(fraction);
        return tower;
    }
}
