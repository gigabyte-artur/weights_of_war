package ru.gigabyteartur.weights_of_war.ui;

import com.badlogic.gdx.math.Rectangle;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ru.gigabyteartur.weights_of_war.HeadlessGdxTest;
import ru.gigabyteartur.weights_of_war.world.WorldScenario;
import ru.gigabyteartur.weights_of_war.world.WorldScenarios;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Окно выбора мира до старта: список миров, мгновенный выбор кликом
 * и автовыбор мира по умолчанию, если игрок молчит AUTO_SELECT_SECONDS.
 * Проверяется логика (Update/HandleClick) — отрисовка в тесты не входит.
 */
public class WorldSelectOverlayTest extends HeadlessGdxTest
{
    private static final int SCREEN_W = 1280;
    private static final int SCREEN_H = 720;

    private WorldSelectOverlay overlay;

    @BeforeEach
    public void setUp()
    {
        setScreenSize(SCREEN_W, SCREEN_H);
        overlay = new WorldSelectOverlay();
    }

    // Окно показывает все миры в порядке показа; CLI-идентификаторы Find
    // остаются рабочими для каждого из них.
    @Test
    public void overlayListsEveryWorldInDisplayOrder()
    {
        List<WorldScenario> worlds = WorldScenarios.All();
        assertEquals(List.of("duel", "duel-corners", "small", "large", "small-barbarians", "retreat", "legacy"),
                worlds.stream().map(WorldScenario::getId).collect(java.util.stream.Collectors.toList()));
        for (String id : List.of("duel", "duel-corners", "small", "large", "barbarians", "retreat", "legacy"))
        {
            assertNotNull(WorldScenarios.Find(id));
        }
        assertEquals(7, worlds.size());
    }

    // Дефолт по таймеру — small: до 10 секунд выбора нет, на 10-й секунде
    // окно закрывается выбранным «Небольшим миром».
    @Test
    public void silenceSelectsSmallWorldWhenTimerExpires()
    {
        assertTrue(overlay.IsOpen());
        assertNull(overlay.Update(WorldSelectOverlay.AUTO_SELECT_SECONDS - 0.1f));
        assertTrue(overlay.IsOpen());
        assertEquals(1, overlay.RemainingSeconds());

        WorldScenario timedOut = overlay.Update(0.2f);
        assertNotNull(timedOut);
        assertEquals("small", timedOut.getId());
        assertFalse(overlay.IsOpen());
        assertEquals(0, overlay.RemainingSeconds());
    }

    // Клик по карточке выбирает мир мгновенно — таймер больше не решает.
    @Test
    public void clickSelectsWorldImmediately()
    {
        Rectangle firstCard = overlay.GetCardBounds(0);
        WorldScenario chosen = overlay.HandleClick(firstCard.getX() + 10f, firstCard.getY() + 10f);
        assertNotNull(chosen);
        assertEquals("duel", chosen.getId());
        assertFalse(overlay.IsOpen());

        // Повторный клик по другой карточке не перетирает уже сделанный выбор.
        overlay.Update(0.1f);
        Rectangle lastCard = overlay.GetCardBounds(WorldScenarios.All().size() - 1);
        WorldScenario again = overlay.HandleClick(lastCard.getX() + 10f, lastCard.getY() + 10f);
        assertEquals("duel", again.getId());
    }

    // Клик мимо карточек (например, по затемнению вокруг панели) ничего не выбирает.
    @Test
    public void clickOutsideCardsKeepsWindowOpen()
    {
        assertNull(overlay.HandleClick(1f, 1f));
        assertTrue(overlay.IsOpen());
        assertNull(overlay.HandleClick(SCREEN_W - 1f, SCREEN_H - 1f));
        assertTrue(overlay.IsOpen());
    }

    // Карточки не пересекаются и лежат внутри экрана.
    @Test
    public void cardsFitScreenWithoutOverlap()
    {
        for (int i = 0; i < WorldScenarios.All().size(); i++)
        {
            Rectangle bounds = overlay.GetCardBounds(i);
            assertTrue(bounds.getX() >= 0f && bounds.getY() >= 0f);
            assertTrue(bounds.getX() + bounds.getWidth() <= SCREEN_W);
            assertTrue(bounds.getY() + bounds.getHeight() <= SCREEN_H);
            for (int j = i + 1; j < WorldScenarios.All().size(); j++)
            {
                assertFalse(bounds.overlaps(overlay.GetCardBounds(j)));
            }
        }
    }
}