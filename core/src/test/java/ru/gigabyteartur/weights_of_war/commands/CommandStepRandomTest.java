package ru.gigabyteartur.weights_of_war.commands;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ru.gigabyteartur.weights_of_war.GameWorld;
import ru.gigabyteartur.weights_of_war.HeadlessGdxTest;
import ru.gigabyteartur.weights_of_war.testutil.TestUnit;

import java.lang.reflect.Proxy;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

// Команда «Шаг в случайном направлении»: выбор направления, геометрия шага
// и место в реестре команд сети.
//
// Мир берётся из Init(): голый new GameWorld() держит границы нулевыми, и в таком
// мире и шаг наружу, и любое движение считаются недопустимыми.
public class CommandStepRandomTest extends HeadlessGdxTest
{
    private static final float DT = 1f / 60f;

    // Свободная середина карты: ядра и башни стоят по углам и не мешают шагу.
    private static final int OPEN_X = 1000;
    private static final int OPEN_Y = 1000;

    private GameWorld world;

    @BeforeEach
    public void setUp()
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
        world.Init();
    }

    // Направление — ровно одна из четырёх осей на длину шага.
    @Test
    public void picksOneAxisStepOfFixedLength()
    {
        TestUnit unit = new TestUnit(OPEN_X, OPEN_Y);

        for (long seed = 0; seed < 20; seed++)
        {
            int[] direction = CommandStepRandom.PickDirection(unit, world, new Random(seed));
            boolean horizontal = direction[0] != 0 && direction[1] == 0;
            boolean vertical = direction[1] != 0 && direction[0] == 0;
            assertTrue(horizontal || vertical,
                    "seed " + seed + ": шаг должен идти по одной оси, а не по диагонали");
            assertEquals(CommandStepRandom.STEP_PX, Math.abs(direction[0]) + Math.abs(direction[1]),
                    "seed " + seed + ": длина шага должна равняться STEP_PX");
        }
    }

    // Юнит у края карты: выбранный шаг не выводит его за границу.
    @Test
    public void stepAtMapEdgeStaysInsideWorld()
    {
        TestUnit corner = new TestUnit(0, 0);

        for (long seed = 0; seed < 8; seed++)
        {
            int[] direction = CommandStepRandom.PickDirection(corner, world, new Random(seed));
            assertTrue(CommandStepRandom.IsInsideWorld(world, corner, direction[0], direction[1]),
                    "seed " + seed + ": у нижней левой границы шаг выводит юнита за карту");
        }
    }

    // Шагаться некуда вообще (юнит заполнил карту) — направление всё равно возвращается,
    // иначе команда не начнётся и юнит вместо шага простоит весь приказ.
    @Test
    public void boxedUnitStillGetsDirection()
    {
        TestUnit boxed = new TestUnit(0, 0);
        boxed.setWidthHeight(GameWorld.MAP_WIDTH, GameWorld.MAP_HEIGHT);

        int[] direction = CommandStepRandom.PickDirection(boxed, world, new Random(5));

        assertEquals(CommandStepRandom.STEP_PX, Math.abs(direction[0]) + Math.abs(direction[1]));
    }

    // Первый кадр: точка притяжения ставится на выбранный вектор от юнита, команда не завершена.
    @Test
    public void executeSetsAttractionPointOneStepAhead()
    {
        TestUnit unit = new TestUnit(OPEN_X, OPEN_Y);
        unit.setSpeed(0); // стоит на месте, чтобы точно не дойти за кадр
        CommandStepRandom step = new CommandStepRandom(new Random(2));

        assertFalse(step.Execute(unit, world), "шаг только начался, команда не завершена");
        assertEquals(OPEN_X + step.getDx(), unit.getTargetX());
        assertEquals(OPEN_Y + step.getDy(), unit.getTargetY());
    }

    // Дошёл до точки — команда завершается, и живой приказ тут же выдаст следующий
    // шаг, уже в другую случайную сторону.
    @Test
    public void executeCompletesOnceUnitArrives()
    {
        TestUnit unit = new TestUnit(OPEN_X, OPEN_Y);
        // 1000 ед./сек при gameSpeed 2 и кадре 1/60 — 33 px, то есть шаг помещается в кадр.
        unit.setSpeed(1000);
        CommandStepRandom step = new CommandStepRandom(new Random(2));

        assertTrue(step.Execute(unit, world), "шаг короче кадра движения должен завершиться сразу");
        assertEquals(OPEN_X + step.getDx(), unit.getX());
        assertEquals(OPEN_Y + step.getDy(), unit.getY());
    }

    // Точка шага закрепляется на старте и не уезжает вперёд вместе с юнитом,
    // иначе команда не завершилась бы никогда.
    @Test
    public void stepPointDoesNotRunAheadOfUnit()
    {
        TestUnit unit = new TestUnit(OPEN_X, OPEN_Y);
        unit.setSpeed(10); // один кадр — меньше шага, идем несколькими кадрами
        CommandStepRandom step = new CommandStepRandom(new Random(2));

        step.Execute(unit, world);
        int targetX = unit.getTargetX();
        int targetY = unit.getTargetY();
        assertFalse(step.Execute(unit, world), "до точки ещё не дошли");

        assertEquals(targetX, unit.getTargetX());
        assertEquals(targetY, unit.getTargetY());
    }

    // Шаг — живой приказ: иначе юнит сделает один рывок и встанет до конца кулдауна решения.
    @Test
    public void randomStepIsPersistentOrder()
    {
        assertTrue(new CommandStepRandom().IsPersistentOrder());
    }

    // Проводка в сеть: выход 11 создаёт команду, панель и логи сети знают её имя.
    @Test
    public void commandThinkExposesRandomStepAsOutputEleven()
    {
        TestUnit unit = new TestUnit(OPEN_X, OPEN_Y);

        CommandUnit command = CommandThink.CreateCommand(11, unit, world);

        assertTrue(command instanceof CommandStepRandom, "выход 11 сети должен давать случайный шаг");
        assertEquals("Случайный шаг", CommandThink.GetCommandNames().get(11));
    }
}
