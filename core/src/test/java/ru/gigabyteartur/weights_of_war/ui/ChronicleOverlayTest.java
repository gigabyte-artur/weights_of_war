package ru.gigabyteartur.weights_of_war.ui;

import com.badlogic.gdx.Input;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.utils.viewport.FitViewport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ru.gigabyteartur.weights_of_war.Fraction;
import ru.gigabyteartur.weights_of_war.GameWorld;
import ru.gigabyteartur.weights_of_war.HeadlessGdxTest;
import ru.gigabyteartur.weights_of_war.RtsCameraController;
import ru.gigabyteartur.weights_of_war.buildings.BuildingCore;
import ru.gigabyteartur.weights_of_war.buildings.BuildingGoldMine;
import ru.gigabyteartur.weights_of_war.chronicle.ChronicleEvent;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Летопись на экране: тосты о свежих событиях поверх арены и окно со всей лентой.
 * Проверяется та часть оверлея, что видит игрок руками — сколько тостов живёт,
 * куда попадает клик и чем закрывается окно.
 */
public class ChronicleOverlayTest extends HeadlessGdxTest
{
    private static final int SCREEN_W = 1280;
    private static final int SCREEN_H = 720;

    private final Fraction red = new Fraction("Red", Color.RED, null);
    private GameWorld world;
    private BuildingGoldMine mine;
    private ChronicleOverlay overlay;

    @BeforeEach
    public void setUp()
    {
        setScreenSize(SCREEN_W, SCREEN_H);
        OrthographicCamera camera = new OrthographicCamera();
        FitViewport viewport = new FitViewport(SCREEN_W, SCREEN_H, camera);
        RtsCameraController controller = new RtsCameraController(camera, viewport);

        world = new GameWorld();
        world.setGameSpeed(60f);
        world.AddUnit(coreAt(400, 400, red));
        world.AddUnit(coreAt(2600, 2600, new Fraction("Blue", Color.BLUE, null)));
        mine = new BuildingGoldMine(1400, 1400);
        mine.setFraction(GameWorld.NEUTRAL_FRACTION);
        world.AddUnit(mine);
        world.UpdateFogOfWar();
        overlay = new ChronicleOverlay(world, controller);
    }

    private BuildingCore coreAt(int x, int y, Fraction fraction)
    {
        BuildingCore core = new BuildingCore(x, y);
        core.setFraction(fraction);
        return core;
    }

    // Свежее событие всплывает над ареной и гаснет само: игрок не должен отрывать
    // взгляд от боя, чтобы узнать, что шахта сменила флаг.
    @Test
    public void newEventRaisesToastThatFadesOut()
    {
        world.Update();
        overlay.Update(0.016f);
        assertEquals(0, overlay.GetToastCount(), "начало боя — не событие для тоста");

        mine.Capture(red);
        world.Update();
        overlay.Update(0.016f);

        assertEquals(1, overlay.GetToastCount());
        overlay.Update(ChronicleOverlay.TOAST_LIFE + 0.1f);
        assertEquals(0, overlay.GetToastCount(), "тост живёт отведённое время и гаснет");
    }

    // Их не больше трёх, и самые новые: пять событий за кадр — это стена текста,
    // в которой как раз и теряется то, что случилось последним.
    @Test
    public void toastStackKeepsOnlyNewestEvents()
    {
        world.Update();
        Fraction other = new Fraction("Other", Color.GREEN, null);
        for (int step = 0; step < ChronicleOverlay.MAX_TOASTS + 2; step++)
        {
            mine.Capture(step % 2 == 0 ? red : other);
            world.Update();
            overlay.Update(0.016f);
        }

        assertEquals(ChronicleOverlay.MAX_TOASTS, overlay.GetToastCount());
    }

    // Открытое окно переключается кнопкой: игрок зовёт ленту, когда она нужна,
    // и убирает её, когда вернулся в бой.
    @Test
    public void toggleOpensAndClosesTheWindow()
    {
        assertFalse(overlay.IsOpen());

        overlay.Toggle();
        assertTrue(overlay.IsOpen());

        overlay.Toggle();
        assertFalse(overlay.IsOpen());
    }

    // Клик по строке даёт событие, на котором стоит camera.centerOn: иначе «куда
    // именно» из летописи не узнать, и строка остаётся просто подписью.
    @Test
    public void rowInsideListReturnsItsEvent()
    {
        world.Update();
        mine.Capture(red);
        world.Update();
        overlay.Update(0.016f);
        overlay.Toggle();

        Rectangle list = overlay.GetListBounds();
        ChronicleEvent event = overlay.EventAt(list.x + list.width / 2f,
                list.y + list.height - ChronicleOverlay.ROW_HEIGHT / 2f);

        assertNotNull(event);
        assertEquals(ChronicleEvent.Kind.BUILDING_CAPTURED, event.GetKind());
    }

    // Клик по крестику закрывает окно: игрок ищет значок, а не помнит Esc, и
    // «закрыть мышью» обязано срабатывать в том квадратике, который нарисован.
    @Test
    public void clickOnCloseMarkClosesWindow()
    {
        overlay.Toggle();
        assertTrue(overlay.IsOpen());

        Rectangle close = overlay.GetCloseBounds();
        assertTrue(overlay.HandleClick(close.x + close.width / 2f, close.y + close.height / 2f));
        assertFalse(overlay.IsOpen());
    }

    // Мимо окна — не клик по летописи: иначе оверлей перехватывал бы выбор отряда.
    @Test
    public void clickOutsideWindowReturnsNothing()
    {
        overlay.Toggle();

        assertNull(overlay.EventAt(0f, 0f));
        assertNull(overlay.EventAt((float) SCREEN_W, (float) SCREEN_H));
    }

    // Esc за закрытое окно не тратится: иначе он перестал бы выходить из игры.
    @Test
    public void escapeClosesWindowAndConsumesKeyOnlyWhenOpen()
    {
        assertFalse(overlay.HandleKey(Input.Keys.ESCAPE), "закрытое окно не съедает Esc");

        overlay.Toggle();
        assertTrue(overlay.HandleKey(Input.Keys.ESCAPE));
        assertFalse(overlay.IsOpen());
    }

    // Итог боя показывается сам: лента нужна ровно тогда, когда смотреть уже не на
    // что, и задержка даёт досмотреть последний бой, а не вырывает экран из рук.
    @Test
    public void gameOverOpensWindowAfterShortDelay()
    {
        overlay.OnGameOver();
        overlay.Update(ChronicleOverlay.AUTO_SHOW_DELAY - 0.05f);
        assertFalse(overlay.IsOpen(), "окно не выпрыгивает мгновенно");

        overlay.Update(0.1f);
        assertTrue(overlay.IsOpen());
    }
}
