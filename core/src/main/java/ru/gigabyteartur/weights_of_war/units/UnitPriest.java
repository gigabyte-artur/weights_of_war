package ru.gigabyteartur.weights_of_war.units;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import ru.gigabyteartur.weights_of_war.GameWorld;
import ru.gigabyteartur.weights_of_war.buildings.BuildingCore;
import ru.gigabyteartur.weights_of_war.commands.CommandHealNearestWounded;
import ru.gigabyteartur.weights_of_war.commands.CommandThink;
import ru.gigabyteartur.weights_of_war.Sensors.SensorCommon;
import ru.gigabyteartur.weights_of_war.Sensors.SensorOwnMana;
import ru.gigabyteartur.weights_of_war.Sensors.SensorWoundedAllyDown;
import ru.gigabyteartur.weights_of_war.Sensors.SensorWoundedAllyLeft;
import ru.gigabyteartur.weights_of_war.Sensors.SensorWoundedAllyRight;
import ru.gigabyteartur.weights_of_war.Sensors.SensorWoundedAllyUp;
import ru.gigabyteartur.weights_of_war.neuro_net.DenseLayer;
import ru.gigabyteartur.weights_of_war.neuro_net.NeuroNet;

import java.util.ArrayList;

// Юнит-жрец: поддержка фракции, канально лечит раненых союзников, расходуя ману.
public class UnitPriest extends BattleUnitCommon
{
    public final static int DEFAULT_WIDTH = 25;             // Ширина юнита.
    public final static int DEFAULT_HEIGHT = 25;            // Высота юнита.
    public final static int DEFAULT_HP = 80;                // Здоровье юнита по умолчанию.
    public final static int DEFAULT_SPEED = 90;             // Скорость юнита по умолчанию.
    public final static int DEFAULT_DAMAGE = 0;             // Урон.
    public final static int DEFAULT_ATTACK_RANGE = 0;       // Дальность атаки.
    public final static int DEFAULT_SIGHT_RANGE = 150;      // Дальность обзора; он же радиус лечения. Как у бойцов и меньше разведчика.

    public final static int DEFAULT_ARMOR = 0;              // Броня юнита по умолчанию.

    public final static float HEAL_PER_SECOND = 2f;         // Скорость лечения, HP/сек.
    public final static float MANA_PER_HEAL = 1f;           // Расход маны за 1 HP лечения.
    public final static float MANA_MAX = 2f * UnitSwordman.DEFAULT_HP * MANA_PER_HEAL;              // Максимальная мана (200).
    public final static float MANA_REGEN_PER_SECOND = MANA_MAX / (2f * BuildingCore.PRODUCTION_INTERVAL); // Реген маны (≈1.67 HP/сек).
    public final static float MIN_MANA_TO_HEAL = 10f;       // Порог маны, ниже которого лечение невозможно.
    public final static int MAX_HEALERS_PER_TARGET = 3;     // Максимум жрецов, одновременно лечащих одну цель.
    public final static float HEAL_INTERRUPT_DURATION = 0.5f; // Длительность прерывания лечения при получении урона, сек.
    public final static int HEAL_FIT_MULTIPLIER = 4;        // Множитель фита за факт лечения (критический союзник удваивает сверх него).
    public final static int NEAR_WOUNDED_FIT_PER_SECOND = 10; // Фит за игровую секунду, когда раненый союзник в поле зрения и маны хватает.

    private float mana = MANA_MAX;               // Текущая мана.
    private float manaRemainder = 0f;            // Накопленная дробная мана для регена.
    private boolean healingThisTick = false;     // Лечил ли жрец в текущем тике.
    private BattleUnitCommon healTarget;         // Текущая цель лечения.
    private float healInterruptTimer = 0f;       // Оставшееся время прерывания лечения после урона.
    private float nearWoundedTimer = 0f;         // Накопленные игровые секунды для проверки близости раненых.

    public UnitPriest()
    {
        super();
        Init();
    }

    public UnitPriest(int x, int y)
    {
        super(x, y);
        Init();
    }

    @Override
    public void SetMainTexture()
    {
        SetUnitTexture("priest.png");
    }

    // Текущее количество маны.
    public float getMana()
    {
        return mana;
    }

    // Устанавливает ману, ограничивая диапазоном [0, MANA_MAX].
    public void setMana(float mana)
    {
        if (mana < 0)
        {
            mana = 0;
        }
        if (mana > MANA_MAX)
        {
            mana = MANA_MAX;
        }
        this.mana = mana;
    }

    // Процент маны от 0 до 100.
    public int getManaPercent()
    {
        if (MANA_MAX <= 0)
        {
            return 0;
        }
        return (int) Math.round((mana * 100.0) / MANA_MAX);
    }

    // Помечает, что жрец лечил в текущем тике (блокирует реген маны).
    public void setHealingThisTick(boolean healingThisTick)
    {
        this.healingThisTick = healingThisTick;
    }

    // Текущая цель лечения (или null, если жрец никого не лечит).
    public BattleUnitCommon getHealTarget()
    {
        return healTarget;
    }

    // Устанавливает текущую цель лечения.
    public void setHealTarget(BattleUnitCommon healTarget)
    {
        this.healTarget = healTarget;
    }

    // Прервано ли лечение (жрец получил урон и ещё не может лечить).
    public boolean isHealInterrupted()
    {
        return healInterruptTimer > 0f;
    }

    // При получении урона прерываем лечение на заданное время.
    @Override
    public void MarkAttacked()
    {
        super.MarkAttacked();
        healInterruptTimer = HEAL_INTERRUPT_DURATION;
    }

    // Обновление: реген маны идёт только когда жрец в этом тике не лечил.
    @Override
    public void Update(GameWorld world)
    {
        healingThisTick = false;
        super.Update(world);

        if (IsDead())
        {
            return;
        }

        // Убывание таймера прерывания лечения.
        if (healInterruptTimer > 0f)
        {
            healInterruptTimer = Math.max(0f, healInterruptTimer - Gdx.graphics.getDeltaTime() * world.getGameSpeed());
        }

        // Награда за близость к раненым: раз в игровую секунду, если раненый союзник,
        // которого жрец реально видит и мог бы полечить, в радиусе обзора, а маны хватает
        // на лечение. Это тот же критерий, что у приказа лечения, — никаких внешних подсказок.
        nearWoundedTimer += Gdx.graphics.getDeltaTime() * world.getGameSpeed();
        if (nearWoundedTimer >= 1f)
        {
            nearWoundedTimer -= 1f;
            if (CanSenseWoundedAlly(world))
            {
                IncreaseFit(NEAR_WOUNDED_FIT_PER_SECOND, FitType.NEAR_WOUNDED);
            }
        }

        if (!healingThisTick)
        {
            manaRemainder += MANA_REGEN_PER_SECOND * Gdx.graphics.getDeltaTime() * world.getGameSpeed();
            int regen = (int) manaRemainder;
            if (regen > 0)
            {
                manaRemainder -= regen;
                setMana(mana + regen);
            }
        }
    }

    // Видит ли жрец раненого союзника, которого сам мог бы полечить: тот же поиск цели,
    // что использует приказ лечения (радиус обзора, фильтрация по лимиту целителей).
    private boolean CanSenseWoundedAlly(GameWorld world)
    {
        boolean visible = false;
        if (mana > MIN_MANA_TO_HEAL)
        {
            BattleUnitCommon wounded = world.FindMostWoundedAlly(this, getSightRange(), MAX_HEALERS_PER_TARGET);
            if (wounded != null)
            {
                visible = true;
            }
        }
        return visible;
    }

    // Свои сенсоры жреца: 4 направления к раненым союзникам + процент маны. Входят в сеть
    // сразу за базовым набором и перед блоком назначения зданий, поэтому сохранённые сети
    // жреца читают их на прежних местах.
    @Override
    protected ArrayList<SensorCommon> CreateOwnSensors()
    {
        ArrayList<SensorCommon> sensors = new ArrayList<SensorCommon>();
        sensors.add(new SensorWoundedAllyUp());
        sensors.add(new SensorWoundedAllyRight());
        sensors.add(new SensorWoundedAllyDown());
        sensors.add(new SensorWoundedAllyLeft());
        sensors.add(new SensorOwnMana());
        return sensors;
    }

    // Сколько своих сенсоров жрец добавляет к базовому набору.
    public final static int OWN_SENSOR_COUNT = 5;

    // Формирует нейросеть жреца: вход = базовые сенсоры + свои + блок назначения зданий,
    // 2 скрытых слоя по 20, выход — общий реестр команд сети (CommandThink.COMMAND_COUNT).
    // Размер входа считается от набора сенсоров, а не литералом: при добавлении базового
    // сенсора литерал молча обрезал бы последние сенсоры жреца.
    public static NeuroNet CreateNeuroNetPriest()
    {
        NeuroNet neuroNet = new NeuroNet();

        // Входной слой.
        neuroNet.GenerateAddLayer(SENSOR_COUNT + OWN_SENSOR_COUNT, true, false);

        // Скрытые полносвязные слои.
        for (int i = 0; i < 2; i++)
        {
            DenseLayer hiddenLayer = new DenseLayer();
            hiddenLayer.GenerateLayer(20, false, false);
            neuroNet.AddLayer(hiddenLayer);
        }

        // Выходной слой.
        neuroNet.GenerateAddLayer(CommandThink.COMMAND_COUNT, false, true);
        neuroNet.AddMemoryLayer(BattleUnitCommon.MEMORY_COUNT);
        neuroNet.Compile();
        neuroNet.RandomWeights();

        return neuroNet;
    }

    // Отрисовка: базовая + полоска маны.
    @Override
    public void Show(SpriteBatch batch)
    {
        DrawHealLine(batch);
        super.Show(batch);
        DrawManaBar(batch);
    }

    // Отрисовка синей полоски маны под полоской здоровья.
    private void DrawManaBar(SpriteBatch batch)
    {
        float barWidth = getWidth();
        float barHeight = 5f;
        float barX = getX();
        float barY = getY() - barHeight - 3f - barHeight - 3f;   // ниже полоски здоровья.

        float manaRatio = (MANA_MAX > 0) ? mana / MANA_MAX : 0f;
        if (manaRatio < 0f)
        {
            manaRatio = 0f;
        }
        if (manaRatio > 1f)
        {
            manaRatio = 1f;
        }

        // Тёмный фон полоски.
        batch.setColor(0.2f, 0.2f, 0.2f, 1f);
        batch.draw(getWhitePixel(), barX, barY, barWidth, barHeight);

        // Синяя часть — текущая мана.
        batch.setColor(Color.BLUE);
        batch.draw(getWhitePixel(), barX, barY, barWidth * manaRatio, barHeight);

        batch.setColor(Color.WHITE);
    }

    // Отрисовка пунктирной линии от жреца к текущей цели лечения — только в режиме отладки.
    private void DrawHealLine(SpriteBatch batch)
    {
        if (!GameWorld.getDebugMode())
        {
            return;
        }
        if (!(GetCurrentCommand() instanceof CommandHealNearestWounded))
        {
            return;
        }
        DrawDottedLineTo(batch, healTarget, Color.GREEN);
    }

    // Установка размеров по умолчанию.
    private void SetDefaultSize()
    {
        this.setWidthHeight(DEFAULT_WIDTH, DEFAULT_HEIGHT);
    }

    // Установка здоровья по умолчанию.
    private void SetDefaultHP()
    {
        this.setInitialHealth(DEFAULT_HP);
    }

    private void SetDefaultSpeed()
    {
        this.setSpeed(DEFAULT_SPEED);
    }

    private void SetDefaultDamage()
    {
        this.setDamage(DEFAULT_DAMAGE);
    }

    private void SetDefaultRange()
    {
        this.setAttackRange(DEFAULT_ATTACK_RANGE);
    }

    private void SetDefaultSightRange()
    {
        this.setSightRange(DEFAULT_SIGHT_RANGE);
    }

    private void SetDefaultArmor()
    {
        this.setArmor(DEFAULT_ARMOR);
    }

    // Инициализация юнита при создании.
    private void Init()
    {
        SetMainTexture();
        ResetDefaults();
    }

    // Переинициализирует юнита на новой позиции (для переиспользования мёртвого объекта).
    public void Reset(int x, int y)
    {
        setXY(x, y);
        ClearCommands();
        ResetDefaults();
    }

    // Сбрасывает боевые параметры юнита к значениям по умолчанию.
    private void ResetDefaults()
    {
        SetDefaultSize();
        SetDefaultHP();
        SetDefaultSpeed();
        SetDefaultDamage();
        SetDefaultRange();
        SetDefaultSightRange();
        SetDefaultArmor();
        this.setMaxHealth(getHealth());
        this.mana = MANA_MAX;
        this.manaRemainder = 0f;
        this.healTarget = null;
        this.healInterruptTimer = 0f;
        this.nearWoundedTimer = 0f;
    }

    // Цвет фона класса: жёлтый.
    @Override
    public Color GetClassColor()
    {
        return Color.YELLOW;
    }

    // Название класса.
    @Override
    public String GetClassName()
    {
        return "Жрец";
    }

}
