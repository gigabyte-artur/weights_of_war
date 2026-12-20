package ru.gigabyteartur.weights_of_war.buildings;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ru.gigabyteartur.weights_of_war.Fraction;
import ru.gigabyteartur.weights_of_war.GameWorld;
import ru.gigabyteartur.weights_of_war.HeadlessGdxTest;
import ru.gigabyteartur.weights_of_war.PlacedObject;
import ru.gigabyteartur.weights_of_war.TextureCache;
import ru.gigabyteartur.weights_of_war.units.UnitSwordman;

import java.lang.reflect.Proxy;
import java.util.ArrayList;

import static org.junit.jupiter.api.Assertions.*;

// Отладочная отрисовка нейтральных зданий: круг зоны действия и пунктир к активной цели.
// Вне режима отладки на карте не должно появляться ничего — иначе разработчик видит
// «рабочую» картину там, где ждёт обычную игру.
public class NeutralBuildingDebugOverlayTest extends HeadlessGdxTest
{
    private static final float DT = 1f / 60f;
    // Квадрат крупнее любого спрайта (здания 80x80, юниты 25x25) — это круг радиуса.
    private static final float CIRCLE_MIN_SIZE = 100f;
    private final Fraction red = new Fraction("Red", Color.RED);
    private final Fraction blue = new Fraction("Blue", Color.BLUE);

    private boolean originalDebugMode;
    private GL20 originalGl;

    @BeforeEach
    public void stubGraphics()
    {
        originalDebugMode = GameWorld.getDebugMode();
        // No-op заглушка GL отвечает нулём на glGenBuffer, и SpriteBatch вспыхивает
        // «No buffer allocated!» — тот же приём, что в UnitTextureTest.
        originalGl = Gdx.gl;
        final GL20 delegate = originalGl;
        Gdx.gl = Gdx.gl20 = (GL20) Proxy.newProxyInstance(GL20.class.getClassLoader(),
                new Class<?>[]{GL20.class}, (proxy, method, args) ->
                {
                    if (method.getName().equals("glGenBuffer")) return 1;
                    return method.invoke(delegate, args);
                });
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
        // Вне режима отладки юнит рисует «прозрачную» копию спрайта
        // (BattleUnitCommon.getDrawTexture) — без заглушки TextureCache полез бы на диск.
        TextureCache.PutTexture("transparent/swordman.png", new Texture(1, 1, Pixmap.Format.RGBA8888));
    }

    @AfterEach
    public void restoreGlobalState()
    {
        GameWorld.setDebugMode(originalDebugMode);
        Gdx.gl = Gdx.gl20 = originalGl;
    }

    // Баллиста: круг = 2 * ATTACK_RANGE вокруг центра здания, пунктир = цель выстрела.
    @Test
    public void ballistaDrawsAttackRadiusAndTargetInDebugMode()
    {
        UnitSwordman enemy = enemyAt(200, 0, blue);
        BuildingBallista ballista = ballistaAt(0, 0);
        ballista.Capture(red);
        GameWorld world = worldOf(coreAt(0, 300, red), enemy, ballista);
        shootOnce(ballista, world);
        assertSame(enemy, ballista.getAttackTarget(), "выстрел зафиксировал цель");

        try (RecordingBatch batch = new RecordingBatch())
        {
            GameWorld.setDebugMode(false);
            world.Show(batch);
            assertFalse(hasCircleCenteredAt(batch, 40f, 40f), "вне отладки круг не рисуется");
            assertEquals(0, batch.dashes.size(), "вне отладки линия к цели не рисуется");

            batch.reset();
            GameWorld.setDebugMode(true);
            world.Show(batch);
            assertTrue(hasCircle(batch, 40f - BuildingBallista.ATTACK_RANGE,
                            40f - BuildingBallista.ATTACK_RANGE, BuildingBallista.ATTACK_RANGE * 2f),
                    "круг радиуса атаки по центру баллисты");
            assertTrue(batch.dashes.size() > 0, "пунктир к цели выстрела");
        }
    }

    // Нейтральная баллиста не стреляет (BuildingBallista.Update), поэтому на карте виден
    // только будущий радиус обстрела — линия намекнула бы на работающее орудие.
    @Test
    public void neutralBallistaDrawsRadiusWithoutTargetLine()
    {
        UnitSwordman enemy = enemyAt(200, 0, blue);
        BuildingBallista ballista = ballistaAt(0, 0);
        GameWorld world = worldOf(coreAt(0, 300, red), enemy, ballista);
        shootOnce(ballista, world);
        assertNull(ballista.getAttackTarget(), "нейтральное орудие цели не держит");

        try (RecordingBatch batch = new RecordingBatch())
        {
            GameWorld.setDebugMode(true);
            world.Show(batch);
            assertTrue(hasCircle(batch, 40f - BuildingBallista.ATTACK_RANGE,
                    40f - BuildingBallista.ATTACK_RANGE, BuildingBallista.ATTACK_RANGE * 2f));
            assertEquals(0, batch.dashes.size(), "цели нет — линии нет");
        }
    }

    // Колодец показывает радиус лечения и кого именно держит в канале.
    @Test
    public void lifeWellDrawsHealRadiusAndChannelTarget()
    {
        UnitSwordman ally = woundedAllyAt(100, 0, red, 40);
        BuildingLifeWell well = wellAt(120, 0);
        well.Capture(red);
        GameWorld world = worldOf(coreAt(0, 300, red), ally, well);
        world.setGameSpeed(6f);
        for (int tick = 0; tick < 3; tick++)
        {
            well.Update(world);
        }
        assertSame(ally, well.getHealTarget(), "канал держит раненого союзника");

        try (RecordingBatch batch = new RecordingBatch())
        {
            GameWorld.setDebugMode(false);
            world.Show(batch);
            assertFalse(hasCircleCenteredAt(batch, 160f, 40f), "вне отладки круг не рисуется");
            assertEquals(0, batch.dashes.size(), "вне отладки канал не рисуется");

            batch.reset();
            GameWorld.setDebugMode(true);
            world.Show(batch);
            assertTrue(hasCircle(batch, 160f - BuildingLifeWell.HEAL_RANGE,
                            40f - BuildingLifeWell.HEAL_RANGE, BuildingLifeWell.HEAL_RANGE * 2f),
                    "круг радиуса лечения по центру колодца");
            assertTrue(batch.dashes.size() > 0, "пунктир к лечащемуся юниту");
        }
    }

    // У шахты радиуса действия нет: её цель — ядро, которому течёт золото. Разрушенное или
    // отсутствующее ядро линии не даёт (GoldEconomy: начислений нет). Единственный круг на
    // шахте — обзор владельца, а не зона влияния.
    @Test
    public void goldMineDrawsLineToOwningCoreAndOnlyVisionCircle()
    {
        BuildingGoldMine mine = mineAt(400, 400);
        mine.Capture(red);
        GameWorld world = worldOf(coreAt(0, 300, red), mine);

        try (RecordingBatch batch = new RecordingBatch())
        {
            GameWorld.setDebugMode(true);
            world.Show(batch);
            ArrayList<float[]> atMine = circlesCenteredAt(batch, 440f, 440f);
            assertEquals(1, atMine.size(), "у шахты нет зоны действия");
            assertEquals(BuildingCapturableNeutral.CAPTURED_SIGHT_RANGE * 2f, atMine.get(0)[2], 0.01f);
            assertTrue(batch.dashes.size() > 0, "золото течёт к ядру владельца");
        }
    }

    @Test
    public void neutralGoldMineHasNoTargetAtAll()
    {
        BuildingGoldMine mine = mineAt(400, 400);
        GameWorld world = worldOf(coreAt(0, 300, red), mine);

        try (RecordingBatch batch = new RecordingBatch())
        {
            GameWorld.setDebugMode(true);
            world.Show(batch);
            assertFalse(hasCircleCenteredAt(batch, 440f, 440f));
            assertEquals(0, batch.dashes.size(), "нейтральная шахта никого не кормит");
        }
    }

    // Пунктир рисуется только уникальным вызовом SpriteBatch, поэтому линия мёртвой цели
    // проверяется через сам помощник: после смерти цели рисования нет.
    @Test
    public void targetLineIgnoresDeadTarget()
    {
        UnitSwordman enemy = enemyAt(200, 0, blue);
        BuildingBallista ballista = ballistaAt(0, 0);
        ballista.Capture(red);
        GameWorld world = worldOf(coreAt(0, 300, red), enemy, ballista);
        shootOnce(ballista, world);
        enemy.setHealth(0);

        try (RecordingBatch batch = new RecordingBatch())
        {
            GameWorld.setDebugMode(true);
            world.Show(batch);
            assertEquals(0, batch.dashes.size(), "мёртвая цель линии не получает");
            assertTrue(hasCircle(batch, 40f - BuildingBallista.ATTACK_RANGE,
                    40f - BuildingBallista.ATTACK_RANGE, BuildingBallista.ATTACK_RANGE * 2f),
                    "зона остаётся — она свойство здания, а не цели");
        }
    }

    // Обзор владельца рисуется той же заливкой, что и круг обзора юнита: «видимость» на
    // карте должна читаться одним знаком, а не двумя похожими. Нейтральное здание обзора
    // не имеет (CapturedBuildingVisionTest), поэтому и круга нет.
    @Test
    public void capturedBuildingDrawsVisionCircleWithUnitVisibilityFill()
    {
        UnitSwordman scout = enemyAt(300, 600, red);
        BuildingBallista ballista = ballistaAt(0, 0);
        ballista.Capture(red);
        GameWorld world = worldOf(coreAt(0, 300, red), scout, ballista);
        int vision = BuildingCapturableNeutral.CAPTURED_SIGHT_RANGE;

        try (RecordingBatch batch = new RecordingBatch())
        {
            GameWorld.setDebugMode(true);
            world.Show(batch);

            float[] unitFill = circleColor(batch, 312.5f, 612.5f, UnitSwordman.DEFAULT_SIGHT_RANGE * 2f);
            float[] buildingFill = circleColor(batch, 40f, 40f, vision * 2f);
            assertNotNull(unitFill, "круг обзора юнита нарисован");
            assertNotNull(buildingFill, "круг обзора захваченного здания нарисован");
            assertArrayEquals(unitFill, buildingFill, 0.0001f,
                    "обзор здания залит так же, как обзор юнита");

            batch.reset();
            GameWorld.setDebugMode(false);
            world.Show(batch);
            assertNull(circleColor(batch, 40f, 40f, vision * 2f), "вне отладки круг обзора не рисуется");
        }
    }

    @Test
    public void neutralBuildingDrawsNoVisionCircle()
    {
        BuildingBallista ballista = ballistaAt(0, 0);
        GameWorld world = worldOf(coreAt(0, 300, red), ballista);

        try (RecordingBatch batch = new RecordingBatch())
        {
            GameWorld.setDebugMode(true);
            world.Show(batch);
            assertEquals(0, ballista.getSightRange(), "нейтральное здание слепо");
            assertNull(circleColor(batch, 40f, 40f,
                    BuildingCapturableNeutral.CAPTURED_SIGHT_RANGE * 2f),
                    "обзора нет — круга нет");
            assertTrue(hasCircle(batch, 40f - BuildingBallista.ATTACK_RANGE,
                    40f - BuildingBallista.ATTACK_RANGE, BuildingBallista.ATTACK_RANGE * 2f),
                    "зона обстрела остаётся — она свойство здания, а не владельца");
        }
    }

    // Один выстрел: 11 тиков скорости 6 — это чуть больше игровой секунды ATTACK_INTERVAL.
    private void shootOnce(BuildingBallista ballista, GameWorld world)
    {
        world.setGameSpeed(6f);
        for (int tick = 0; tick < 11; tick++)
        {
            ballista.Update(world);
        }
    }

    private boolean hasCircle(RecordingBatch batch, float x, float y, float diameter)
    {
        for (float[] circle : batch.circles)
        {
            if (Math.abs(circle[0] - x) < 0.01f && Math.abs(circle[1] - y) < 0.01f
                    && Math.abs(circle[2] - diameter) < 0.01f)
            {
                return true;
            }
        }
        return false;
    }

    // Любой круг радиуса вокруг точки: спрайт здания рисуется в углу, а не вокруг центра,
    // поэтому попадание сюда возможно только для отладочной зоны.
    private boolean hasCircleCenteredAt(RecordingBatch batch, float centerX, float centerY)
    {
        for (float[] circle : batch.circles)
        {
            if (Math.abs(circle[0] + circle[2] / 2f - centerX) < 0.01f
                    && Math.abs(circle[1] + circle[2] / 2f - centerY) < 0.01f)
            {
                return true;
            }
        }
        return false;
    }

    // Все круги радиуса вокруг точки: спрайт здания рисуется в углу, а не вокруг центра,
    // поэтому попасть сюда может только отладочная зона.
    private ArrayList<float[]> circlesCenteredAt(RecordingBatch batch, float centerX, float centerY)
    {
        ArrayList<float[]> found = new ArrayList<>();
        for (float[] circle : batch.circles)
        {
            if (Math.abs(circle[0] + circle[2] / 2f - centerX) < 0.01f
                    && Math.abs(circle[1] + circle[2] / 2f - centerY) < 0.01f)
            {
                found.add(circle);
            }
        }
        return found;
    }

    // Цвет заливки круга заданного диаметра вокруг точки (null, такого круга нет).
    private float[] circleColor(RecordingBatch batch, float centerX, float centerY, float diameter)
    {
        for (float[] circle : batch.circles)
        {
            if (Math.abs(circle[0] + circle[2] / 2f - centerX) < 0.01f
                    && Math.abs(circle[1] + circle[2] / 2f - centerY) < 0.01f
                    && Math.abs(circle[2] - diameter) < 0.01f)
            {
                return new float[]{circle[4], circle[5], circle[6], circle[7]};
            }
        }
        return null;
    }

    private UnitSwordman enemyAt(int x, int y, Fraction fraction)
    {
        UnitSwordman enemy = new UnitSwordman(x, y);
        enemy.setFraction(fraction);
        enemy.setHealth(100);
        return enemy;
    }

    private UnitSwordman woundedAllyAt(int x, int y, Fraction fraction, int health)
    {
        UnitSwordman ally = new UnitSwordman(x, y);
        ally.setFraction(fraction);
        ally.setHealth(health);
        return ally;
    }

    private BuildingBallista ballistaAt(int x, int y)
    {
        BuildingBallista ballista = new BuildingBallista(x, y);
        ballista.setFraction(GameWorld.NEUTRAL_FRACTION);
        return ballista;
    }

    private BuildingLifeWell wellAt(int x, int y)
    {
        BuildingLifeWell well = new BuildingLifeWell(x, y);
        well.setFraction(GameWorld.NEUTRAL_FRACTION);
        return well;
    }

    private BuildingGoldMine mineAt(int x, int y)
    {
        BuildingGoldMine mine = new BuildingGoldMine(x, y);
        mine.setFraction(GameWorld.NEUTRAL_FRACTION);
        return mine;
    }

    private BuildingCore coreAt(int x, int y, Fraction fraction)
    {
        BuildingCore core = new BuildingCore(x, y);
        core.setFraction(fraction);
        return core;
    }

    private GameWorld worldOf(PlacedObject... objects)
    {
        GameWorld world = new GameWorld();
        world.setGameSpeed(1f);
        for (PlacedObject object : objects)
        {
            world.AddUnit(object);
        }
        world.UpdateFogOfWar();
        return world;
    }

    // Записывает только те вызовы отрисовки, которыми пользуется отладочный слой:
    // квадратные заливки (круги радиуса) и повёрнутые штрихи (пунктир к цели).
    private static class RecordingBatch extends SpriteBatch implements AutoCloseable
    {
        private final ArrayList<float[]> circles = new ArrayList<>();
        private final ArrayList<float[]> dashes = new ArrayList<>();
        private final ShaderProgram shader;

        RecordingBatch()
        {
            this(new ShaderProgram("", ""));
        }

        private RecordingBatch(ShaderProgram shader)
        {
            super(100, shader);
            this.shader = shader;
        }

        private void reset()
        {
            circles.clear();
            dashes.clear();
        }

        @Override
        public void draw(Texture texture, float x, float y, float width, float height)
        {
            if (width >= CIRCLE_MIN_SIZE && width == height)
            {
                Color color = getColor();
                circles.add(new float[]{x, y, width, height,
                        color.r, color.g, color.b, color.a});
            }
        }

        @Override
        public void draw(Texture texture, float x, float y, float originX, float originY, float width, float height,
                         float scaleX, float scaleY, float rotation, int srcX, int srcY, int srcWidth, int srcHeight,
                         boolean flipX, boolean flipY)
        {
            dashes.add(new float[]{x, y, width, height, rotation});
        }

        @Override
        public void draw(Texture texture, float[] vertices, int offset, int count)
        {
        }

        @Override
        public void close()
        {
            dispose();
            shader.dispose();
        }
    }
}
