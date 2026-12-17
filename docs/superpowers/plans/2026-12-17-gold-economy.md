# Золотая экономика (Gold Economy) — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Превратить бесплатное производство волн раз в 60 секунд в платное: ядро копит золото, тратит 1000 на волну, а золото добывается убийствами — так пассивные ядра теряют право на бесплатный отряд.

**Architecture:** Золото — runtime-ресурс ядра (`BuildingCore`), не сохраняётся между партиями. Производство становится золотым шлюзом в `Update` (кулдаун 10 с + стоимость волны), а `ProduceUnits` возвращается `boolean` и золото не тратит — это сохраняет ~25 существующих тестов, вызывающих `ProduceUnits` напрямую без финансирования. Награды за убийства начисляются через новый тестируемый `GameWorld.CreditKillGold`, который вызывается из `CommandAttackTarget` в момент Destruction цели. Убийства башней золото не дают (башня бьёт мимо `CommandAttackTarget`).

**Tech Stack:** Java (libGDX headless-движок), Gradle multi-module (`core`, `lwjgl3`), JUnit 5 + headless backend, стенд `tools/bench/wz_bench.py`.

**Spec:** Согласовано в диалоге 2026-12-17 (отдельного документа нет); точные требования встроены в Global Constraints ниже.

## Global Constraints

Точные значения из согласованного спека (копировать дословно):

- Стартовое золото ядра: **1500**.
- Стоимость волны: **1000** золота.
- Кулдаун между волнами: **10 секунд**, свой для каждого ядра (анти-спам).
- Интервал производства «раз в 60 секунд» **убран** как шлюз; ядро производит волну, как только накопило 1000 золота и спал кулдаун.
- Награды за ликвидацию: вражеский юнит **+50**, вражеская башня **+1000**, вражеское ядро **+3000**.
- **Убийства башней золота не дают** — золото добывается только юнитами.
- Пропуск волны при разрушенной башне (30%) проверяется **до** списания: при пропуске золото **не тратится**.
- Награда всегда уходит ядру фракции убийцы (ядро одно на фракцию = это её ядро).
- Механику застоя (stagnation) **пока оставляем без изменений**; ослабление — отложено до замера на стенде (по проекту «measure first»).

## Design Decisions (review before executing)

Эти решения приняты при researching кода; их можно отклонить на ревью плана:

1. **Option A (split economy/mechanics):** золото тратится в `Update`, а `ProduceUnits` возвращает `boolean` и золота не тратит. Причина: ~25 существующих тестов вызывают `ProduceUnits(world)` напрямую, много раз, без золота — если бы `ProduceUnits` тратил золото, они все сломались. `void → boolean` обратно совместим (вызовы игнорируют возврат).
2. **`PRODUCTION_INTERVAL` (60f) сохраняется как константа**, но больше не используется как шлюз производства. Причина: `UnitPriest.MANA_REGEN_PER_SECOND = MANA_MAX / (2 * PRODUCTION_INTERVAL)` и тест `BattleUnitCommonTest:180` жёстко ждут `200/120`. Меняется только комментарий.
3. **Первая волна сразу на старте:** 1500 ≥ 1000 и кулдаун 0 → ядро выпускает волну первым же тиком. Это следует из дизайна (стартовый запас).
4. **Фарм возрождающихся башен:** башня возрождается через 180 с, поэтому +1000 можно получать повторно. Реализуем по спеку; помечено как риск баланса, замер на стенде.
5. **Связь темпа эволюции с доходом:** номер генерации инкрементируется в `ProduceUnits`, а game-over и обучение привязаны к поколениям. Теперь темп поколений зависит от дохода (убийств), а не от фиксированных 60 с. Пассивное ядро копит меньше → поколений меньше → учится медленнее. Это намеренно (цель —削弱 пассивных), но меняет pacing обучения; стенд измерит.
6. **Золото не сохраняется** между партиями (runtime-ресурс; сохраняются только сети-чемпионы).
7. **Вписанное (зелёное) ядро участвует в золотой экономике на общих условиях** («каждое ядро»).
8. **UI-отображение золота вне scope** этого плана (возможный follow-up).

## File Structure

**Modify:**
- `core/src/main/java/ru/gigabyteartur/weights_of_war/buildings/BuildingCore.java` — золото: константы, поле `gold`, поле `productionCooldown` (вместо `productionTimer`), геттеры, золотой шлюз в `Update`, `ProduceUnits → boolean`.
- `core/src/main/java/ru/gigabyteartur/weights_of_war/GameWorld.java` — новый метод `CreditKillGold(BattleUnitCommon killer, int amount)`.
- `core/src/main/java/ru/gigabyteartur/weights_of_war/commands/CommandAttackTarget.java` — начисление золота в точке уничтожения цели (юнит/башня/ядро) + два импорта.

**Create:**
- `core/src/test/java/ru/gigabyteartur/weights_of_war/GoldEconomyTest.java` — все тесты золотой экономики (состояние, производство, награды). Наследует `HeadlessGdxTest` (заглушки текстур) + свой `@BeforeEach stubGraphics()` (подстановка `getDeltaTime`, как в `DecisionCooldownTest`).

---

### Task 1: Золотая экономика ядра (BuildingCore)

**Files:**
- Modify: `core/src/main/java/ru/gigabyteartur/weights_of_war/buildings/BuildingCore.java`
- Test (create): `core/src/test/java/ru/gigabyteartur/weights_of_war/GoldEconomyTest.java`

**Interfaces:**
- Consumes: `GameWorld.getGameSpeed()`, `GameWorld.IsTowerDestroyed(Fraction)`, `GameWorld.AddUnit`, `BuildingTower` (конструктор, `setHealth`), `Fraction`, `HeadlessGdxTest`.
- Produces:
  - `BuildingCore` constants: `START_GOLD=1500`, `WAVE_COST=1000`, `PRODUCTION_COOLDOWN=10f`, `GOLD_REWARD_UNIT=50`, `GOLD_REWARD_TOWER=1000`, `GOLD_REWARD_CORE=3000`.
  - `int BuildingCore.getGold()`, `void BuildingCore.addGold(int amount)`, `float BuildingCore.getProductionCooldown()`.
  - `boolean BuildingCore.ProduceUnits(GameWorld world)` (было `void`).
  - `Update(GameWorld)` теперь золотой шлюз.

- [ ] **Step 1: Create the failing test file**

Create `core/src/test/java/ru/gigabyteartur/weights_of_war/GoldEconomyTest.java`:

```java
package ru.gigabyteartur.weights_of_war;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ru.gigabyteartur.weights_of_war.buildings.BuildingCore;
import ru.gigabyteartur.weights_of_war.buildings.BuildingTower;

import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

// Тесты золотой экономики ядра: стартовое золото, списание за волну, кулдаун
// и несписывание золота при пропуске волны из-за разрушенной башни.
public class GoldEconomyTest extends HeadlessGdxTest
{
    private static final float DT = 1f / 60f;
    private final Fraction fraction = new Fraction("Red", null);

    @BeforeEach
    public void stubGraphics()
    {
        Gdx.graphics = (Graphics) Proxy.newProxyInstance(
                Graphics.class.getClassLoader(),
                new Class<?>[]{Graphics.class},
                (proxy, method, args) ->
                {
                    if (method.getName().equals("getDeltaTime"))
                    {
                        return DT;
                    }
                    Class<?> t = method.getReturnType();
                    if (t == int.class) return 0;
                    if (t == float.class) return 0f;
                    if (t == boolean.class) return false;
                    if (t == long.class) return 0L;
                    return null;
                });
    }

    @Test
    public void coreStartsWithGoldAndCanEarnMore()
    {
        BuildingCore core = new BuildingCore(0, 0);
        assertEquals(BuildingCore.START_GOLD, core.getGold());
        core.addGold(50);
        assertEquals(BuildingCore.START_GOLD + 50, core.getGold());
    }

    @Test
    public void firstUpdateProducesWaveSpendsGoldAndArmsCooldown()
    {
        BuildingCore core = new BuildingCore(0, 0);
        core.setFraction(fraction);
        GameWorld world = new GameWorld();
        world.setGameSpeed(1f);
        world.AddUnit(core);

        core.Update(world);

        assertEquals(1, core.getGenerationNumber());
        assertEquals(BuildingCore.START_GOLD - BuildingCore.WAVE_COST, core.getGold());
        assertEquals(BuildingCore.PRODUCTION_COOLDOWN, core.getProductionCooldown(), 1e-4f);
    }

    @Test
    public void updateDoesNotProduceWhenGoldBelowWaveCost() throws Exception
    {
        BuildingCore core = new BuildingCore(0, 0);
        core.setFraction(fraction);
        SetGold(core, BuildingCore.WAVE_COST - 1);
        GameWorld world = new GameWorld();
        world.setGameSpeed(1f);
        world.AddUnit(core);

        core.Update(world);

        assertEquals(0, core.getGenerationNumber());
        assertEquals(BuildingCore.WAVE_COST - 1, core.getGold());
    }

    @Test
    public void updateDoesNotProduceAgainWhileOnCooldown() throws Exception
    {
        BuildingCore core = new BuildingCore(0, 0);
        core.setFraction(fraction);
        GameWorld world = new GameWorld();
        world.setGameSpeed(1f);
        world.AddUnit(core);

        core.Update(world);      // поколение 1, золото 500, кулдаун 10.
        SetGold(core, 2000);     // золота достаточно, но кулдаун ещё идёт.
        core.Update(world);      // кулдаун > 0 → выпуска нет.

        assertEquals(1, core.getGenerationNumber());
    }

    @Test
    public void updateProducesAgainAfterCooldownElapses() throws Exception
    {
        BuildingCore core = new BuildingCore(0, 0);
        core.setFraction(fraction);
        GameWorld world = new GameWorld();
        world.setGameSpeed(1f);
        world.AddUnit(core);

        core.Update(world);      // поколение 1, кулдаун 10.
        SetGold(core, 2000);
        world.setGameSpeed(60f); // кулдаун тает по 1 игровой секунде за кадр.
        for (int i = 0; i < 12; i++)
        {
            core.Update(world);
        }

        assertEquals(2, core.getGenerationNumber());
    }

    @Test
    public void skippedWaveDoesNotSpendGold() throws Exception
    {
        BuildingCore core = new BuildingCore(0, 0);
        core.setFraction(fraction);
        BuildingTower tower = new BuildingTower(100, 100);
        tower.setFraction(fraction);
        tower.setHealth(0);      // башня разрушена → возможен пропуск.
        GameWorld world = new GameWorld();
        world.setGameSpeed(1f);
        world.AddUnit(core);
        world.AddUnit(tower);
        SetRandom(core, 0.1);    // бросок < 0.3 → пропуск.

        core.Update(world);

        assertEquals(0, core.getGenerationNumber());
        assertEquals(BuildingCore.START_GOLD, core.getGold());   // золото не списано.
        assertEquals(BuildingCore.PRODUCTION_COOLDOWN, core.getProductionCooldown(), 1e-4f);
    }

    // Подменяет золото ядра (для теста порога списания).
    private static void SetGold(BuildingCore core, int value) throws Exception
    {
        Field field = BuildingCore.class.getDeclaredField("gold");
        field.setAccessible(true);
        field.set(core, value);
    }

    // Подменяет генератор случайных чисел ядра (для теста пропуска волны).
    private static void SetRandom(BuildingCore core, double value) throws Exception
    {
        Field field = BuildingCore.class.getDeclaredField("random");
        field.setAccessible(true);
        field.set(core, new Random()
        {
            @Override
            public double nextDouble()
            {
                return value;
            }
        });
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `python tools/bench/wz_bench.py tests`
Expected: COMPILATION FAIL — `getGold`, `addGold`, `getProductionCooldown`, `START_GOLD`, `WAVE_COST`, `PRODUCTION_COOLDOWN` не существуют, поле `gold` нет. Это ожидаемый «red» для нового API.

- [ ] **Step 3: Add gold constants to BuildingCore**

In `BuildingCore.java`, update the `PRODUCTION_INTERVAL` comment (line 28) — it is no longer a production gate:

```java
    public final static float PRODUCTION_INTERVAL = 60f; // Временная база регена маны жреца (см. UnitPriest.MANA_REGEN_PER_SECOND); на производство волн больше не влияет.
```

Add the gold constants immediately after the `LIMIT_BEST_UNITS` line (line 39):

```java
    public final static int START_GOLD = 1500;                // Стартовое золото ядра.
    public final static int WAVE_COST = 1000;                 // Золото, списываемое за произведённую волну.
    public final static float PRODUCTION_COOLDOWN = 10f;      // Минимальный интервал между волнами одного ядра, сек.
    public final static int GOLD_REWARD_UNIT = 50;            // Золото ядру за уничтожение вражеского юнита.
    public final static int GOLD_REWARD_TOWER = 1000;         // Золото ядру за разрушение вражеской башни.
    public final static int GOLD_REWARD_CORE = 3000;          // Золото ядру за разрушение вражеского ядра.
```

- [ ] **Step 4: Replace the productionTimer field with gold + cooldown**

In `BuildingCore.java`, replace line 41:

```java
    private float productionTimer = 0f;                  // Таймер производства.
```

with:

```java
    private int gold = START_GOLD;                       // Текущее золото ядра.
    private float productionCooldown = 0f;               // Отсчёт до следующей возможной волны, сек.
```

- [ ] **Step 5: Add gold getters**

In `BuildingCore.java`, immediately after the `getGenerationNumber()` method (ends line 516), add:

```java
    // Текущее золото ядра.
    public int getGold()
    {
        return gold;
    }

    // Начисляет золото ядру (награда за уничтожение вражеских объектов).
    public void addGold(int amount)
    {
        gold += amount;
    }

    // Отсчёт до следующей возможной волны (<= 0 — кулдаун истёк).
    public float getProductionCooldown()
    {
        return productionCooldown;
    }
```

- [ ] **Step 6: Rewrite Update as the gold gate**

In `BuildingCore.java`, replace the whole `Update` method (lines 86-101):

```java
    @Override
    public void Update(GameWorld world)
    {
        // Разрушенное ядро не производит юнитов.
        if (IsDead())
        {
            return;
        }

        float dt = Gdx.graphics.getDeltaTime() * world.getGameSpeed();
        if (productionCooldown > 0f)
        {
            productionCooldown = Math.max(0f, productionCooldown - dt);
        }

        // Волна произойдёт, когда накопится WAVE_COST золота и спадёт кулдаун.
        // Золото списывается только за успешный выпуск: если ProduceUnits пропустил
        // волну из-за разрушенной башни (вернул false), золото остаётся нетронутым,
        // но кулдаун взводится — иначе ядро крутило бы бросок пропуска каждый кадр.
        if (gold >= WAVE_COST && productionCooldown <= 0f)
        {
            if (ProduceUnits(world))
            {
                gold -= WAVE_COST;
            }
            productionCooldown = PRODUCTION_COOLDOWN;
        }
    }
```

- [ ] **Step 7: Change ProduceUnits to return boolean**

In `BuildingCore.java`, replace the comment + signature + skip block (lines 103-114):

```java
    // Производит отряд юнитов рядом с ядром и отправляет их в бой.
    // Для нового юнита сначала переиспользуется мёртвый объект того же класса.
    // public, потому что режим ядра (эволюция или вписанная стратегия) проверяется
    // тестами: им нужен один цикл выпуска напрямую. Возвращает true, если волна
    // произведена, и false, если пропущена из-за разрушенной башни (в этом случае
    // золото ядра не тратится — см. Update).
    public boolean ProduceUnits(GameWorld world)
    {
        // Если сторожевая башня фракции разрушена, с вероятностью TOWER_DESTROYED_SKIP_RATE
        // пропускаем генерацию нового поколения юнитов.
        if (world.IsTowerDestroyed(getFraction()) && random.nextDouble() < TOWER_DESTROYED_SKIP_RATE)
        {
            return false;
        }
```

Then at the very end of `ProduceUnits` (the method currently closes at line 316 after the scouts spawn loop), add `return true;` before the closing brace. The tail becomes:

```java
            PrepareUnit(unit, scoutsOffspring.get(i));
        }
        return true;
    }
```

(The body between the skip block and the final `return true;` is unchanged — generation increment, net pools, evolution offspring, and the five spawn loops stay exactly as they are.)

- [ ] **Step 8: Run test to verify it passes**

Run: `python tools/bench/wz_bench.py tests`
Expected: PASS — all 6 new `GoldEconomyTest` tests green, and the full suite still green (existing `ProduceUnits` tests ignore the boolean return; `void → boolean` is source-compatible; `PRODUCTION_INTERVAL` kept for priest mana).

- [ ] **Step 9: Commit**

```bash
git add core/src/main/java/ru/gigabyteartur/weights_of_war/buildings/BuildingCore.java core/src/test/java/ru/gigabyteartur/weights_of_war/GoldEconomyTest.java
git commit -m "Ядро копит золото и тратит 1000 на волну с кулдауном 10 с"
```

---

### Task 2: Награды за убийства (GameWorld.CreditKillGold + CommandAttackTarget)

**Files:**
- Modify: `core/src/main/java/ru/gigabyteartur/weights_of_war/GameWorld.java` (add method near `FindOwnCore`, ~line 815)
- Modify: `core/src/main/java/ru/gigabyteartur/weights_of_war/commands/CommandAttackTarget.java` (imports + kill-reward block, lines 86-90)
- Test (modify): `core/src/test/java/ru/gigabyteartur/weights_of_war/GoldEconomyTest.java` (append reward tests)

**Interfaces:**
- Consumes: `BuildingCore.addGold(int)` / `getGold()` / `START_GOLD` / `GOLD_REWARD_*` (Task 1); `GameWorld.FindOwnCore(BattleObject)` (returns `BattleBuildingCommon`, always a `BuildingCore`); `CommandAttackTarget.Execute(BattleUnitCommon, GameWorld)`; `TestUnit` (`setDamage`, `setAttackRange`, `setSightRange`, `setHealth`); `BuildingTower`/`BuildingCore` (real buildings, textures stubbed by `HeadlessGdxTest`).
- Produces: `void GameWorld.CreditKillGold(BattleUnitCommon killer, int amount)` — начисляет золото живому ядру фракции убийцы.

- [ ] **Step 1: Append the failing reward tests**

Append these methods inside `GoldEconomyTest` (before the closing brace), and add the two imports at the top of the file:

```java
import ru.gigabyteartur.weights_of_war.commands.CommandAttackTarget;
import ru.gigabyteartur.weights_of_war.testutil.TestUnit;
```

Test methods:

```java
    // --- Награды за уничтожение ---

    @Test
    public void creditKillGoldAddsRewardToKillerCore()
    {
        BuildingCore core = new BuildingCore(0, 0);
        core.setFraction(fraction);
        TestUnit killer = new TestUnit(0, 0);
        killer.setFraction(fraction);
        GameWorld world = new GameWorld();
        world.AddUnit(core);
        world.AddUnit(killer);

        world.CreditKillGold(killer, BuildingCore.GOLD_REWARD_UNIT);

        assertEquals(BuildingCore.START_GOLD + BuildingCore.GOLD_REWARD_UNIT, core.getGold());
    }

    @Test
    public void creditKillGoldIsNoOpWithoutOwnCore()
    {
        TestUnit killer = new TestUnit(0, 0);
        killer.setFraction(fraction);
        GameWorld world = new GameWorld();
        world.AddUnit(killer);
        // Своего ядра нет — начислять некуда; метод не должен падать.
        world.CreditKillGold(killer, BuildingCore.GOLD_REWARD_UNIT);
        assertEquals(1, world.GetUnits().size());
    }

    @Test
    public void unitKillCreditsGoldToKillerCore()
    {
        TestUnit attacker = new TestUnit(0, 0);
        attacker.setFraction(fraction);
        attacker.setDamage(1000);
        attacker.setAttackRange(500);
        attacker.setSightRange(1000);

        TestUnit enemy = new TestUnit(30, 0);
        enemy.setFraction(new Fraction("Blue", null));
        enemy.setHealth(10);

        BuildingCore attackerCore = new BuildingCore(0, 300);
        attackerCore.setFraction(fraction);

        GameWorld world = new GameWorld();
        world.setGameSpeed(1f);
        world.AddUnit(attackerCore);
        world.AddUnit(attacker);
        world.AddUnit(enemy);
        world.UpdateFogOfWar();

        new CommandAttackTarget(enemy).Execute(attacker, world);

        assertTrue(enemy.IsDead());
        assertEquals(BuildingCore.START_GOLD + BuildingCore.GOLD_REWARD_UNIT, attackerCore.getGold());
    }

    @Test
    public void towerDestroyalCreditsGoldToKillerCore()
    {
        TestUnit attacker = new TestUnit(0, 0);
        attacker.setFraction(fraction);
        attacker.setDamage(1000);
        attacker.setAttackRange(500);
        attacker.setSightRange(1000);

        BuildingTower tower = new BuildingTower(30, 0);
        tower.setFraction(new Fraction("Blue", null));
        tower.setHealth(10);

        BuildingCore attackerCore = new BuildingCore(0, 300);
        attackerCore.setFraction(fraction);

        GameWorld world = new GameWorld();
        world.setGameSpeed(1f);
        world.AddUnit(attackerCore);
        world.AddUnit(attacker);
        world.AddUnit(tower);
        world.UpdateFogOfWar();

        new CommandAttackTarget(tower).Execute(attacker, world);

        assertTrue(tower.IsDead());
        assertEquals(BuildingCore.START_GOLD + BuildingCore.GOLD_REWARD_TOWER, attackerCore.getGold());
    }

    @Test
    public void coreDestroyalCreditsGoldToKillerCore()
    {
        TestUnit attacker = new TestUnit(0, 0);
        attacker.setFraction(fraction);
        attacker.setDamage(1000);
        attacker.setAttackRange(500);
        attacker.setSightRange(1000);

        BuildingCore enemyCore = new BuildingCore(30, 0);
        enemyCore.setFraction(new Fraction("Blue", null));
        enemyCore.setHealth(10);

        BuildingCore attackerCore = new BuildingCore(0, 300);
        attackerCore.setFraction(fraction);

        GameWorld world = new GameWorld();
        world.setGameSpeed(1f);
        world.AddUnit(attackerCore);
        world.AddUnit(attacker);
        world.AddUnit(enemyCore);
        world.UpdateFogOfWar();

        new CommandAttackTarget(enemyCore).Execute(attacker, world);

        assertTrue(enemyCore.IsDead());
        assertEquals(BuildingCore.START_GOLD + BuildingCore.GOLD_REWARD_CORE, attackerCore.getGold());
    }
```

- [ ] **Step 2: Run test to verify it fails**

Run: `python tools/bench/wz_bench.py tests`
Expected: COMPILATION FAIL — `GameWorld.CreditKillGold` не существует.

- [ ] **Step 3: Add CreditKillGold to GameWorld**

In `GameWorld.java`, immediately after the `FindOwnCore` method (ends line 815), add:

```java
    // Начисляет золото ядру фракции убийцы за уничтожение вражеского объекта.
    // Золото получает ядро (не башня): убийства башней золота не дают, награда
    // только за добывание юнитом. Награда уходит живому ядру той же фракции,
    // что и убийца; если своего ядра нет — начисления нет.
    public void CreditKillGold(BattleUnitCommon killer, int amount)
    {
        BattleBuildingCommon core = FindOwnCore(killer);
        if (core != null)
        {
            ((BuildingCore) core).addGold(amount);
        }
    }
```

`FindOwnCore` already guarantees the result is a `BuildingCore` (it checks `instanceof BuildingCore`), so the cast is safe. `BattleUnitCommon`, `BattleBuildingCommon`, and `BuildingCore` are already imported/used in `GameWorld` (see `FindOwnCore`/`FindNearestEnemy`) — no new imports needed.

- [ ] **Step 4: Wire the rewards into CommandAttackTarget**

In `CommandAttackTarget.java`, add the two imports after the existing `BattleBuildingCommon` import (line 5):

```java
import ru.gigabyteartur.weights_of_war.buildings.BuildingCore;
import ru.gigabyteartur.weights_of_war.buildings.BuildingTower;
```

Replace the kill-bonus block (lines 86-90):

```java
                // Разовый бонус фитнесса за уничтожение вражеского юнита.
                if (newHealth == 0 && target instanceof BattleUnitCommon)
                {
                    unit.IncreaseFit(BattleUnitCommon.KILL_FIT_BONUS, BattleUnitCommon.FitType.KILLED_ENEMY_UNIT);
                }
```

with:

```java
                // Разовые награды за уничтожение цели. Золото начисляется ядру
                // фракции атакующего юнита: юнит — GOLD_REWARD_UNIT, башня — GOLD_REWARD_TOWER,
                // ядро — GOLD_REWARD_CORE. Убийства башней золота не дают (башня бьёт мимо
                // CommandAttackTarget), так что правило «золото только от юнитов» соблюдено.
                if (newHealth == 0)
                {
                    if (target instanceof BattleUnitCommon)
                    {
                        unit.IncreaseFit(BattleUnitCommon.KILL_FIT_BONUS, BattleUnitCommon.FitType.KILLED_ENEMY_UNIT);
                        world.CreditKillGold(unit, BuildingCore.GOLD_REWARD_UNIT);
                    }
                    else if (target instanceof BuildingTower)
                    {
                        world.CreditKillGold(unit, BuildingCore.GOLD_REWARD_TOWER);
                    }
                    else if (target instanceof BuildingCore)
                    {
                        world.CreditKillGold(unit, BuildingCore.GOLD_REWARD_CORE);
                    }
                }
```

The reward fires exactly once per kill: `newHealth == 0` is true only on the tick the target's health reaches zero (damage is applied incrementally via `damageAccum`, and the early-exit at line 56 stops re-hitting dead targets).

- [ ] **Step 5: Run test to verify it passes**

Run: `python tools/bench/wz_bench.py tests`
Expected: PASS — all reward tests green (crediting + unit/tower/core combat), full suite green.

- [ ] **Step 6: Commit**

```bash
git add core/src/main/java/ru/gigabyteartur/weights_of_war/GameWorld.java core/src/main/java/ru/gigabyteartur/weights_of_war/commands/CommandAttackTarget.java core/src/test/java/ru/gigabyteartur/weights_of_war/GoldEconomyTest.java
git commit -m "Золото за убийства: юнит +50, башня +1000, ядро +3000 ядру убийцы"
```

---

### Task 3: Verification (тесты + headless- smoke)

**Files:**
- None (verification only).

**Interfaces:**
- Consumes: the full `core` test suite and `tools/bench/wz_bench.py`.
- Produces: confirmation the gold economy runs end-to-end without crashing; data point on generation pacing.

- [ ] **Step 1: Run the full test suite**

Run: `python tools/bench/wz_bench.py tests`
Expected: ALL PASS. If an existing test breaks because it called `world.Update()` and asserted an exact generation/unit count (gold-driven production now spawns a wave on the first `Update` tick because 1500 ≥ 1000), investigate: the gold economy intentionally changes production pacing. Adjust the test's expectation or setup, not the feature.

- [ ] **Step 2: Headless smoke run**

Run: `python tools/bench/wz_bench.py run 12`
Expected: the bench prints per-generation lines without exceptions; units are produced and fight. Note the `tick` column: with gold, the first wave lands at ~tick 0 (immediate), later waves are income-driven. If generations accumulate far more slowly than the old fixed 60 s cadence, that is the evolution-pace coupling made visible — record it for the balance follow-up, it is not a crash.

- [ ] **Step 3: Record the balance follow-up (no code change)**

The deeper learning comparison is the measurement that will justify (or not) weakening stagnation later. Run it when ready, at behavior-comparison speed:

```bash
python tools/bench/wz_bench.py pair 30 --runs 3 --speed 10 --at 25
```

This compares HEAD (no gold) against the working tree (gold) by medians over 3 runs each. Non-deterministic by design (no seeds) — a single run proves nothing. Do NOT weaken stagnation in this plan; that is deferred until these numbers are in (project rule: measure first).

- [ ] **Step 4: Commit (if any test expectation was adjusted in Step 1)**

```bash
git add -A
git commit -m "Проверка золотой экономики: тесты и headless-smoke"
```

If Step 1 required no changes, skip the commit.

---

## Self-Review

**1. Spec coverage:**
- Стартовое золото 1500 → Task 1 `START_GOLD`, test `coreStartsWithGoldAndCanEarnMore`. ✓
- Стоимость волны 1000 → Task 1 `WAVE_COST`, gold gate in `Update`, test `firstUpdateProducesWaveSpendsGoldAndArmsCooldown`. ✓
- Кулдаун 10 с на ядро → Task 1 `PRODUCTION_COOLDOWN`, tests `updateDoesNotProduceAgainWhileOnCooldown`, `updateProducesAgainAfterCooldownElapses`. ✓
- Интервал 60 с убран как шлюз → Task 1 rewrites `Update`; `PRODUCTION_INTERVAL` kept (priest mana) per Design Decision 2. ✓
- Награды +50/+1000/+3000 → Task 2 `GOLD_REWARD_*` constants, `CreditKillGold`, `CommandAttackTarget` branches, combat tests for each. ✓
- Башня не даёт золота → башня бьёт через `BuildingTower.AttackNearestEnemy` (прямой `setHealth`), мимо `CommandAttackTarget` → награда не начисляется. ✓ (covered by absence of hook + Design Decision)
- Пропуск до списания, золото не тратится → Task 1 `ProduceUnits` returns `false` on skip, `Update` spends only on `true`, test `skippedWaveDoesNotSpendGold`. ✓
- Награда ядру фракции убийцы → `CreditKillGold` через `FindOwnCore(killer)`. ✓
- Застой не трогаем → no task touches stagnation; Task 3 Step 3 defers weakening to measurement. ✓

**2. Placeholder scan:** No TBD/TODO/"similar to Task N". The large `ProduceUnits` body is intentionally not reproduced (only its 3 change points are shown); all new code is given verbatim. ✓

**3. Type consistency:** `ProduceUnits` returns `boolean` in Task 1 and is consumed as `boolean produced = ProduceUnits(world)` in the same task's `Update`. `CreditKillGold(BattleUnitCommon, int)` defined in Task 2 and called from `CommandAttackTarget` with `BuildingCore.GOLD_REWARD_*` ints. `getGold()`/`addGold(int)`/`getProductionCooldown()` names match between Task 1 definition and Task 2/usage. `SetGold`/`SetRandom` reflection helpers match the field names `gold`/`random` in `BuildingCore`. ✓

**Known fragility note for the executor:** the three combat reward tests depend on `TestUnit.setDamage`, fog-of-war visibility (`world.UpdateFogOfWar()` + sight range), and `CheckGap` geometry — all proven patterns in `DecisionCooldownTest.enemyInAttackRangeInterruptsOnlyOnce`. If a combat test proves finicky, the `creditKillGold*` unit tests already cover the crediting logic; the wiring is a three-branch block at a single kill site.