package ru.gigabyteartur.weights_of_war.ui;

import com.badlogic.gdx.Input;
import com.badlogic.gdx.math.Rectangle;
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
    void brightnessUsesMagnitudeAndSaturatesAtWhite()
    {
        assertEquals(0.18f, NeuroNetOverlay.Brightness(0), 1e-6);
        assertEquals(0.59f, NeuroNetOverlay.Brightness(0.5), 1e-6);
        assertEquals(0.59f, NeuroNetOverlay.Brightness(-0.5), 1e-6);
        assertEquals(1f, NeuroNetOverlay.Brightness(1), 1e-6);
        assertEquals(1f, NeuroNetOverlay.Brightness(-4), 1e-6);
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
}
