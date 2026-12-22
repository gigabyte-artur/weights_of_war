package ru.gigabyteartur.weights_of_war.units;

import com.badlogic.gdx.Gdx;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ru.gigabyteartur.weights_of_war.Fraction;
import ru.gigabyteartur.weights_of_war.GameWorld;
import ru.gigabyteartur.weights_of_war.HeadlessGdxTest;
import ru.gigabyteartur.weights_of_war.commands.CommandHealNearestWounded;

import java.lang.reflect.Proxy;

import static org.junit.jupiter.api.Assertions.*;

// Мотивация жреца идти на фронт: множитель фита за лечение и награда за близость
// к раненым. Обе величины выводятся только из того, что сам жрец видит в своём
// радиусе обзора — никаких подсказок извне.
public class UnitPriestMotivationTest extends HeadlessGdxTest
{
    private static final float DT = 1f / 60f;

    private GameWorld world;
    private final Fraction red = new Fraction("Red", null);

    @BeforeEach
    public void setUp()
    {
        Gdx.graphics = (com.badlogic.gdx.Graphics) Proxy.newProxyInstance(
                com.badlogic.gdx.Graphics.class.getClassLoader(),
                new Class<?>[]{com.badlogic.gdx.Graphics.class},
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
        world.setGameSpeed(60f);   // один тик = одна игровая секунда
    }

    // Жрец с фракцией, добавленный в мир.
    private UnitPriest newPriest(int x, int y)
    {
        UnitPriest priest = new UnitPriest(x, y);
        priest.setFraction(red);
        world.AddUnit(priest);
        return priest;
    }

    // Союзник с заданным здоровьем, добавленный в мир.
    private UnitSwordman newAlly(int x, int y, int health, int maxHealth)
    {
        UnitSwordman ally = new UnitSwordman(x, y);
        ally.setFraction(red);
        ally.setMaxHealth(maxHealth);
        ally.setHealth(health);
        world.AddUnit(ally);
        return ally;
    }

    // Зрение жреца остаётся минимальным (как у бойцов) и строго меньше зрения разведчика.
    @Test
    public void priestSightStaysBelowScout()
    {
        assertEquals(150, UnitPriest.DEFAULT_SIGHT_RANGE);
        assertTrue(UnitPriest.DEFAULT_SIGHT_RANGE < UnitScout.DEFAULT_SIGHT_RANGE);
    }

    // 1. Лечение обычного раненого приносит фит с множителем HEAL_FIT_MULTIPLIER.
    @Test
    public void healFitIsMultiplied()
    {
        UnitPriest priest = newPriest(1000, 1000);
        UnitSwordman ally = newAlly(1100, 1000, 50, 100);   // 50% здоровья — не критический

        new CommandHealNearestWounded().Execute(priest, world);

        assertEquals(50 + (int) UnitPriest.HEAL_PER_SECOND, ally.getHealth());
        assertEquals((int) (UnitPriest.HEAL_PER_SECOND * UnitPriest.HEAL_FIT_MULTIPLIER), priest.getFit());
    }

    // 2. Критически раненый союзник удваивает и без того умноженный фит.
    @Test
    public void healCriticalTargetDoublesMultipliedFit()
    {
        UnitPriest priest = newPriest(1000, 1000);
        UnitSwordman ally = newAlly(1100, 1000, 10, 100);   // 10% — критический

        new CommandHealNearestWounded().Execute(priest, world);

        assertEquals((int) (UnitPriest.HEAL_PER_SECOND * UnitPriest.HEAL_FIT_MULTIPLIER * 2), priest.getFit());
    }

    // 3. Видимый раненый союзник при достаточной мане даёт награду за близость каждую игровую секунду.
    @Test
    public void nearWoundedEarnsFitPerGameSecond()
    {
        UnitPriest priest = newPriest(1000, 1000);
        newAlly(1100, 1000, 50, 100);

        priest.Update(world);
        int fitAfterFirst = priest.getFit();
        priest.Update(world);

        assertEquals(UnitPriest.NEAR_WOUNDED_FIT_PER_SECOND, fitAfterFirst);
        assertEquals(2 * UnitPriest.NEAR_WOUNDED_FIT_PER_SECOND, priest.getFit());
    }

    // 4. Без маны для лечения близость к раненым не вознаграждается: жрец всё равно не сможет лечить.
    @Test
    public void nearWoundedWithoutManaEarnsNothing()
    {
        UnitPriest priest = newPriest(1000, 1000);
        priest.setMana(UnitPriest.MIN_MANA_TO_HEAL);
        newAlly(1100, 1000, 50, 100);

        priest.Update(world);

        assertEquals(0, priest.getFit());
    }

    // 5. Все союзники целы — награды за близость нет.
    @Test
    public void healthyAlliesEarnNothing()
    {
        UnitPriest priest = newPriest(1000, 1000);
        newAlly(1100, 1000, 100, 100);

        priest.Update(world);

        assertEquals(0, priest.getFit());
    }

    // 6. Раненый вне радиуса обзора не виден — награды нет (только честное восприятие).
    @Test
    public void woundedBeyondSightEarnsNothing()
    {
        UnitPriest priest = newPriest(1000, 1000);
        newAlly(1000 + UnitPriest.DEFAULT_SIGHT_RANGE + 10, 1000, 50, 100);

        priest.Update(world);

        assertEquals(0, priest.getFit());
    }
}
