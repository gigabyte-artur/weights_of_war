package ru.gigabyteartur.weights_of_war.ui;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.math.Intersector;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.math.Rectangle;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Locale;
import ru.gigabyteartur.weights_of_war.BattleObject;
import ru.gigabyteartur.weights_of_war.GameWorld;
import ru.gigabyteartur.weights_of_war.Sensors.SensorCommon;
import ru.gigabyteartur.weights_of_war.commands.CommandThink;
import ru.gigabyteartur.weights_of_war.neuro_net.Axon;
import ru.gigabyteartur.weights_of_war.neuro_net.Layer;
import ru.gigabyteartur.weights_of_war.neuro_net.NeuroNet;
import ru.gigabyteartur.weights_of_war.neuro_net.Neuron;
import ru.gigabyteartur.weights_of_war.units.BattleUnitCommon;
import ru.gigabyteartur.weights_of_war.units.UnitPriest;

public class NeuroNetOverlay
{
    private static final double WEAK_SIGNAL_LIMIT = 0.3;
    private static final float WEAK_TOGGLE_WIDTH = 190f;
    private static final float WEAK_TOGGLE_HEIGHT = 28f;
    private final Rectangle windowBounds = new Rectangle();
    private final Rectangle graphBounds = new Rectangle();
    private final Rectangle closeBounds = new Rectangle();
    private final Rectangle weakToggleBounds = new Rectangle();
    private boolean hideWeak;
    private final ArrayList<Node> nodes = new ArrayList<>();
    private final ArrayList<Edge> edges = new ArrayList<>();
    private final IdentityHashMap<Neuron, Node> nodeByNeuron = new IdentityHashMap<>();
    private final ArrayList<String> layerNames = new ArrayList<>();
    private final Color color = new Color();
    private BattleUnitCommon unit;
    private NeuroNet network;
    private boolean open;
    private int screenWidth = -1;
    private int screenHeight = -1;

    public static boolean IsAvailable(BattleObject selected)
    {
        if (!(selected instanceof BattleUnitCommon) || selected.IsDead())
        {
            return false;
        }
        BattleUnitCommon unit = (BattleUnitCommon) selected;
        return !unit.IsScripted() && unit.getNeuroNet() != null && !unit.getNeuroNet().GetLayers().isEmpty();
    }

    public void Toggle(BattleObject selected)
    {
        if (open)
        {
            Close();
        }
        else if (IsAvailable(selected))
        {
            open = true;
            UpdateSelection(selected);
        }
    }

    public void Close()
    {
        open = false;
        unit = null;
        network = null;
        nodes.clear();
        edges.clear();
        nodeByNeuron.clear();
        layerNames.clear();
    }

    public boolean IsOpen()
    {
        return open;
    }

    public void UpdateSelection(BattleObject selected)
    {
        if (!open)
        {
            return;
        }
        if (!IsAvailable(selected))
        {
            Close();
            return;
        }
        BattleUnitCommon next = (BattleUnitCommon) selected;
        if (unit != next || network != next.getNeuroNet())
        {
            unit = next;
            network = next.getNeuroNet();
            rebuild();
            screenWidth = -1;
        }
        layout();
    }

    public boolean HandleKey(int key)
    {
        if (open && key == Input.Keys.ESCAPE)
        {
            Close();
            return true;
        }
        return false;
    }

    public boolean HandleClick(float x, float y)
    {
        if (!open)
        {
            return false;
        }
        layout();
        if (weakToggleBounds.contains(x, y))
        {
            hideWeak = !hideWeak;
            return true;
        }
        if (closeBounds.contains(x, y))
        {
            Close();
            return true;
        }
        return windowBounds.contains(x, y);
    }

    public boolean Contains(float x, float y)
    {
        if (!open)
        {
            return false;
        }
        layout();
        return windowBounds.contains(x, y);
    }

    public Rectangle GetGraphBounds()
    {
        layout();
        return new Rectangle(graphBounds);
    }

    public Rectangle GetCloseBounds()
    {
        layout();
        return new Rectangle(closeBounds);
    }

    public Rectangle GetWeakToggleBounds()
    {
        layout();
        return new Rectangle(weakToggleBounds);
    }

    public boolean IsHidingWeakEdges()
    {
        return hideWeak;
    }

    public static boolean IsWeakSignal(double signal)
    {
        return Math.abs(signal) <= WEAK_SIGNAL_LIMIT;
    }

    public Neuron NeuronAt(float x, float y)
    {
        Node node = nodeAt(x, y);
        return node == null ? null : node.neuron;
    }

    // Сигнал ≤ -1 — красный, 0 — жёлтый, ≥ 1 — зелёный; между порогами линейная интерполяция.
    public static void SignalColor(double signal, Color out)
    {
        float t = (float) Math.max(-1.0, Math.min(1.0, signal));
        if (t < 0f)
        {
            out.set(1f, t + 1f, 0f, 1f);
        }
        else
        {
            out.set(1f - t, 1f, 0f, 1f);
        }
    }

    private void rebuild()
    {
        nodes.clear();
        edges.clear();
        nodeByNeuron.clear();
        layerNames.clear();
        ArrayList<SensorCommon> sensors = unit.CreateSensors();
        ArrayList<String> commands = CommandThink.GetCommandNames();
        ArrayList<Layer> layers = network.GetLayers();
        for (int i = 0; i < layers.size(); i++)
        {
            Layer layer = layers.get(i);
            layerNames.add(layer.GetIsInput() ? "Входы" : layer.GetIsOutput() ? "Выходы" : "Скрытый " + i);
            for (int j = 0; j < layer.GetSize(); j++)
            {
                String label = "Слой " + (i + 1) + ", нейрон " + (j + 1);
                if (layer.GetIsInput() && j < sensors.size())
                {
                    label = sensors.get(j).GetName();
                }
                else if (layer.GetIsOutput() && j < commands.size())
                {
                    label = commands.get(j);
                }
                boolean blocked = layer.GetIsOutput() && (j == CommandThink.EXCLUDED_NEURON_INDEX
                        || j == CommandThink.NEURON_HEAL_WOUNDED && !(unit instanceof UnitPriest)
                        || j == CommandThink.NEURON_ATTACK_TARGET && unit instanceof UnitPriest);
                Node node = new Node(layer.GetNeurons().get(j), i, j, label, blocked,
                        layer.GetIsInput(), layer.GetIsOutput());
                nodes.add(node);
                nodeByNeuron.put(node.neuron, node);
            }
        }
        for (Node target : nodes)
        {
            for (Axon axon : target.neuron.GetAxons())
            {
                Node source = nodeByNeuron.get(axon.GetSource());
                if (source != null)
                {
                    edges.add(new Edge(axon, source, target));
                    if (source.layer >= target.layer && !layers.get(target.layer).GetIsOutput())
                    {
                        layerNames.set(target.layer, "Память");
                    }
                }
            }
        }
    }

    private void layout()
    {
        int width = Gdx.graphics.getWidth();
        int height = Gdx.graphics.getHeight();
        if (width == screenWidth && height == screenHeight)
        {
            return;
        }
        screenWidth = width;
        screenHeight = height;
        float left = Math.min(GameWorld.COMMAND_PANEL_WIDTH, width * 0.4f);
        float w = Math.max(1f, Math.min(1360f, width - left - 32f));
        float h = Math.max(1f, Math.min(980f, height - 32f));
        windowBounds.set(left + (width - left - w) / 2f, (height - h) / 2f, w, h);
        closeBounds.set(windowBounds.x + w - 42f, windowBounds.y + h - 42f, 28f, 28f);
        weakToggleBounds.set(closeBounds.x - 8f - WEAK_TOGGLE_WIDTH, closeBounds.y,
                WEAK_TOGGLE_WIDTH, WEAK_TOGGLE_HEIGHT);
        graphBounds.set(windowBounds.x + 38f, windowBounds.y + 120f,
                Math.max(1f, w - 76f), Math.max(1f, h - 240f));
        if (network == null)
        {
            return;
        }
        ArrayList<Layer> layers = network.GetLayers();
        for (Node node : nodes)
        {
            int count = layers.get(node.layer).GetSize();
            node.x = graphBounds.x + (layers.size() == 1 ? graphBounds.width / 2f
                    : graphBounds.width * node.layer / (layers.size() - 1));
            node.y = graphBounds.y + (count == 1 ? graphBounds.height / 2f
                    : graphBounds.height - graphBounds.height * node.index / (count - 1));
            node.radius = Math.min(8f, graphBounds.height / Math.max(1, count - 1) * 0.3f);
        }
    }

    private Node nodeAt(float x, float y)
    {
        if (!open)
        {
            return null;
        }
        layout();
        for (Node node : nodes)
        {
            float dx = x - node.x;
            float dy = y - node.y;
            if (dx * dx + dy * dy <= (node.radius + 2f) * (node.radius + 2f))
            {
                return node;
            }
        }
        return null;
    }

    public void Show(SpriteBatch batch)
    {
        if (!open)
        {
            return;
        }
        layout();
        UiWidgets.card(batch, windowBounds.x, windowBounds.y, windowBounds.width, windowBounds.height,
                UiTheme.CARD_DARK, UiTheme.EDGE);
        BitmapFont font = GameFonts.body();
        BitmapFont small = GameFonts.small();
        float top = windowBounds.y + windowBounds.height;
        font.setColor(UiTheme.TITLE);
        font.draw(batch, UiWidgets.fitText(font, "Нейросеть — " + unit.GetClassName()
                + " · G" + unit.getGenerationNumber(), windowBounds.width - 90f), windowBounds.x + 18f, top - 20f);
        font.setColor(Color.WHITE);
        small.setColor(UiTheme.LABEL);
        String stats = "Все слои · " + nodes.size() + " нейронов · " + edges.size() + " связей";
        if (hideWeak)
        {
            int hidden = 0;
            for (Edge edge : edges)
            {
                if (IsWeakSignal(edge.axon.GetSignal()))
                {
                    hidden++;
                }
            }
            stats += " · скрыто слабых: " + hidden;
        }
        small.draw(batch, stats, windowBounds.x + 18f, top - 48f);
        small.setColor(Color.WHITE);
        drawClose(batch);
        UiWidgets.button(batch, GameFonts.small(), weakToggleBounds,
                hideWeak ? "Скрыть слабые: вкл" : "Скрыть слабые: выкл",
                Gdx.input.getX(), Gdx.graphics.getHeight() - Gdx.input.getY(), hideWeak, UiTheme.ACCENT);
        for (int i = 0; i < layerNames.size(); i++)
        {
            float x = graphBounds.x + (layerNames.size() == 1 ? graphBounds.width / 2f
                    : graphBounds.width * i / (layerNames.size() - 1));
            String name = layerNames.get(i) + " · " + network.GetLayers().get(i).GetSize();
            small.setColor(UiTheme.TITLE);
            small.draw(batch, name, MathUtils.clamp(x - GameFonts.widthOf(small, name) / 2f,
                    windowBounds.x + 12f, windowBounds.x + windowBounds.width - GameFonts.widthOf(small, name) - 12f),
                    graphBounds.y + graphBounds.height + 30f);
        }
        small.setColor(Color.WHITE);
        float mouseX = Gdx.input.getX();
        float mouseY = Gdx.graphics.getHeight() - Gdx.input.getY();
        Node hovered = nodeAt(mouseX, mouseY);
        Edge hoveredEdge = null;
        for (Edge edge : edges)
        {
            if (hideWeak && IsWeakSignal(edge.axon.GetSignal()))
            {
                continue;
            }
            SignalColor(edge.axon.GetSignal(), color);
            line(batch, edge.source.x, edge.source.y, edge.target.x, edge.target.y, 1f);
            if (hovered == null && Intersector.distanceSegmentPoint(edge.source.x, edge.source.y,
                    edge.target.x, edge.target.y, mouseX, mouseY) <= 2f
                    && windowBounds.contains(mouseX, mouseY))
            {
                if (hoveredEdge == null || Math.abs(edge.axon.GetSignal()) > Math.abs(hoveredEdge.axon.GetSignal()))
                {
                    hoveredEdge = edge;
                }
            }
        }
        if (hovered != null || hoveredEdge != null)
        {
            for (Edge edge : edges)
            {
                if (hideWeak && IsWeakSignal(edge.axon.GetSignal()))
                {
                    continue;
                }
                if (hovered != null && (edge.source == hovered || edge.target == hovered) || edge == hoveredEdge)
                {
                    SignalColor(edge.axon.GetSignal(), color);
                    line(batch, edge.source.x, edge.source.y, edge.target.x, edge.target.y, 2f);
                }
            }
        }
        for (Node node : nodes)
        {
            batch.setColor(Color.BLACK);
            float r = node.radius + 1.5f;
            batch.draw(UiTheme.circle(24), node.x - r, node.y - r, r * 2f, r * 2f);
            SignalColor(node.neuron.GetSignal(), color);
            batch.setColor(color);
            r = node.radius;
            batch.draw(UiTheme.circle(24), node.x - r, node.y - r, r * 2f, r * 2f);
            if (node.blocked)
            {
                color.set(Color.BLACK);
                line(batch, node.x - r * 0.6f, node.y - r * 0.6f, node.x + r * 0.6f, node.y + r * 0.6f, 1.5f);
            }
        }
        drawFooter(batch, hovered, hoveredEdge);
        batch.setColor(Color.WHITE);
    }

    private void line(SpriteBatch batch, float x1, float y1, float x2, float y2, float thickness)
    {
        float dx = x2 - x1;
        float dy = y2 - y1;
        batch.setColor(color);
        batch.draw(UiTheme.pixel(), x1, y1 - thickness / 2f, 0f, thickness / 2f,
                (float) Math.sqrt(dx * dx + dy * dy), thickness, 1f, 1f,
                MathUtils.atan2(dy, dx) * MathUtils.radiansToDegrees, 0, 0, 1, 1, false, false);
    }

    private void drawClose(SpriteBatch batch)
    {
        UiWidgets.button(batch, GameFonts.small(), closeBounds, "", Gdx.input.getX(),
                Gdx.graphics.getHeight() - Gdx.input.getY(), false, null);
        color.set(UiTheme.TITLE);
        line(batch, closeBounds.x + 8f, closeBounds.y + 8f, closeBounds.x + 20f, closeBounds.y + 20f, 2f);
        line(batch, closeBounds.x + 8f, closeBounds.y + 20f, closeBounds.x + 20f, closeBounds.y + 8f, 2f);
    }

    private void drawFooter(SpriteBatch batch, Node hovered, Edge hoveredEdge)
    {
        float left = windowBounds.x + 18f;
        float bottom = windowBounds.y;
        BitmapFont font = GameFonts.small();
        for (int i = 0; i < 64; i++)
        {
            SignalColor(-1.0 + 2.0 * i / 63.0, color);
            UiTheme.rect(batch, left + i * 2f, bottom + 22f, 2f, 9f, color);
        }
        font.setColor(UiTheme.LABEL);
        font.draw(batch, UiWidgets.fitText(font, "-1 · 0 · +1 · цвет — значение сигнала · / — недоступный выход",
                windowBounds.width - 180f), left + 140f, bottom + 33f);
        font.setColor(UiTheme.VALUE);
        font.draw(batch, UiWidgets.fitText(font, "Сильнейшие входы: " + TopSignals(nodes, true),
                windowBounds.width - 36f), left, bottom + 71f);
        font.draw(batch, UiWidgets.fitText(font, "Сильнейшие выходы: " + TopSignals(nodes, false),
                windowBounds.width - 36f), left, bottom + 53f);
        String detail = "Наведите на нейрон или связь · обновляется при решениях юнита · Esc — закрыть";
        if (hovered != null)
        {
            detail = hovered.label + " · сигнал " + number(hovered.neuron.GetSignal())
                    + " · bias " + number(hovered.neuron.GetBias()) + (hovered.blocked ? " · команда недоступна" : "");
        }
        else if (hoveredEdge != null)
        {
            detail = hoveredEdge.source.label + " → " + hoveredEdge.target.label
                    + " · вес " + number(hoveredEdge.axon.GetWeight())
                    + " · сигнал " + number(hoveredEdge.axon.GetSignal());
        }
        font.setColor(UiTheme.VALUE);
        font.draw(batch, UiWidgets.fitText(font, detail, windowBounds.width - 36f), left, bottom + 93f);
        font.setColor(Color.WHITE);
    }

    // Три нейрона с наибольшим положительным сигналом слоя (входы или выходы).
    static String TopSignals(ArrayList<Node> nodes, boolean input)
    {
        ArrayList<Node> candidates = new ArrayList<>();
        for (Node node : nodes)
        {
            boolean layerMatches = false;
            if (input)
            {
                layerMatches = node.input;
            }
            else
            {
                layerMatches = node.output;
            }
            if (layerMatches && node.neuron.GetSignal() > 0)
            {
                candidates.add(node);
            }
        }
        candidates.sort((a, b) -> Double.compare(b.neuron.GetSignal(), a.neuron.GetSignal()));
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < candidates.size() && i < 3; i++)
        {
            if (text.length() > 0)
            {
                text.append(", ");
            }
            text.append(candidates.get(i).label).append(' ')
                    .append(String.format(Locale.ROOT, "%.3f", candidates.get(i).neuron.GetSignal()));
        }
        if (text.length() == 0)
        {
            text.append("нет");
        }
        return text.toString();
    }

    private String number(double value)
    {
        return String.format(Locale.ROOT, "%.3f", value);
    }

    static class Node
    {
        final Neuron neuron;
        final int layer;
        final int index;
        final String label;
        final boolean blocked;
        final boolean input;
        final boolean output;
        float x;
        float y;
        float radius;

        Node(Neuron neuron, int layer, int index, String label, boolean blocked, boolean input, boolean output)
        {
            this.neuron = neuron;
            this.layer = layer;
            this.index = index;
            this.label = label;
            this.blocked = blocked;
            this.input = input;
            this.output = output;
        }
    }

    private static class Edge
    {
        final Axon axon;
        final Node source;
        final Node target;

        Edge(Axon axon, Node source, Node target)
        {
            this.axon = axon;
            this.source = source;
            this.target = target;
        }
    }
}
