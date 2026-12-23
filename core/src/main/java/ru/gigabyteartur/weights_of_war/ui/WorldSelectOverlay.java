package ru.gigabyteartur.weights_of_war.ui;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.math.Rectangle;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import ru.gigabyteartur.weights_of_war.world.WorldScenario;
import ru.gigabyteartur.weights_of_war.world.WorldScenarios;

// Всплывающее окно выбора мира (правил) до старта боя. Открывается, когда мир
// не задан явно; клик по карточке запускает симуляцию мгновенно, а по истечении
// AUTO_SELECT_SECONDS без выбора автоматически берётся DEFAULT_ID.
//
// Логика (таймер, выбор, хит-боксы) не зависит от отрисовки: тесты проверяют
// Update/HandleClick без Graphics, Show рисует теми же процедурными виджетами,
// что и остальной UI.
public class WorldSelectOverlay
{
    public static final float AUTO_SELECT_SECONDS = 10f;
    public static final String DEFAULT_ID = "small";

    private static final int CARD_COLUMNS = 3;
    private static final int CARD_ROWS = 3;
    private static final float CARD_GAP = 16f;
    private static final float PANEL_PADDING = 28f;
    private static final float PANEL_TOP_RESERVE = 120f;    // заголовок + подпись
    private static final Color BACKDROP = new Color(0f, 0f, 0f, 0.78f);

    // Короткие описания правил мира: имя пресета само по себе не отвечает на
    // «чем этот мир отличается от соседнего».
    private static final Map<String, String> DESCRIPTIONS = Descriptions();

    private final List<WorldScenario> worlds = WorldScenarios.All();
    private final List<Rectangle> cardBounds = new ArrayList<>();
    private final List<String> cardDescriptions = new ArrayList<>();
    private float elapsedSeconds;
    private WorldScenario selected;
    private int laidOutWidth = -1;
    private int laidOutHeight = -1;

    public WorldSelectOverlay()
    {
        for (WorldScenario world : worlds)
        {
            cardBounds.add(new Rectangle());
            String description = DESCRIPTIONS.get(world.getId());
            if (description == null)
            {
                description = "";
            }
            cardDescriptions.add(description);
        }
    }

    // Пока выбор не сделан, окно открыто.
    public boolean IsOpen()
    {
        return selected == null;
    }

    // Продвигает отсчёт; по его концу возвращает мир по умолчанию (иначе null).
    public WorldScenario Update(float delta)
    {
        if (selected == null)
        {
            elapsedSeconds += delta;
            if (elapsedSeconds >= AUTO_SELECT_SECONDS)
            {
                selected = FindById(DEFAULT_ID);
            }
        }
        return selected;
    }

    // Клик в экранных координатах (y снизу вверх, как у ChronicleOverlay.HandleClick).
    // Возвращает выбранный мир или null, если клик мимо карточек.
    public WorldScenario HandleClick(float x, float y)
    {
        Layout();
        if (selected == null)
        {
            for (int i = 0; i < cardBounds.size(); i++)
            {
                if (cardBounds.get(i).contains(x, y))
                {
                    selected = worlds.get(i);
                }
            }
        }
        return selected;
    }

    // Целых секунд до автовыбора (для подписи отсчёта).
    public int RemainingSeconds()
    {
        int remaining = (int) Math.ceil(AUTO_SELECT_SECONDS - elapsedSeconds);
        if (remaining < 0)
        {
            remaining = 0;
        }
        return remaining;
    }

    // Хит-бокс карточки мира — для тестов раскладки (тот же пакет).
    Rectangle GetCardBounds(int index)
    {
        Layout();
        return new Rectangle(cardBounds.get(index));
    }

    public void Show(SpriteBatch batch)
    {
        Layout();
        float screenWidth = Gdx.graphics.getWidth();
        float screenHeight = Gdx.graphics.getHeight();

        batch.setColor(BACKDROP);
        batch.draw(UiTheme.pixel(), 0, 0, screenWidth, screenHeight);
        batch.setColor(Color.WHITE);

        float panelX = (screenWidth - panelWidth()) / 2f;
        float panelY = (screenHeight - panelHeight()) / 2f;
        UiWidgets.card(batch, panelX, panelY, panelWidth(), panelHeight());

        BitmapFont titleFont = GameFonts.title();
        BitmapFont bodyFont = GameFonts.body();
        BitmapFont smallFont = GameFonts.small();

        UiWidgets.sectionTitle(batch, titleFont, panelX + PANEL_PADDING,
                panelY + panelHeight() - PANEL_PADDING, "Выбор мира", UiTheme.ACCENT);
        smallFont.setColor(UiTheme.LABEL);
        smallFont.draw(batch, "Симуляция пройдёт по выбранному миру",
                panelX + PANEL_PADDING, panelY + panelHeight() - PANEL_PADDING - titleFont.getLineHeight() - 8f);

        DrawCards(batch, bodyFont, smallFont);

        titleFont.setColor(Color.WHITE);
        bodyFont.setColor(Color.WHITE);
        smallFont.setColor(Color.WHITE);
    }

    private void DrawCards(SpriteBatch batch, BitmapFont bodyFont, BitmapFont smallFont)
    {
        for (int i = 0; i < worlds.size(); i++)
        {
            WorldScenario world = worlds.get(i);
            Rectangle bounds = cardBounds.get(i);
            boolean hovered = bounds.contains(Gdx.input.getX(), Gdx.graphics.getHeight() - Gdx.input.getY());
            boolean isDefault = world.getId().equals(DEFAULT_ID);

            Color fill = UiTheme.BTN;
            if (hovered)
            {
                fill = UiTheme.BTN_HOVER;
            }
            Color border = UiTheme.EDGE_SOFT;
            if (hovered || isDefault)
            {
                border = UiTheme.ACCENT;
            }
            UiTheme.card(batch, bounds.x, bounds.y, bounds.width, bounds.height, fill, border, 7, 1);

            String name = world.getName();
            if (isDefault)
            {
                name = name + " (по умолчанию)";
            }
            bodyFont.setColor(UiTheme.TITLE);
            bodyFont.draw(batch, UiWidgets.fitText(bodyFont, name, bounds.width - 24f),
                    bounds.x + 14f, bounds.y + bounds.height - 14f);

            // В карточке мира по умолчанию под описанием идёт полоса остатка
            // времени до автовыбора: описание поднято выше, чтобы текст не
            // перекрывал полосу. У остальных карточек полосы нет.
            float descriptionY = bounds.y + 16f;
            if (isDefault)
            {
                float barTop = bounds.y + 8f + 6f;
                descriptionY = barTop + smallFont.getLineHeight() + 4f;
            }
            smallFont.setColor(UiTheme.LABEL);
            smallFont.draw(batch, UiWidgets.fitText(smallFont, cardDescriptions.get(i), bounds.width - 24f),
                    bounds.x + 14f, descriptionY);
            if (isDefault)
            {
                float ratio = Math.max(0f, (AUTO_SELECT_SECONDS - elapsedSeconds) / AUTO_SELECT_SECONDS);
                UiWidgets.bar(batch, bounds.x + 14f, bounds.y + 8f, bounds.width - 28f, 6f,
                        ratio, UiTheme.ACCENT);
            }
        }
    }

    // Раскладка карточек пересчитывается при смене размера окна.
    private void Layout()
    {
        int width = Gdx.graphics.getWidth();
        int height = Gdx.graphics.getHeight();
        if (width == laidOutWidth && height == laidOutHeight)
        {
            return;
        }
        laidOutWidth = width;
        laidOutHeight = height;

        float areaWidth = panelWidth() - PANEL_PADDING * 2f;
        float areaHeight = panelHeight() - PANEL_TOP_RESERVE;
        float cardWidth = (areaWidth - CARD_GAP * (CARD_COLUMNS - 1)) / CARD_COLUMNS;
        float cardHeight = (areaHeight - CARD_GAP * (CARD_ROWS - 1)) / CARD_ROWS;
        float panelX = (width - panelWidth()) / 2f;
        float panelY = (height - panelHeight()) / 2f;

        for (int i = 0; i < cardBounds.size(); i++)
        {
            int column = i % CARD_COLUMNS;
            int row = i / CARD_COLUMNS;
            float x = panelX + PANEL_PADDING + column * (cardWidth + CARD_GAP);
            // строка 0 — верхняя: y считается сверху вниз панели
            float y = panelY + panelHeight() - PANEL_TOP_RESERVE - (row + 1) * cardHeight - row * CARD_GAP;
            cardBounds.get(i).set(x, y, cardWidth, cardHeight);
        }
    }

    private float panelWidth()
    {
        float available = Gdx.graphics.getWidth() - 80f;
        if (available < 640f)
        {
            available = 640f;
        }
        if (available < 1160f)
        {
            return available;
        }
        return 1160f;
    }

    private float panelHeight()
    {
        float available = Gdx.graphics.getHeight() - 60f;
        if (available < 420f)
        {
            available = 420f;
        }
        if (available < 560f)
        {
            return available;
        }
        return 560f;
    }

    private WorldScenario FindById(String id)
    {
        WorldScenario found = null;
        for (WorldScenario world : worlds)
        {
            if (world.getId().equals(id))
            {
                found = world;
            }
        }
        return found;
    }

    private static Map<String, String> Descriptions()
    {
        Map<String, String> descriptions = new HashMap<>();
        descriptions.put("duel", "Двое на двоих: без башен, варваров и нейтралов");
        descriptions.put("duel-corners", "Двое в углах карты 4000×4000, с башнями фракций");
        descriptions.put("small", "Четыре ядра, случайные позиции, стандартные правила");
        descriptions.put("large", "Десять ядер — все фракции с командами");
        descriptions.put("small-barbarians", "Четыре ядра плюс лагеря варваров");
        descriptions.put("retreat", "Экспериментальный стенд отступления");
        descriptions.put("legacy", "Четыре фракции по углам карты, без команд");
        return descriptions;
    }
}