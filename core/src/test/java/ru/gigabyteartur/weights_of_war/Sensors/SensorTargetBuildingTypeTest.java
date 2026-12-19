package ru.gigabyteartur.weights_of_war.Sensors;

import org.junit.jupiter.api.Test;
import ru.gigabyteartur.weights_of_war.Fraction;
import ru.gigabyteartur.weights_of_war.GameWorld;
import ru.gigabyteartur.weights_of_war.HeadlessGdxTest;
import ru.gigabyteartur.weights_of_war.buildings.BattleBuildingCommon;
import ru.gigabyteartur.weights_of_war.buildings.BuildingBallista;
import ru.gigabyteartur.weights_of_war.buildings.BuildingBarbarianCamp;
import ru.gigabyteartur.weights_of_war.buildings.BuildingCore;
import ru.gigabyteartur.weights_of_war.buildings.BuildingEngineersWorkshop;
import ru.gigabyteartur.weights_of_war.buildings.BuildingGoldMine;
import ru.gigabyteartur.weights_of_war.buildings.BuildingLifeWell;
import ru.gigabyteartur.weights_of_war.buildings.BuildingMedicalTent;
import ru.gigabyteartur.weights_of_war.buildings.BuildingOutpost;
import ru.gigabyteartur.weights_of_war.buildings.BuildingTower;
import ru.gigabyteartur.weights_of_war.commands.CommandThink;
import ru.gigabyteartur.weights_of_war.neuro_net.NeuroNet;
import ru.gigabyteartur.weights_of_war.neuro_net.Neuron;
import ru.gigabyteartur.weights_of_war.testutil.TestUnit;
import ru.gigabyteartur.weights_of_war.units.BattleUnitCommon;
import ru.gigabyteartur.weights_of_war.units.UnitPriest;

import java.util.ArrayList;

import static org.junit.jupiter.api.Assertions.*;

// Один вход на класс здания: сеть должна различать, ЧТО именно ей атаковать,
// а не только «здание ли это».
public class SensorTargetBuildingTypeTest extends HeadlessGdxTest
{
    // Порядок обязан совпадать с порядком CommandThink.CreateBuildingTypeSensors():
    // индексы входного слоя закреплены за сенсорами старыми сохранениями.
    private static BattleBuildingCommon[] buildingsInSensorOrder()
    {
        return new BattleBuildingCommon[] {
                new BuildingCore(100, 0),
                new BuildingTower(200, 0),
                new BuildingGoldMine(300, 0),
                new BuildingLifeWell(400, 0),
                new BuildingMedicalTent(500, 0),
                new BuildingBallista(600, 0),
                new BuildingOutpost(700, 0),
                new BuildingEngineersWorkshop(800, 0),
                new BuildingBarbarianCamp(900, 0),
        };
    }

    private static SensorCommon[] sensorsInBlockOrder()
    {
        return CommandThink.CreateBuildingTypeSensors().toArray(new SensorCommon[0]);
    }

    @Test
    public void buildingTypeBlockCoversEveryBuildingClassOnce()
    {
        ArrayList<SensorCommon> sensors = CommandThink.CreateBuildingTypeSensors();

        assertEquals(CommandThink.BUILDING_TYPE_SENSOR_COUNT, sensors.size());
        assertEquals(buildingsInSensorOrder().length, sensors.size(),
                "новое здание обязано получить свой вход, иначе сеть не отличит его от прочих");
    }

    // Главная способность набора: ровно один вход горит, и горит на своём здании.
    @Test
    public void eachBuildingTypeSensorFiresOnlyForItsOwnClass()
    {
        BattleBuildingCommon[] buildings = buildingsInSensorOrder();
        SensorCommon[] sensors = sensorsInBlockOrder();

        TestUnit unit = new TestUnit(0, 0);
        unit.setFraction(new Fraction("Red", null));

        for (int sensorIndex = 0; sensorIndex < sensors.length; sensorIndex++)
        {
            for (int buildingIndex = 0; buildingIndex < buildings.length; buildingIndex++)
            {
                unit.setTargetObject(buildings[buildingIndex]);
                int expected = sensorIndex == buildingIndex ? 100 : 0;
                assertEquals(expected, sensors[sensorIndex].CheckSensor(unit, null),
                        sensors[sensorIndex].GetName() + " против цели «"
                                + buildings[buildingIndex].GetClassName() + "»");
            }
        }
    }

    @Test
    public void buildingTypeSensorsReturnZeroWithoutTarget()
    {
        TestUnit unit = new TestUnit(0, 0);
        unit.setFraction(new Fraction("Red", null));

        for (SensorCommon sensor : sensorsInBlockOrder())
        {
            assertEquals(0, sensor.CheckSensor(unit, null), sensor.GetName());
        }
    }

    // Мёртвая цель не должна «подсвечивать» тип здания: сенсоры видят только живую цель,
    // как и остальные target-сенсоры.
    @Test
    public void buildingTypeSensorsReturnZeroForDeadTarget()
    {
        TestUnit unit = new TestUnit(0, 0);
        unit.setFraction(new Fraction("Red", null));

        BuildingCore core = new BuildingCore(100, 0);
        core.setFraction(new Fraction("Blue", null));
        core.setHealth(0);
        unit.setTargetObject(core);

        for (SensorCommon sensor : sensorsInBlockOrder())
        {
            assertEquals(0, sensor.CheckSensor(unit, null), sensor.GetName());
        }
    }

    // Сенсор принадлежит юниту: здание как «объект, думающий о цели» значения не даёт.
    @Test
    public void buildingTypeSensorsReturnZeroForNonUnitObject()
    {
        BuildingTower tower = new BuildingTower(0, 0);

        for (SensorCommon sensor : sensorsInBlockOrder())
        {
            assertEquals(0, sensor.CheckSensor(tower, null), sensor.GetName());
        }
    }

    // Тип цели не зависит от её принадлежности: союзный и вражеский колодец зажигают
    // один вход — принадлежность дают базовые сенсоры «вражеское/союзное здание».
    @Test
    public void lifeWellSensorIgnoresOwnershipOfTheTarget()
    {
        Fraction red = new Fraction("Red", null);
        Fraction blue = new Fraction("Blue", null);

        TestUnit unit = new TestUnit(0, 0);
        unit.setFraction(red);

        BuildingLifeWell own = new BuildingLifeWell(100, 0);
        own.setFraction(red);
        unit.setTargetObject(own);
        assertEquals(100, new SensorTargetLifeWell().CheckSensor(unit, null));

        BuildingLifeWell enemy = new BuildingLifeWell(200, 0);
        enemy.setFraction(blue);
        unit.setTargetObject(enemy);
        assertEquals(100, new SensorTargetLifeWell().CheckSensor(unit, null));
    }

    // Ключ совместимости: блок зданий идёт ПОСЛЕ типовых сенсоров юнита. Если бы он встал
    // сразу за базовым набором, сохранённая сеть жреца получила бы сигналы зданий вместо
    // выученных входов «раненый союзник» и «мана».
    @Test
    public void buildingTypeBlockIsAppendedAfterTypeSpecificSensors()
    {
        TestUnit unit = new TestUnit(0, 0);
        ArrayList<SensorCommon> unitSensors = unit.CreateSensors();
        int baseCount = CommandThink.CreateBaseSensors().size();

        assertEquals(baseCount + CommandThink.BUILDING_TYPE_SENSOR_COUNT, unitSensors.size(),
                "у обычного юнита после базы идут только сенсоры зданий");

        UnitPriest priest = new UnitPriest(0, 0);
        ArrayList<SensorCommon> priestSensors = priest.CreateSensors();

        assertEquals(baseCount + UnitPriest.OWN_SENSOR_COUNT
                        + CommandThink.BUILDING_TYPE_SENSOR_COUNT,
                priestSensors.size());

        ArrayList<SensorCommon> base = CommandThink.CreateBaseSensors();
        ArrayList<SensorCommon> buildingBlock = CommandThink.CreateBuildingTypeSensors();

        // Индексы 0..baseCount-1 остаются за базовым набором.
        for (int i = 0; i < baseCount; i++)
        {
            assertSame(base.get(i).getClass(), priestSensors.get(i).getClass(),
                    "базовый сенсор сместился с индекса " + i);
        }

        // Свои сенсоры жреца занимают те же индексы, что и в старых сохранениях.
        for (int i = 0; i < UnitPriest.OWN_SENSOR_COUNT; i++)
        {
            assertSame(priestOwnSensors().get(i).getClass(),
                    priestSensors.get(baseCount + i).getClass(),
                    "собственный сенсор жреца сместился с индекса " + (baseCount + i));
        }

        // Блок зданий — в конце и в одном порядке для всех типов юнитов.
        for (int i = 0; i < buildingBlock.size(); i++)
        {
            assertSame(buildingBlock.get(i).getClass(),
                    unitSensors.get(baseCount + i).getClass(),
                    "сенсор зданий сместился у обычного юнита с индекса " + (baseCount + i));
            assertSame(buildingBlock.get(i).getClass(),
                    priestSensors.get(baseCount + UnitPriest.OWN_SENSOR_COUNT + i).getClass(),
                    "сенсор зданий сместился у жреца с индекса "
                            + (baseCount + UnitPriest.OWN_SENSOR_COUNT + i));
        }
    }

    // Размер входа сети обязан покрывать полный список сенсоров, иначе часть сенсоров
    // молча не доходит до сети (CommandThink читает min(sensors, входной слой)).
    @Test
    public void neuroNetInputMatchesFullSensorList()
    {
        TestUnit unit = new TestUnit(0, 0);
        UnitPriest priest = new UnitPriest(0, 0);

        assertEquals(BattleUnitCommon.SENSOR_COUNT, unit.CreateSensors().size());
        assertEquals(BattleUnitCommon.SENSOR_COUNT + UnitPriest.OWN_SENSOR_COUNT,
                priest.CreateSensors().size());
    }

    // Сеть старого сохранения меньше нового списка сенсоров (живые доноры — 29 входов).
    // Команда «подумать» обязана отработать как раньше: пишутся только первые N входов.
    @Test
    public void smallerSavedNetworkStillThinksWithLongerSensorList()
    {
        TestUnit unit = new TestUnit(0, 0);
        unit.setFraction(new Fraction("Red", null));

        int oldInputCount = CommandThink.CreateBaseSensors().size() - 1;
        NeuroNet small = new NeuroNet();
        small.GenerateAddLayer(oldInputCount, true, false);
        small.GenerateAddLayer(CommandThink.COMMAND_COUNT, false, true);
        small.Compile();
        small.RandomWeights();
        unit.setNeuroNet(small);

        // Живой мир нужен: выход «атакует цель» при отсутствии цели ищет ближайшего врага.
        GameWorld world = new GameWorld();
        world.AddUnit(unit);

        assertTrue(new CommandThink(unit.CreateSensors()).Execute(unit, world));
        assertTrue(unit.getCommandsQueueSize() > 0, "команда должна выбраться из прежних входов");
    }

    // Обратная проверка: сеть полного размера обязана получать сигналы блока зданий —
    // иначе новый набор сенсоров доходит только до списка, но не до весов.
    @Test
    public void fullSizeNetworkReceivesBuildingTypeSignals()
    {
        TestUnit unit = new TestUnit(0, 0);
        unit.setFraction(new Fraction("Red", null));
        BuildingGoldMine mine = new BuildingGoldMine(100, 0);
        mine.setFraction(new Fraction("Blue", null));

        GameWorld world = new GameWorld();
        world.AddUnit(unit);
        world.AddUnit(mine);
        unit.setTargetObject(mine);
        unit.setSightRange(300);
        world.UpdateFogOfWar(); // без разведки цель не видима и сенсоры молчат осознанно.

        NeuroNet net = BattleUnitCommon.CreateNeuroNetUnit();
        unit.setNeuroNet(net);
        new CommandThink(unit.CreateSensors()).Execute(unit, world);

        ArrayList<Neuron> inputs = net.GetLayers().get(0).GetNeurons();
        int baseCount = CommandThink.CreateBaseSensors().size();
        assertEquals(1.0, inputs.get(baseCount + 2).GetSignal(), 1e-9,
                "вход «Цель - золотая шахта» должен загореться");
        assertEquals(0.0, inputs.get(baseCount).GetSignal(), 1e-9, "вход «Цель - ядро» молчит");
        assertEquals(0.0, inputs.get(baseCount + 8).GetSignal(), 1e-9,
                "вход «Цель - барбарский лагерь» молчит");
    }

    // То же через реальный сериализатор: донорские файлы на диске меньше нынешнего
    // набора сенсоров (замеренно 29 входов против 39) и обязаны читаться и думать.
    @Test
    public void oldSaveFileLoadsWithLongerSensorList() throws Exception
    {
        java.io.File dir = java.nio.file.Files.createTempDirectory("wow-building-sensors").toFile();
        try
        {
            NeuroNet old = new NeuroNet();
            old.GenerateAddLayer(CommandThink.CreateBaseSensors().size() - 1, true, false);
            old.GenerateAddLayer(CommandThink.COMMAND_COUNT, false, true);
            old.Compile();
            old.RandomWeights();
            String path = new java.io.File(dir, "Swordman.xml").getAbsolutePath();
            old.SaveToFile(path);
            assertTrue(new java.io.File(path).exists(), "старая сеть должна сохраниться");

            TestUnit unit = new TestUnit(0, 0);
            unit.setFraction(new Fraction("Red", null));
            NeuroNet loaded = new NeuroNet();
            assertTrue(loaded.LoadFromFile(path), "файл прежней версии обязан загрузиться");
            unit.setNeuroNet(loaded);

            GameWorld world = new GameWorld();
            world.AddUnit(unit);
            assertTrue(new CommandThink(unit.CreateSensors()).Execute(unit, world));
            assertTrue(unit.getCommandsQueueSize() > 0, "сеть из старого файла продолжает думать");
        }
        finally
        {
            for (java.io.File f : dir.listFiles())
            {
                f.delete();
            }
            dir.delete();
        }
    }

    private static ArrayList<SensorCommon> priestOwnSensors()    {
        ArrayList<SensorCommon> own = new ArrayList<SensorCommon>();
        own.add(new SensorWoundedAllyUp());
        own.add(new SensorWoundedAllyRight());
        own.add(new SensorWoundedAllyDown());
        own.add(new SensorWoundedAllyLeft());
        own.add(new SensorOwnMana());
        return own;
    }
}
