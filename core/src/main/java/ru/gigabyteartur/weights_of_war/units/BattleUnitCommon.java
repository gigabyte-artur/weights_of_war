package ru.gigabyteartur.weights_of_war.units;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import ru.gigabyteartur.weights_of_war.BattleObject;
import ru.gigabyteartur.weights_of_war.PlacedObject;
import ru.gigabyteartur.weights_of_war.Sensors.SensorCommon;
import ru.gigabyteartur.weights_of_war.commands.CommandAttackTarget;
import ru.gigabyteartur.weights_of_war.commands.CommandMove;
import ru.gigabyteartur.weights_of_war.commands.CommandThink;
import ru.gigabyteartur.weights_of_war.commands.CommandUnit;
import ru.gigabyteartur.weights_of_war.commands.OrderTracker;
import ru.gigabyteartur.weights_of_war.GameWorld;
import ru.gigabyteartur.weights_of_war.TextureCache;
import ru.gigabyteartur.weights_of_war.brains.UnitBrain;
import ru.gigabyteartur.weights_of_war.neuro_net.DenseLayer;
import ru.gigabyteartur.weights_of_war.neuro_net.NeuroNet;
import ru.gigabyteartur.weights_of_war.training.FitnessPolicy;
import ru.gigabyteartur.weights_of_war.training.StandardFitness;
import java.util.ArrayList;

// Базовый класс боевого юнита.
public abstract class BattleUnitCommon extends BattleObject
{

    public final static float HEALTH_REGEN_PER_SECOND = 1f;  // Скорость восстановления здоровья, HP/сек.
    public final static float WOUNDED_HEALTH_FRACTION = 0.2f; // Доля HP, ниже которой юнит считается сильно раненым.
    public final static float MAX_BOIDS = 0.6f;              // Максимальная длина суммарного boids-вектора (чтобы не перебивал движение к цели).
    public final static float STUCK_THRESHOLD = 4f;          // Порог застревания, после которого юнит отлипает от затора.
    public final static float ATTACKED_DECAY_PER_SECOND = 30f;  // Скорость затухания сигнала «под атакой», ед./сек.
    public final static float CRITICAL_HEALTH_FRACTION = 0.2f;  // Порог критического здоровья (менее 20% от максимума).
    public final static int KILL_FIT_BONUS = 100;              // Разовый бонус фитнесса за уничтожение вражеского юнита.
    public final static int CAPTURE_FIT_BONUS = 100;           // Разовый бонус фитнесса за захват золотой шахты.
    public final static float STUCK_FIT_PER_SECOND = 2f / 3f;       // Штраф фитнесса за каждую секунду застревания.
    public final static float DECISION_INTERVAL_SEC = 0.25f;   // Минимальный интервал между решениями юнита, игровых секунд.
    // Число входов сети обычного юнита: базовый набор плюс блок назначения зданий.
    // Считается от наборов сенсоров, а не литералом: литерал молча обрезал бы новые входы.
    public final static int SENSOR_COUNT = CommandThink.CreateBaseSensors().size()
            + CommandThink.BUILDING_TYPE_SENSOR_COUNT;

    // Число нейронов слоя памяти: он видит сенсоры текущего кадра и выход
    // прошлого решения, то есть даёт сети состояние между вызовами.
    // 15 вместо 8: эксперимент — проверяем, помогает ли более широкий слой памяти
    // удерживать стратегию между решениями.
    public final static int MEMORY_COUNT = 15;

    // Срок жизни юнита: застой — это долг, а не приговор.
    //   * каждая волна без прогресса добавляет к долгу одну волну;
    //   * заработанный фит гасит долг: STAGNATION_FIT_PER_WAVE фита = одна волна;
    //   * банк кредита ограничен STAGNATION_MAX_EXTRA_WAVES волнами, поэтому один
    //     удачный всплеск не покупает бессмертия, а мелкая подработка (+1 фита за
    //     волну) не спасает вовсе — раньше именно она давала бессмертие, потому что
    //     фит «изменялся» и счётчик обнулялся.
    public final static int STAGNATION_BASE_WAVES = 4;         // Базовое терпение до смерти, волн.
    public final static int STAGNATION_FIT_PER_WAVE = 50;      // Сколько фита оплачивает одну волну застоя.
    public final static int STAGNATION_MAX_EXTRA_WAVES = 8;    // Потолок банка кредита (лишние волны сверх базы).

    public enum FitType {
        DAMAGE_TO_UNITS,        // урон по юнитам.
        DAMAGE_TO_BUILDINGS,    // урон по зданиям.
        BLOCKED_ENEMY_DAMAGE,   // заблокированный урон от врага.
        HEALED_ALLIES,          // вылеченные союзники (жрец).
        KILLED_ENEMY_UNIT,      // уничтожение вражеского юнита.
        CAPTURED_BUILDING,      // захват золотой шахты (здание не разрушено, а сменило владельца).
        SCOUTING,               // разведка (разведчик).
        STUCK_PENALTY,          // штраф за застревание (свой у каждого типа юнитов).
        NEAR_WOUNDED,           // близость к раненым союзникам в поле зрения (жрец).
        SCOUTING_COMBAT         // боевая разведка (разведчик): враг или нейтрал в поле зрения.
    };

    private int target_x;                       // координаты цели.
    private int target_y;                       // координаты цели.
    private BattleObject targetObject;          // объект-цель (юнит или здание).
    private int speed = 1;                      // скорость перемещения юнита.
    private int damage = 10;                    // урон, наносимый юнитом.
    private int attackRange = 100;              // радиус атаки юнита
    private float movementRemainder = 0f;       // накопленное дробное смещение.
    private float healthRegenRemainder = 0f;    // накопленное дробное восстановление здоровья.
    private int GenerationNumber = 0;           // номер поколения юнита.
    private NeuroNet neuroNet;                  // нейросеть юнита.
    private static final FitnessPolicy STANDARD_FITNESS = new StandardFitness();
    private GameWorld owningWorld;
    private int fit = 0;                        // Значение фитнесс-функции.
    private int lastFit = 0;                    // Фит на прошлой проверке (для расчёта прогресса за волну).
    private float stagnationDebt = 0f;          // Долг застоя в волнах: волна без прогресса +1, заработанный фит его гасит.
    private float stuck = 0f;                   // Накопленное время застревания, сек.
    private float stuckPenaltyRemainder = 0f;   // Незачтённый штраф за застревание, ед. фитнесса (переживает сброс stuck).
    private float attacked = 0f;                // Сигнал «под атакой» (0..100, затухает со временем).
    private float decisionCooldown = 0f;        // Сколько игровых секунд ещё нельзя принимать новое решение.
    // Механизм приказов: срок жизни решения, его прерывания и переиздание команды.
    // Очередь команд остаётся здесь — приказ лишь решает, чем её наполнять.
    private final OrderTracker order = new OrderTracker();
    // Мозг юнита. null — юнит эволюционный: решение выдаёт нейросеть.
    // Не-null — юнит играет по вписанной стратегии, и сеть не участвует вовсе.
    private UnitBrain brain = null;
    // Держится ли ещё действие, выбранное вписанной стратегией. Аналог живого
    // приказа у обученного юнита: пока действие держится, мозг спрашивают сразу,
    // без паузы «на подумать», и юнит движется непрерывно, а не шагами с простоями.
    private boolean scriptedContinues = false;
    // Путь закрашенной текстуры юнита: по нему же находится и прозрачная копия
    // («transparent/» + путь). null — у юнита нет текстуры-двойника, рисуется mainTexture.
    private String texturePath = null;
    private ArrayList<CommandUnit> commandsQueue = new ArrayList<CommandUnit>();        // очередь команд.

    protected float separationRadius = 30f;      // Радиус отталкивания от союзников (boids).
    protected float separationWeight = 1.5f;     // Вес отталкивания от союзников.
    protected float cohesionWeight = 0f;         // Вес притяжения к центру масс (0 = выключено).
    protected float alignmentWeight = 0f;        // Вес выравнивания по соседям (0 = выключено).

    public BattleUnitCommon()
    {
        super();
    }

    public BattleUnitCommon(int x, int y)
    {
        super(x, y);
    }

    public void setTarget(int x, int y)
    {
        this.target_x = x;
        this.target_y = y;
    }

    public int getTargetX()
    {
        return target_x;
    }

    public int getTargetY()
    {
        return target_y;
    }

    // Возвращает объект-цель (юнит или здание) или null, если цель не выбрана.
    public BattleObject getTargetObject()
    {
        return targetObject;
    }

    // Устанавливает объект-цель.
    public void setTargetObject(BattleObject targetObject)
    {
        this.targetObject = targetObject;
    }

    // Возвращает объект-цель, если он жив и видим фракции юнита (иначе null).
    // Используется сенсорами, чтобы нейросеть «не видела» скрывшуюся или мёртвую цель.
    // Если мир не задан (в тестах), проверка видимости пропускается.
    public BattleObject getVisibleTargetObject(GameWorld world)
    {
        if (targetObject == null || targetObject.IsDead())
        {
            return null;
        }
        if (world != null && !world.IsVisible(getFraction(), targetObject))
        {
            return null;
        }
        return targetObject;
    }

    public void setSpeed(int speed)
    {
        this.speed = speed;
    }

    public void setSeparationRadius(float separationRadius)
    {
        this.separationRadius = separationRadius;
    }

    public void setSeparationWeight(float separationWeight)
    {
        this.separationWeight = separationWeight;
    }

    public void setCohesionWeight(float cohesionWeight)
    {
        this.cohesionWeight = cohesionWeight;
    }

    public void setAlignmentWeight(float alignmentWeight)
    {
        this.alignmentWeight = alignmentWeight;
    }

    // Возвращает накопленное время застревания (сек).
    public float getStuck()
    {
        return stuck;
    }

    // Возвращает текущий сигнал «под атакой» (0..100).
    public float getAttacked()
    {
        return attacked;
    }

    // Отмечает, что юнит атакован — поднимает сигнал «под атакой» до максимума.
    public void MarkAttacked()
    {
        attacked = 100f;
    }

    // При смерти юнита его очередь команд очищается.
    @Override
    public void setHealth(int health)
    {
        boolean died = getHealth() > 0 && health <= 0;
        super.setHealth(health);
        if (health <= 0)
        {
            commandsQueue.clear();
            if (died && owningWorld != null) owningWorld.RecordUnitResult(this);
        }
    }

    public void AttachToWorld(GameWorld world)
    {
        owningWorld = world;
    }

    // Обработка очереди команд.
    @Override
    public void Update(GameWorld world)
    {
        // Мёртвый юнит не выполняет команды.
        if (IsDead())
        {
            commandsQueue.clear();
            return;
        }

        // Восстановление здоровья: базовую скорость задают правила мира (у раненого
        // юнита стенда отступления она выше — иначе долечивание длиннее его жизни
        // под ударом и отход физически невозможен), ускоренное захваченными
        // медицинскими палатками фракции — множителем считает GameWorld. Пока горит
        // сигнал «под атакой», правила мира могут делить реген (стенд режима 10:
        // держать бой в критическом состоянии дороже, дезэнгейджить выгоднее).
        float regenRate = world.getRules().getHealthRegenPerSecond()
                * world.GetFactionRegenMultiplier(getFraction());
        if (attacked > 0f)
        {
            regenRate /= world.getRules().getAttackedRegenDivisor();
        }
        healthRegenRemainder += regenRate * Gdx.graphics.getDeltaTime() * world.getGameSpeed();
        int regen = (int) healthRegenRemainder;
        if (regen > 0)
        {
            healthRegenRemainder -= regen;
            int newHealth = Math.min(getMaxHealth(), getHealth() + regen);
            setHealth(newHealth);
        }

        float delta = Gdx.graphics.getDeltaTime() * world.getGameSpeed();

        // Решение — тратящийся ресурс: новое намерение берётся не чаще, чем раз в
        // DECISION_INTERVAL_SEC игровых секунд. Раньше пустая очередь сама по себе была
        // приглашением думать, поэтому юнит мог менять намерение каждый кадр: выбор цели
        // (один кадр) и удар (много кадров) стоили одинаково, и обязательство не окупалось.
        if (decisionCooldown > 0f)
        {
            decisionCooldown -= delta;
        }

        // Событие важнее расписания: если приказ перестал соответствовать полю боя,
        // остаток срока сгорает и юнит думает заново.
        if (order.Advance(delta, this, world))
        {
            ClearCommands();
        }

        if (commandsQueue.isEmpty())
        {
            if (order.IsActive())
            {
                // Приказ жив, а конкретная команда исчерпалась: переиздаём ту же команду
                // (следующие 30 px, следующий шаг к цели), не спрашивая сеть заново.
                CommandUnit repeated = order.Reissue(this, world);
                if (repeated != null)
                {
                    commandsQueue.add(repeated);
                }
            }
            else if (brain != null)
            {
                // Вписанная стратегия решает вместо сети. Держащееся действие
                // продолжается без паузы — ровно так же, как живой приказ у
                // обученного юнита переиздаётся через OrderTracker. Разовое
                // действие («выбрать цель») ждёт кулдаун, чтобы темп решений
                // сравнивался честно.
                if (scriptedContinues || decisionCooldown <= 0f)
                {
                    CommandUnit decided = brain.Decide(this, world);
                    if (decided != null)
                    {
                        AddCommand(decided);
                        scriptedContinues = decided.IsPersistentOrder();
                    }
                    else
                    {
                        scriptedContinues = false;
                    }
                    decisionCooldown = DECISION_INTERVAL_SEC;
                }
            }
            else if (decisionCooldown <= 0f)
            {
                // Если команд нет и кулдаун истёк — добавляем команду «подумать».
                commandsQueue.add(new CommandThink(CreateSensors()));
                decisionCooldown = DECISION_INTERVAL_SEC;
            }
        }

        // Очередь может остаться пустой, пока идёт кулдаун: тогда юнит просто ничего не делает.
        if (!commandsQueue.isEmpty())
        {
            CommandUnit command = commandsQueue.get(0);
            if (command.Execute(this, world))
            {
                commandsQueue.remove(0);
            }
        }

        // Если застрял слишком долго — сбрасываем команду и отлипаем от затора.
        if (stuck > STUCK_THRESHOLD)
        {
            ClearCommands();
            order.End();
            AddCommand(EscapeCommand(world));
            stuck = 0f;
        }

        // Затухание сигнала «под атакой».
        attacked = Math.max(0f, attacked - ATTACKED_DECAY_PER_SECOND * Gdx.graphics.getDeltaTime() * world.getGameSpeed());
    }

    // Начинает приказ: запоминает, каким выходом сети он выбран, и назначает срок.
    // Разовые команды (выбор цели) приказом не становятся — иначе юнит «обязался»
    // выбирать цель на десять секунд и просто стоял. Сам механизм — в OrderTracker.
    public void BeginOrder(int index, CommandUnit command)
    {
        order.Begin(index, command);
    }

    // Снимает приказ: следующий тик с пустой очередью снова спросит сеть.
    public void EndOrder()
    {
        order.End();
    }

    // Жив ли сейчас приказ.
    public boolean hasActiveOrder()
    {
        return order.IsActive();
    }

    // Сколько игровых секунд ещё нельзя принимать новое решение (для тестов).
    public float getDecisionCooldown()
    {
        return decisionCooldown;
    }

    // Индекс выходного нейрона действующего приказа (-1, если приказа нет).
    public int getOrderIndex()
    {
        return order.GetIndex();
    }

    // Сколько игровых секунд приказу осталось жить.
    public float getOrderRemaining()
    {
        return order.GetRemaining();
    }

    // Возвращает команду «отлипания» от затора: уход по вектору отталкивания от союзников (или случайно, если соседей нет).
    private CommandUnit EscapeCommand(GameWorld world)
    {
        float[] separation = CalculateSeparation(world);
        float sx = separation[0];
        float sy = separation[1];
        float length = (float) Math.sqrt(sx * sx + sy * sy);

        int escapeDistance = (int) (separationRadius * 2);
        int targetX;
        int targetY;

        if (length > 0.01f)
        {
            float ux = sx / length;
            float uy = sy / length;
            targetX = getX() + Math.round(ux * escapeDistance);
            targetY = getY() + Math.round(uy * escapeDistance);
        }
        else
        {
            // Нет близких союзников — случайное направление.
            int direction = (int) (Math.random() * 4);
            switch (direction)
            {
                case 0:  targetX = getX();               targetY = getY() + escapeDistance; break;
                case 1:  targetX = getX();               targetY = getY() - escapeDistance; break;
                case 2:  targetX = getX() - escapeDistance; targetY = getY();              break;
                default: targetX = getX() + escapeDistance; targetY = getY();              break;
            }
        }

        return new CommandMove(targetX, targetY);
    }

    // Полный набор сенсоров юнита: базовый, затем свои сенсоры его класса, затем блок
    // назначения здания цели. Порядок — контракт совместимости: сохранённая сеть читает
    // входы по индексу, поэтому новые сенсоры добавляются только в конец.
    public ArrayList<SensorCommon> CreateSensors()
    {
        ArrayList<SensorCommon> sensors = CommandThink.CreateBaseSensors();
        sensors.addAll(CreateOwnSensors());
        sensors.addAll(CommandThink.CreateBuildingTypeSensors());
        return sensors;
    }

    // Сенсоры конкретного класса юнита, вставляются между базовым набором и блоком
    // назначения зданий, чтобы блок не сдвигал выученные индексы старых сохранений.
    protected ArrayList<SensorCommon> CreateOwnSensors()
    {
        return new ArrayList<SensorCommon>();
    }

    // Шаг перемещения юнита к цели с учётом занятых областей и boids-коррекции направления.
    public void MoveToTarget(GameWorld world)
    {
        int dx = target_x - getX();
        int dy = target_y - getY();

        if (dx == 0 && dy == 0)
        {
            return;
        }

        float distance = (float) Math.sqrt(dx * dx + dy * dy);

        // Накопление дробного смещения: юнит проходит speed пикселей в секунду.
        // Раненые юниты (ниже WOUNDED_HEALTH_FRACTION HP) при правиле мира >1 движутся
        // быстрее — стенд режима 10: без этого побег не рвёт контакт с тем же по
        // скорости преследователем и «отход → долечился → вернулся» невыполним.
        float moveSpeed = speed;
        if (getMaxHealth() > 0 && getHealth() * 1.0 / getMaxHealth() < WOUNDED_HEALTH_FRACTION)
        {
            moveSpeed *= world.getRules().getWoundedSpeedMultiplier();
        }
        movementRemainder += moveSpeed * Gdx.graphics.getDeltaTime() * world.getGameSpeed();
        int step = (int) movementRemainder;
        movementRemainder -= step;

        if (step <= 0)
        {
            return;
        }

        // Цель ближе одного шага — двигаемся прямо к ней без boids-коррекции.
        if (distance <= step)
        {
            if (!TryMove(world, getX() + dx, getY() + dy))
            {
                AccumulateStuck(Gdx.graphics.getDeltaTime() * world.getGameSpeed());
            }
            return;
        }

        // Единичный вектор направления к цели (seek).
        float seekX = dx / distance;
        float seekY = dy / distance;

        // Суммарный boids-вектор.
        float boidsX = 0;
        float boidsY = 0;

        // Отталкивание от близких союзников.
        float[] separation = CalculateSeparation(world);
        boidsX += separation[0] * separationWeight;
        boidsY += separation[1] * separationWeight;

        // Во время атаки притяжение и выравнивание гасим, чтобы не стягивать юнита с цели.
        float groupFactor = IsCurrentlyAttacking(distance) ? 0.5f : 1f;

        // Притяжение к центру масс союзников (только если включено).
        if (cohesionWeight > 0)
        {
            float[] cohesion = CalculateCohesion(world);
            boidsX += cohesion[0] * cohesionWeight * groupFactor;
            boidsY += cohesion[1] * cohesionWeight * groupFactor;
        }

        // Выравнивание по направлению движения союзников (только если включено).
        if (alignmentWeight > 0)
        {
            float[] alignment = CalculateAlignment(world);
            boidsX += alignment[0] * alignmentWeight * groupFactor;
            boidsY += alignment[1] * alignmentWeight * groupFactor;
        }

        // Ограничиваем длину boids-вектора, чтобы он не перебивал движение к цели.
        float boidsLength = (float) Math.sqrt(boidsX * boidsX + boidsY * boidsY);
        if (boidsLength > MAX_BOIDS)
        {
            float scale = MAX_BOIDS / boidsLength;
            boidsX *= scale;
            boidsY *= scale;
        }

        // Итоговое направление движения: цель + boids.
        float finalX = seekX + boidsX;
        float finalY = seekY + boidsY;
        float finalLength = (float) Math.sqrt(finalX * finalX + finalY * finalY);
        if (finalLength == 0)
        {
            // seek и boids взаимоуничтожились — считаем это застреванием.
            AccumulateStuck(Gdx.graphics.getDeltaTime() * world.getGameSpeed());
            return;
        }
        finalX /= finalLength;
        finalY /= finalLength;

        int stepX = Math.round(finalX * step);
        int stepY = Math.round(finalY * step);

        // Гарантируем шаг хотя бы на 1 px по доминирующей оси, чтобы юнит не замирал.
        if (stepX == 0 && stepY == 0)
        {
            if (Math.abs(finalX) >= Math.abs(finalY))
            {
                stepX = (finalX >= 0) ? 1 : -1;
            }
            else
            {
                stepY = (finalY >= 0) ? 1 : -1;
            }
        }

        // Пытаемся переместиться с обходом препятствий (скольжением по осям).
        if (!TryMove(world, getX() + stepX, getY() + stepY))
        {
            AccumulateStuck(Gdx.graphics.getDeltaTime() * world.getGameSpeed());
        }
    }

    // Фиксирует застревание длиной deltaSeconds игровых секунд.
    // Счётчик эпизода (stuck) сбрасывается при первом же удачном шаге, поэтому сумму
    // штрафа держит отдельный накопитель: иначе юнит, переминающийся на месте
    // «шаг-упёрся-шаг», не терял бы ничего. Сколько именно стоит штраф и можно ли
    // уйти в минус — решает фитнесс-функция самого юнита (IncreaseFit).
    public void AccumulateStuck(float deltaSeconds)
    {
        stuck += deltaSeconds;
        stuckPenaltyRemainder += deltaSeconds * STUCK_FIT_PER_SECOND;
        int penalty = (int) stuckPenaltyRemainder;
        if (penalty <= 0)
        {
            return;
        }
        stuckPenaltyRemainder -= penalty;
        IncreaseFit(penalty, FitType.STUCK_PENALTY);
    }

    // Определяет, атакует ли юнит сейчас: выполняет команду атаки или уже в пределах радиуса атаки цели.
    private boolean IsCurrentlyAttacking(float distanceToTarget)
    {
        if (distanceToTarget <= attackRange)
        {
            return true;
        }
        if (!commandsQueue.isEmpty() && commandsQueue.get(0) instanceof CommandAttackTarget)
        {
            return true;
        }
        return false;
    }

    // Возвращает вектор отталкивания от близких союзников {dx, dy}.
    // Учитываются только живые юниты той же фракции в пределах separationRadius.
    public float[] CalculateSeparation(GameWorld world)
    {
        float sumX = 0;
        float sumY = 0;

        for (PlacedObject object : world.GetUnits())
        {
            if (object == this || !(object instanceof BattleUnitCommon) || object.IsDead())
            {
                continue;
            }
            BattleUnitCommon other = (BattleUnitCommon) object;
            if (this.getFraction() == null || other.getFraction() == null || this.IsEnemy(other))
            {
                continue;
            }

            // Направление от соседа к себе.
            int dx = this.getX() - other.getX();
            int dy = this.getY() - other.getY();

            // Дешёвый фильтр по осям.
            if (Math.abs(dx) > separationRadius || Math.abs(dy) > separationRadius)
            {
                continue;
            }

            float distSq = (float) dx * dx + (float) dy * dy;
            float radiusSq = separationRadius * separationRadius;
            if (distSq >= radiusSq)
            {
                continue;
            }

            float dist = (float) Math.sqrt(distSq);
            if (dist == 0)
            {
                continue;
            }

            // Сила обратно пропорциональна расстоянию: (radius - dist) / radius.
            float force = (separationRadius - dist) / separationRadius;
            sumX += (dx / dist) * force;
            sumY += (dy / dist) * force;
        }

        return new float[] { sumX, sumY };
    }

    // Возвращает вектор притяжения к центру масс близких союзников (опционально, выключено по умолчанию).
    public float[] CalculateCohesion(GameWorld world)
    {
        float centerX = 0;
        float centerY = 0;
        int count = 0;

        for (PlacedObject object : world.GetUnits())
        {
            if (object == this || !(object instanceof BattleUnitCommon) || object.IsDead())
            {
                continue;
            }
            BattleUnitCommon other = (BattleUnitCommon) object;
            if (this.getFraction() == null || other.getFraction() == null || this.IsEnemy(other))
            {
                continue;
            }

            int dx = other.getX() - this.getX();
            int dy = other.getY() - this.getY();
            if (Math.abs(dx) > separationRadius || Math.abs(dy) > separationRadius)
            {
                continue;
            }
            if (GetDistanceSquared(other) >= separationRadius * separationRadius)
            {
                continue;
            }

            centerX += other.getX();
            centerY += other.getY();
            count++;
        }

        if (count == 0)
        {
            return new float[] { 0, 0 };
        }

        centerX /= count;
        centerY /= count;
        return new float[] { centerX - this.getX(), centerY - this.getY() };
    }

    // Возвращает вектор выравнивания по среднему направлению движения близких союзников (опционально).
    public float[] CalculateAlignment(GameWorld world)
    {
        float dirX = 0;
        float dirY = 0;
        int count = 0;

        for (PlacedObject object : world.GetUnits())
        {
            if (object == this || !(object instanceof BattleUnitCommon) || object.IsDead())
            {
                continue;
            }
            BattleUnitCommon other = (BattleUnitCommon) object;
            if (this.getFraction() == null || other.getFraction() == null || this.IsEnemy(other))
            {
                continue;
            }

            int dx = other.getX() - this.getX();
            int dy = other.getY() - this.getY();
            if (Math.abs(dx) > separationRadius || Math.abs(dy) > separationRadius)
            {
                continue;
            }
            if (GetDistanceSquared(other) >= separationRadius * separationRadius)
            {
                continue;
            }

            // Направление движения соседа — к его цели.
            int odx = other.getTargetX() - other.getX();
            int ody = other.getTargetY() - other.getY();
            float odist = (float) Math.sqrt(odx * odx + ody * ody);
            if (odist == 0)
            {
                continue;
            }

            dirX += odx / odist;
            dirY += ody / odist;
            count++;
        }

        if (count == 0)
        {
            return new float[] { 0, 0 };
        }

        return new float[] { dirX / count, dirY / count };
    }

    // Проверяет, свободна ли позиция (x, y) для этого юнита.
    private boolean IsFree(GameWorld world, int x, int y)
    {
        return !world.IsAreaOccupiedExcept(x, y, getWidth(), getHeight(), this);
    }

    // Проверяет, что позиция допустима: не выходит за границы мира и не занята другими объектами.
    private boolean IsPositionValid(GameWorld world, int x, int y)
    {
        return world.IsInsideWorld(x, y, getWidth(), getHeight()) && IsFree(world, x, y);
    }

    // Пытается переместиться в (x, y); при блокировке пробует скольжение по осям (обход препятствий).
    // Возвращает true и сбрасывает stuck, если юнит сдвинулся; иначе false.
    private boolean TryMove(GameWorld world, int x, int y)
    {
        // Прямой ход.
        if (IsPositionValid(world, x, y))
        {
            setXY(x, y);
            stuck = 0f;
            return true;
        }

        // Скольжение по оси X, сохраняя текущий Y.
        if (x != getX() && IsPositionValid(world, x, getY()))
        {
            setXY(x, getY());
            stuck = 0f;
            return true;
        }

        // Скольжение по оси Y, сохраняя текущий X.
        if (y != getY() && IsPositionValid(world, getX(), y))
        {
            setXY(getX(), y);
            stuck = 0f;
            return true;
        }

        return false;
    }

    public void AddCommand(CommandUnit command)
    {
        if (command != null)
            commandsQueue.add(command);
    }

    // Очищает очередь команд юнита.
    public void ClearCommands()
    {
        commandsQueue.clear();
    }

    // Снимает приказы атаки, нацеленные на объект, и выбор цели, если выбран он. Нужно,
    // когда объект меняет сторону: живой приказ переиздал бы атаку, не доходя до
    // проверки лояльности внутри команды.
    public void DropOrdersTargeting(BattleObject target)
    {
        for (int i = commandsQueue.size() - 1; i >= 0; i--)
        {
            CommandUnit command = commandsQueue.get(i);
            if (command instanceof CommandAttackTarget && ((CommandAttackTarget) command).getTarget() == target)
            {
                commandsQueue.remove(i);
            }
        }
        if (targetObject == target)
        {
            targetObject = null;
        }
    }

    // Возвращает количество команд в очереди (для тестов и отладки).
    public int getCommandsQueueSize()
    {
        return commandsQueue.size();
    }

    // Возвращает текущую выполняемую команду (или null, если очередь пуста).
    public CommandUnit GetCurrentCommand()
    {
        if (!commandsQueue.isEmpty())
        {
            return commandsQueue.get(0);
        }
        return null;
    }

    public int getDamage()
    {
        return damage;
    }

    public void setDamage(int damage)
    {
        this.damage = damage;
    }

    public int getAttackRange()
    {
        return attackRange;
    }

    public void setAttackRange(int attackRange)
    {
        this.attackRange = attackRange;
    }

    public int getGenerationNumber()
    {
        return GenerationNumber;
    }

    public void setGenerationNumber(int generationNumber)
    {
        this.GenerationNumber = generationNumber;
    }

    // Вписанная стратегия юнита или null, если юнит обучается.
    public UnitBrain getBrain()
    {
        return brain;
    }

    // Назначает юниту вписанную стратегию (или снимает её, если brain == null).
    // Сеть при этом не трогается: она просто перестаёт быть источником решения.
    public void setBrain(UnitBrain brain)
    {
        this.brain = brain;
    }

    // Играет ли юнит по вписанной стратегии, а не по нейросети.
    public boolean IsScripted()
    {
        return brain != null;
    }

    public NeuroNet getNeuroNet()
    {
        return neuroNet;
    }

    public void setNeuroNet(NeuroNet neuroNet)
    {
        this.neuroNet = neuroNet;
    }

    public int getFit()
    {
        return fit;
    }

    public void setFit(int fit)
    {
        this.fit = fit;
    }

    // Фит для отбора: у мёртвого юнита фит дисконтируется штрафом за смерть
    // из профиля обучения мира (1 — без штрафа; юнит без мира — без штрафа).
    // getFit() остаётся «честным» фитом для отображения и тестов.
    public int getSelectionFit()
    {
        int base = getFit();
        if (!IsDead())
        {
            return base;
        }
        float penalty = owningWorld != null ? owningWorld.getTraining().getDeathFitPenalty() : 1f;
        return (int) Math.round(base * penalty);
    }

    // Сбрасывает переходящее состояние юнита для нового или переиспользованного юнита.
    public void ResetUnitState()
    {
        fit = 0;
        lastFit = 0;
        stagnationDebt = 0f;
        stuck = 0f;
        stuckPenaltyRemainder = 0f;
        targetObject = null;
        attacked = 0f;
        decisionCooldown = 0f;
        brain = null;
        scriptedContinues = false;
        order.Reset();
    }

    // Продвигает долг застоя на одну волну. О смерти решает долг, а не факт
    // «фит не изменился»: раньше юнит с постоянной мелкой подработкой жил вечно,
    // а заработавший много получал ровно столько же терпения, сколько простоявший.
    public void AdvanceStagnation(int fitPerWave, int baseWaves, int maxExtraWaves)
    {
        int progress = fit - lastFit;
        lastFit = fit;
        if (progress > 0 && fitPerWave > 0)
        {
            // Заработанное гасит долг; банк кредита ограничен, иначе один удачный
            // всплеск покупал бы бессмертие навсегда.
            stagnationDebt -= progress / (float) fitPerWave;
            if (stagnationDebt < -maxExtraWaves)
            {
                stagnationDebt = -maxExtraWaves;
            }
        }
        stagnationDebt += 1f;

        // Терпение — база плюс накопленный банк; банк не бесконечен.
        float patience = baseWaves;
        if (stagnationDebt > patience)
        {
            setHealth(0);
            stagnationDebt = 0f;
        }
    }

    // Текущий долг застоя в волнах (для тестов и отладки).
    public float getStagnationDebt()
    {
        return stagnationDebt;
    }

    // Возвращает true, если у объекта здоровье ниже критического порога (менее 20% от максимума).
    public static boolean IsCriticallyWounded(BattleObject object)
    {
        return object.getHealth() < object.getMaxHealth() * CRITICAL_HEALTH_FRACTION;
    }

    // Формирует нейронную сеть юнита: входной слой SENSOR_COUNT нейронов,
    // 2 скрытых полносвязных слоя по 20 нейронов, слой памяти MEMORY_COUNT нейронов
    // и выходной слой по числу команд сети (CommandThink.COMMAND_COUNT).
    public static NeuroNet CreateNeuroNetUnit()
    {
        NeuroNet neuroNet = new NeuroNet();

        // Входной слой.
        neuroNet.GenerateAddLayer(SENSOR_COUNT, true, false);

        // Скрытые полносвязные слои.
        for (int i = 0; i < 2; i++)
        {
            DenseLayer hiddenLayer = new DenseLayer();
            hiddenLayer.GenerateLayer(20, false, false);
            neuroNet.AddLayer(hiddenLayer);
        }

        // Выходной слой.
        neuroNet.GenerateAddLayer(CommandThink.COMMAND_COUNT, false, true);

        // Слой памяти встаёт ПЕРЕД выходом: прямое питание от скрытых слоёв
        // плюс рекуррентная связь от выхода (решение прошлого вызова).
        neuroNet.AddMemoryLayer(MEMORY_COUNT);

        neuroNet.Compile();
        neuroNet.RandomWeights();

        return neuroNet;
    }

    // Отрисовка юнита: в отладке цветной фон класса, базовая отрисовка + номер волны.
    @Override
    public void Show(SpriteBatch batch)
    {
        DrawAttackLine(batch);
        if (GameWorld.getDebugMode())
        {
            DrawClassBackground(batch);
        }
        super.Show(batch);
        DrawGenerationNumber(batch);
    }

    // Загружает закрашенную текстуру юнита и запоминает её путь для прозрачной копии.
    protected void SetUnitTexture(String path)
    {
        texturePath = path;
        mainTexture = TextureCache.GetTexture(path);
    }

    // В отладке рисуется закрашенная текстура, в обычном режиме — копия с прозрачным фоном.
    @Override
    protected Texture getDrawTexture()
    {
        if (GameWorld.getDebugMode() || texturePath == null)
        {
            return mainTexture;
        }
        return TextureCache.GetTexture("transparent/" + texturePath);
    }

    // Отрисовка цветного фона класса юнита позади текстуры.
    private void DrawClassBackground(SpriteBatch batch)
    {
        batch.setColor(GetClassColor());
        batch.draw(getWhitePixel(), getX(), getY(), getWidth(), getHeight());
        batch.setColor(Color.WHITE);
    }

    // Отрисовка номера волны в правом верхнем углу юнита.
    private void DrawGenerationNumber(SpriteBatch batch)
    {
        String text = String.valueOf(GenerationNumber);
        GlyphLayout layout = new GlyphLayout();
        layout.setText(getFont(), text);
        float textX = getX() + getWidth() - layout.width - 3f;
        float textY = getY() + getHeight() - 3f;
        getFont().draw(batch, text, textX, textY);
    }

    // Шрифт для отрисовки номера волны (создаётся лениво).
    private static BitmapFont font;

    private static BitmapFont getFont()
    {
        if (font == null)
        {
            font = new BitmapFont();
        }
        return font;
    }

    // Отрисовка красной пунктирной линии к цели атаки (если юнит атакует) — только в режиме отладки.
    private void DrawAttackLine(SpriteBatch batch)
    {
        if (!GameWorld.getDebugMode())
        {
            return;
        }
        CommandUnit current = GetCurrentCommand();
        if (!(current instanceof CommandAttackTarget))
        {
            return;
        }
        DrawDottedLineTo(batch, ((CommandAttackTarget) current).getTarget(), Color.RED);
    }

    // Цвет фона класса юнита (для наглядного различия классов).
    public abstract Color GetClassColor();

    // Название класса юнита.
    public abstract String GetClassName();

    public void IncreaseFit(int value, FitType fit_type)
    {
        FitnessPolicy policy = owningWorld != null ? owningWorld.getTraining().getFitness() : STANDARD_FITNESS;
        fit = Math.max(0, fit + policy.Calculate(this, owningWorld, value, fit_type));
    }
}
