package ru.gigabyteartur.weights_of_war.commands;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ru.gigabyteartur.weights_of_war.BattleObject;
import ru.gigabyteartur.weights_of_war.Fraction;
import ru.gigabyteartur.weights_of_war.GameWorld;
import ru.gigabyteartur.weights_of_war.HeadlessGdxTest;
import ru.gigabyteartur.weights_of_war.testutil.TestBuilding;
import ru.gigabyteartur.weights_of_war.testutil.TestUnit;

import java.util.HashSet;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

// Команда «Выбирает случайного союзника»: цель из союзников в радиусе обзора
// и место в реестре команд сети (выход 12).
public class CommandSelectRandomAllyTest extends HeadlessGdxTest
{
    private final Fraction red = new Fraction("Red", null);
    private final Fraction blue = new Fraction("Blue", null);

    private GameWorld world;

    @BeforeEach
    public void setUp()
    {
        world = new GameWorld();
    }

    // Наблюдатель с радиусом обзора 1000: ядра и башни мира ему не мешают.
    private TestUnit Observer()
    {
        TestUnit unit = new TestUnit(1000, 1000);
        unit.setFraction(red);
        unit.setSightRange(1000);
        world.AddUnit(unit);
        return unit;
    }

    private TestUnit Ally(int x, int y)
    {
        TestUnit unit = new TestUnit(x, y);
        unit.setFraction(red);
        world.AddUnit(unit);
        return unit;
    }

    // Целью становится один из союзников в радиусе, и точка прицела совпадает с его позицией.
    @Test
    public void executeSelectsAllyAndAimsAtIt()
    {
        TestUnit observer = Observer();
        TestUnit ally = Ally(1010, 1000);

        assertTrue(new CommandSelectRandomAlly(new Random(1)).Execute(observer, world));

        assertSame(ally, observer.getTargetObject(), "целью должен стать союзник в радиусе обзора");
        assertEquals(ally.getX(), observer.getTargetX());
        assertEquals(ally.getY(), observer.getTargetY());
    }

    // Выбор ведом не захардкоженным индексом: по мере продвижения состояния
    // случайности выбираются все союзники.
    //
    // Random создаётся ОДИН на весь прогон. Свежий Random с малым семенем для
    // nextInt(2) вырождён: java.util.Random отдаёт один и тот же первый выход
    // (замер: семена 0..1999 дают nextInt(2)=1 каждый), поэтому «новый Random на
    // итерацию» здесь ничего не доказывал бы — выбор всегда падал бы на последний индекс.
    @Test
    public void executeDoesNotAlwaysPickTheSameAlly()
    {
        TestUnit observer = Observer();
        TestUnit first = Ally(1010, 1000);
        TestUnit second = Ally(990, 1000);

        CommandSelectRandomAlly command = new CommandSelectRandomAlly(new Random(0));
        Set<BattleObject> chosen = new HashSet<BattleObject>();
        for (int draw = 0; draw < 20; draw++)
        {
            command.Execute(observer, world);
            chosen.add(observer.getTargetObject());
        }

        assertTrue(chosen.contains(first), "первый союзник ни разу не выбран — выбор не случайный");
        assertTrue(chosen.contains(second), "второй союзник ни разу не выбран — выбор не случайный");
    }

    // Союзников нет: команда завершается и цель не тронута — юнит не получает мусора в прицел.
    @Test
    public void executeWithoutAlliesCompletesAndLeavesTargetUntouched()
    {
        TestUnit observer = Observer();
        TestUnit enemy = new TestUnit(1005, 1000);
        enemy.setFraction(blue);
        world.AddUnit(enemy);
        observer.setTarget(7, 7);

        assertTrue(new CommandSelectRandomAlly(new Random(3)).Execute(observer, world),
                "без союзников команда должна завершиться");
        assertNull(observer.getTargetObject(), "цель не должна появляться из врага");
        assertEquals(7, observer.getTargetX());
        assertEquals(7, observer.getTargetY());
    }

    // Ни враг, ни своё здание целью не становятся — только союзный юнит.
    @Test
    public void executeNeverSelectsEnemyOrBuilding()
    {
        for (long seed = 0; seed < 20; seed++)
        {
            // Мир на каждый сев отдельный: в списке кандидатов всегда ровно один союзник,
            // иначе наблюдатели предыдущих итераций накопились бы своими и проверка
            // «ни враг, ни здание» перестала бы что-либо ловить.
            GameWorld fresh = new GameWorld();
            TestUnit observer = new TestUnit(1000, 1000);
            observer.setFraction(red);
            observer.setSightRange(1000);
            fresh.AddUnit(observer);

            TestUnit ally = new TestUnit(1010, 1000);
            ally.setFraction(red);
            fresh.AddUnit(ally);

            TestUnit enemy = new TestUnit(1005, 1000);
            enemy.setFraction(blue);
            fresh.AddUnit(enemy);

            TestBuilding ownBuilding = new TestBuilding(1002, 1000);
            ownBuilding.setFraction(red);
            fresh.AddUnit(ownBuilding);

            new CommandSelectRandomAlly(new Random(seed)).Execute(observer, fresh);

            assertSame(ally, observer.getTargetObject(),
                    "seed " + seed + ": целью стал не союзный юнит");
        }
    }

    // Команда разовая: иначе юнит «обязался» бы выбирать цель на десять секунд приказом.
    @Test
    public void randomAllyIsNotPersistentOrder()
    {
        assertFalse(new CommandSelectRandomAlly().IsPersistentOrder());
    }

    // Проводка в сеть: выход 12 создаёт эту команду, и имя на выходе 12 — её название.
    @Test
    public void commandThinkExposesRandomAllyAsOutputTwelve()
    {
        TestUnit observer = Observer();

        CommandUnit command = CommandThink.CreateCommand(12, observer, world);

        assertTrue(command instanceof CommandSelectRandomAlly, "выход 12 сети должен выбирать случайного союзника");
        assertEquals("Выбирает случайного союзника", CommandThink.GetCommandNames().get(12));
    }
}