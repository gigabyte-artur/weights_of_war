package ru.gigabyteartur.weights_of_war.ui;

import com.badlogic.gdx.Input;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.math.Rectangle;
import java.util.ArrayList;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ru.gigabyteartur.weights_of_war.HeadlessGdxTest;
import ru.gigabyteartur.weights_of_war.neuro_net.Layer;
import ru.gigabyteartur.weights_of_war.neuro_net.NeuroNet;
import ru.gigabyteartur.weights_of_war.neuro_net.Neuron;
import ru.gigabyteartur.weights_of_war.testutil.TestUnit;
import ru.gigabyteartur.weights_of_war.units.BattleUnitCommon;

import static org.junit.jupiter.api.Assertions.*;

class NeuroNetOverlayTest extends HeadlessGdxTest
{
    private TestUnit unit;
    private NeuroNetOverlay overlay;

    @BeforeEach
    void setUp()
    {
        setScreenSize(1280, 720);
        unit = new TestUnit(0, 0);
        unit.setNeuroNet(BattleUnitCommon.CreateNeuroNetUnit());
        overlay = new NeuroNetOverlay();
    }

    @Test
    void opensOnlyForLivingUnitWithNetwork()
    {
        overlay.Toggle(null);
        assertFalse(overlay.IsOpen());
        overlay.Toggle(new TestUnit(0, 0));
        assertFalse(overlay.IsOpen());
        overlay.Toggle(unit);
        assertTrue(overlay.IsOpen());
        overlay.Toggle(unit);
        assertFalse(overlay.IsOpen());
        unit.setHealth(0);
        overlay.Toggle(unit);
        assertFalse(overlay.IsOpen());
    }

    @Test
    void switchingSelectionReplacesAllNeuronHitTargets()
    {
        overlay.Toggle(unit);
        Rectangle graph = overlay.GetGraphBounds();
        Neuron first = unit.getNeuroNet().GetLayers().get(0).GetNeurons().get(0);
        assertSame(first, overlay.NeuronAt(graph.x, graph.y + graph.height));

        TestUnit other = new TestUnit(0, 0);
        other.setNeuroNet(BattleUnitCommon.CreateNeuroNetUnit());
        overlay.UpdateSelection(other);
        graph = overlay.GetGraphBounds();
        assertTrue(overlay.IsOpen());
        assertSame(other.getNeuroNet().GetLayers().get(0).GetNeurons().get(0),
                overlay.NeuronAt(graph.x, graph.y + graph.height));
    }

    @Test
    void deathAndClearedSelectionCloseWindow()
    {
        overlay.Toggle(unit);
        unit.setHealth(0);
        overlay.UpdateSelection(unit);
        assertFalse(overlay.IsOpen());
        unit.setHealth(100);
        overlay.Toggle(unit);
        overlay.UpdateSelection(null);
        assertFalse(overlay.IsOpen());
        assertNull(overlay.NeuronAt(0, 0));
    }

    @Test
    void allLayersIncludingMemoryRemainReachableAfterResize()
    {
        overlay.Toggle(unit);
        for (int[] size : new int[][] {{1280, 720}, {1024, 600}, {1920, 1080}})
        {
            setScreenSize(size[0], size[1]);
            Rectangle graph = overlay.GetGraphBounds();
            assertTrue(graph.x > 0 && graph.y > 0);
            assertTrue(graph.x + graph.width < size[0]);
            assertTrue(graph.y + graph.height < size[1]);
            NeuroNet net = unit.getNeuroNet();
            for (int i = 0; i < net.GetLayers().size(); i++)
            {
                Layer layer = net.GetLayers().get(i);
                float x = graph.x + graph.width * i / (net.GetLayers().size() - 1);
                for (int j = 0; j < layer.GetSize(); j++)
                {
                    float y = graph.y + graph.height - graph.height * j / (layer.GetSize() - 1);
                    assertSame(layer.GetNeurons().get(j), overlay.NeuronAt(x, y));
                }
            }
        }
    }

    @Test
    void hoverReadsLiveSignalsRatherThanSnapshot()
    {
        overlay.Toggle(unit);
        Rectangle graph = overlay.GetGraphBounds();
        Neuron first = unit.getNeuroNet().GetLayers().get(0).GetNeurons().get(0);
        first.SetSignal(0.25);
        assertEquals(0.25, overlay.NeuronAt(graph.x, graph.y + graph.height).GetSignal(), 1e-9);
        first.SetSignal(-0.75);
        assertEquals(-0.75, overlay.NeuronAt(graph.x, graph.y + graph.height).GetSignal(), 1e-9);
    }

    @Test
    void signalColorMapsNegativeToRedZeroToYellowAndPositiveToGreen()
    {
        Color out = new Color();
        NeuroNetOverlay.SignalColor(-4, out);
        assertEquals(new Color(1f, 0f, 0f, 1f), out);
        NeuroNetOverlay.SignalColor(-1, out);
        assertEquals(new Color(1f, 0f, 0f, 1f), out);
        NeuroNetOverlay.SignalColor(-0.5, out);
        assertEquals(new Color(1f, 0.5f, 0f, 1f), out);
        NeuroNetOverlay.SignalColor(0, out);
        assertEquals(new Color(1f, 1f, 0f, 1f), out);
        NeuroNetOverlay.SignalColor(0.5, out);
        assertEquals(new Color(0.5f, 1f, 0f, 1f), out);
        NeuroNetOverlay.SignalColor(1, out);
        assertEquals(new Color(0f, 1f, 0f, 1f), out);
        NeuroNetOverlay.SignalColor(4, out);
        assertEquals(new Color(0f, 1f, 0f, 1f), out);
    }

    @Test
    void closeButtonAndEscapeDoNotPassThroughToWorld()
    {
        assertFalse(overlay.HandleKey(Input.Keys.ESCAPE));
        overlay.Toggle(unit);
        Rectangle graph = overlay.GetGraphBounds();
        assertTrue(overlay.HandleClick(graph.x, graph.y));
        assertFalse(overlay.HandleClick(0, 0));
        Rectangle close = overlay.GetCloseBounds();
        assertTrue(overlay.HandleClick(close.x + close.width / 2, close.y + close.height / 2));
        assertFalse(overlay.IsOpen());
        overlay.Toggle(unit);
        assertTrue(overlay.HandleKey(Input.Keys.ESCAPE));
        assertFalse(overlay.IsOpen());
    }

    @Test
    void weakSignalThresholdIsInclusiveAtPointThree()
    {
        assertTrue(NeuroNetOverlay.IsWeakSignal(0));
        assertTrue(NeuroNetOverlay.IsWeakSignal(0.3));
        assertTrue(NeuroNetOverlay.IsWeakSignal(-0.3));
        assertFalse(NeuroNetOverlay.IsWeakSignal(0.31));
        assertFalse(NeuroNetOverlay.IsWeakSignal(-1));
    }

    @Test
    void topSignalsListThreeStrongestPositiveNeuronsPerLayerKind()
    {
        ArrayList<NeuroNetOverlay.Node> nodes = new ArrayList<>();
        nodes.add(topSignalNode("Скорость", 0.9, true));
        nodes.add(topSignalNode("Мир", 0.7, true));
        nodes.add(topSignalNode("Дистанция", 0.4, true));
        nodes.add(topSignalNode("Здоровье", -0.8, true));
        nodes.add(topSignalNode("Атака", 0.6, false));
        nodes.add(topSignalNode("Преследование", 0.05, false));
        nodes.add(topSignalNode("Лечение", 0.1, false));
        nodes.add(topSignalNode("Отступление", -0.5, false));
        nodes.add(topSignalNode("Слой 4, нейрон 5", 1.0, false, false));
        assertEquals("Скорость 0.900, Мир 0.700, Дистанция 0.400",
                NeuroNetOverlay.TopSignals(nodes, true));
        assertEquals("Атака 0.600, Лечение 0.100, Преследование 0.050",
                NeuroNetOverlay.TopSignals(nodes, false));

        ArrayList<NeuroNetOverlay.Node> negative = new ArrayList<>();
        negative.add(topSignalNode("Здоровье", -0.8, true));
        assertEquals("нет", NeuroNetOverlay.TopSignals(negative, true));
    }

    private static NeuroNetOverlay.Node topSignalNode(String label, double signal, boolean input)
    {
        return topSignalNode(label, signal, input, !input);
    }

    private static NeuroNetOverlay.Node topSignalNode(String label, double signal, boolean input, boolean output)
    {
        Neuron neuron = new Neuron();
        neuron.SetSignal(signal);
        return new NeuroNetOverlay.Node(neuron, 0, 0, label, false, input, output);
    }

    @Test
    void weakToggleSwitchesHidingAndPersistsAcrossClose()
    {
        assertFalse(overlay.IsHidingWeakEdges());
        overlay.Toggle(unit);
        Rectangle bounds = overlay.GetWeakToggleBounds();
        float cx = bounds.x + bounds.width / 2f;
        float cy = bounds.y + bounds.height / 2f;
        assertTrue(overlay.HandleClick(cx, cy));
        assertTrue(overlay.IsHidingWeakEdges());
        assertTrue(overlay.IsOpen());
        assertTrue(overlay.HandleKey(Input.Keys.ESCAPE));
        assertFalse(overlay.IsOpen());
        overlay.Toggle(unit);
        assertTrue(overlay.IsHidingWeakEdges());
        assertTrue(overlay.HandleClick(cx, cy));
        assertFalse(overlay.IsHidingWeakEdges());
    }
}
