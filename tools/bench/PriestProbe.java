// Диагностический зонд жрецов: что именно блокирует лечение.
//
// Каждый тик (1 игровая секунда при speed=60) срезает состояние живых жрецов:
//   healOrder  — у жреца живой приказ с выходом 10 («Лечит союзника»);
//   channel    — жрец держит цель лечения (getHealTarget != null);
//   target     — в радиусе зрения есть цель для лечения (FindMostWoundedAlly != null);
//   lowMana    — мана <= 10 (команда лечения завершается);
//   interrupt  — лечение прервано недавним уроном;
//   fitSum     — сумма фита живых жрецов ( Heal-очки текущего поколения);
//   orders     — гистограмма индексов приказов живых жрецов (что сеть выбирает).
//
// По поколению печатает champion-фит жрецов из ядер (как WorldBench corePriest).
//
// Использование: java -cp <classpath> PriestProbe <gens> [speed] [maxTicks] [scenario]
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.utils.GdxNativesLoader;
import ru.gigabyteartur.weights_of_war.GameWorld;
import ru.gigabyteartur.weights_of_war.PlacedObject;
import ru.gigabyteartur.weights_of_war.TextureCache;
import ru.gigabyteartur.weights_of_war.buildings.BuildingCore;
import ru.gigabyteartur.weights_of_war.commands.CommandThink;
import ru.gigabyteartur.weights_of_war.units.BattleUnitCommon;
import ru.gigabyteartur.weights_of_war.units.UnitPriest;
import ru.gigabyteartur.weights_of_war.world.RunOptions;
import ru.gigabyteartur.weights_of_war.world.WorldFactory;
import ru.gigabyteartur.weights_of_war.world.WorldScenario;
import ru.gigabyteartur.weights_of_war.world.WorldScenarios;

import java.lang.reflect.Proxy;
import java.util.IdentityHashMap;
import java.util.Locale;

public class PriestProbe
{
    static final int SCREEN_WIDTH = 1280;
    static final int SCREEN_HEIGHT = 720;

    static Graphics graphics()
    {
        return (Graphics) Proxy.newProxyInstance(Graphics.class.getClassLoader(),
            new Class<?>[]{Graphics.class}, (proxy, method, args) -> {
                String name = method.getName();
                if (name.equals("getWidth")) return SCREEN_WIDTH;
                if (name.equals("getHeight")) return SCREEN_HEIGHT;
                if (name.equals("getDeltaTime")) return 1f / 60f;
                return defaultOf(method.getReturnType());
            });
    }

    static GL20 gl()
    {
        return (GL20) Proxy.newProxyInstance(GL20.class.getClassLoader(),
            new Class<?>[]{GL20.class}, (proxy, method, args) -> defaultOf(method.getReturnType()));
    }

    static Object defaultOf(Class<?> type)
    {
        if (type == boolean.class) return false;
        if (type == int.class) return 0;
        if (type == float.class) return 0f;
        if (type == long.class) return 0L;
        if (type == double.class) return 0d;
        if (type == short.class) return (short) 0;
        if (type == byte.class) return (byte) 0;
        if (type == char.class) return (char) 0;
        return null;
    }

    public static void main(String[] args) throws Exception
    {
        int gens = args.length > 0 ? Integer.parseInt(args[0]) : 60;
        float speed = args.length > 1 ? Float.parseFloat(args[1]) : 60f;
        int maxTicks = args.length > 2 ? Integer.parseInt(args[2]) : 400000;

        GdxNativesLoader.load();
        Gdx.graphics = graphics();
        Gdx.gl = gl();
        Gdx.gl20 = Gdx.gl;

        for (String texture : new String[]{"core.png", "tower.png", "goldmine.png", "lifewell.png",
                                           "ballista.png", "medicaltent.png", "outpost.png",
                                           "engineersworkshop.png", "cannon.png", "barbarian_camp.png",
                                           "swordman.png", "archer.png", "shieldman.png", "priest.png", "scout.png"})
        {
            TextureCache.PutTexture(texture, new Texture(1, 1, Pixmap.Format.RGBA8888));
        }

        WorldScenario scenario = args.length > 3 ? WorldScenarios.Find(args[3]) : WorldScenarios.Legacy();
        RunOptions options = new RunOptions().WithGameSpeed(speed).WithNetworkSaving(false);
        GameWorld world = WorldFactory.Create(scenario, options);

        System.out.println("# scenario=" + scenario.getId() + " gs=" + world.getGameSpeed());
        System.out.println("gen,tick,priests,healOrder,channel,target,lowMana,interrupt,fitSum,bestFit,orders");

        IdentityHashMap<BattleUnitCommon, Integer> lastOrder = new IdentityHashMap<>();
        int[] orderHistogram = new int[CommandThink.COMMAND_COUNT];

        int lastGen = -1;
        int tick = 0;
        long startedAt = System.currentTimeMillis();
        while (tick < maxTicks)
        {
            if (world.IsGameOver()) { System.out.println("GAMEOVER at tick " + tick); break; }
            world.Update();
            tick++;

            sample(world, lastOrder, orderHistogram);

            int currentGen = PriestProbe.maxCoreGeneration(world);
            if (currentGen != lastGen && currentGen > 0)
            {
                lastGen = currentGen;
                int bestFit = 0;
                for (PlacedObject object : world.GetUnits())
                {
                    if (object instanceof BuildingCore)
                    {
                        bestFit = Math.max(bestFit, ((BuildingCore) object).getNetPriestFit());
                    }
                }
                StringBuilder orders = new StringBuilder();
                for (int i = 0; i < orderHistogram.length; i++)
                {
                    if (orderHistogram[i] > 0)
                    {
                        orders.append(i).append(':').append(orderHistogram[i]).append(' ');
                    }
                }
                System.out.println(currentGen + "," + tick + "," + counts + "," + healOrderTicks + ","
                        + channelTicks + "," + targetTicks + "," + lowManaTicks + "," + interruptTicks + ","
                        + fitSum + "," + bestFit + "," + orders);
                if (currentGen >= gens) break;
            }
        }
        System.out.println("ELAPSED_MS " + (System.currentTimeMillis() - startedAt) + " ticks " + tick);
    }

    static int counts, healOrderTicks, channelTicks, targetTicks, lowManaTicks, interruptTicks, fitSum;

    static void sample(GameWorld world, IdentityHashMap<BattleUnitCommon, Integer> lastOrder, int[] orderHistogram)
    {
        counts = 0; healOrderTicks = 0; channelTicks = 0; targetTicks = 0;
        lowManaTicks = 0; interruptTicks = 0; fitSum = 0;
        for (int i = 0; i < orderHistogram.length; i++) orderHistogram[i] = 0;

        for (PlacedObject object : world.GetUnits())
        {
            if (!(object instanceof UnitPriest) || object.IsDead())
            {
                continue;
            }
            UnitPriest priest = (UnitPriest) object;
            counts++;
            fitSum += priest.getFit();

            int orderIndex = priest.getOrderIndex();
            Integer previous = lastOrder.get(priest);
            if (orderIndex != (previous == null ? -1 : previous))
            {
                if (orderIndex >= 0 && orderIndex < orderHistogram.length)
                {
                    orderHistogram[orderIndex]++;
                }
            }
            lastOrder.put(priest, orderIndex);

            if (orderIndex == CommandThink.NEURON_HEAL_WOUNDED && priest.hasActiveOrder())
            {
                healOrderTicks++;
            }
            if (priest.getHealTarget() != null)
            {
                channelTicks++;
            }
            if (world.FindMostWoundedAlly(priest, priest.getSightRange(), UnitPriest.MAX_HEALERS_PER_TARGET) != null)
            {
                targetTicks++;
            }
            if (priest.getMana() <= 10)
            {
                lowManaTicks++;
            }
            if (priest.isHealInterrupted())
            {
                interruptTicks++;
            }
        }
    }

    static int maxCoreGeneration(GameWorld world)
    {
        int max = 0;
        for (PlacedObject object : world.GetUnits())
        {
            if (object instanceof BuildingCore) max = Math.max(max, ((BuildingCore) object).getGenerationNumber());
        }
        return max;
    }
}