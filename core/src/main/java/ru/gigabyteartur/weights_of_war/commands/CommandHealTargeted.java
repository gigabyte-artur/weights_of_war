package ru.gigabyteartur.weights_of_war.commands;

import com.badlogic.gdx.Gdx;
import ru.gigabyteartur.weights_of_war.GameWorld;
import ru.gigabyteartur.weights_of_war.units.BattleUnitCommon;
import ru.gigabyteartur.weights_of_war.units.UnitPriest;

// Команда лечения конкретного союзника (выбранного правым кликом).
// Канальная: каждый Execute проверяет, жив ли целевой юнит и продолжает лечение.
public class CommandHealTargeted extends CommandUnit
{
    private BattleUnitCommon target;                // Целевой юнит для лечения.
    private float healAccum = 0f;                   // Накопленный дробный объём лечения.

    public CommandHealTargeted(BattleUnitCommon target)
    {
        this.target = target;
    }

    @Override
    public boolean Execute(BattleUnitCommon unit, GameWorld world)
    {
        // Команда применима только к жрецу.
        if (!(unit instanceof UnitPriest))
        {
            return true;
        }
        UnitPriest priest = (UnitPriest) unit;

        // Лечение прервано недавним уроном — команда завершается, жрец простаивает.
        if (priest.isHealInterrupted())
        {
            priest.setHealTarget(null);
            return true;
        }

        // Нет маны — команда завершается, жрец простаивает и копит ману.
        if (priest.getMana() <= UnitPriest.MIN_MANA_TO_HEAL)
        {
            priest.setHealTarget(null);
            return true;
        }

        // Цель была убита или стала врагом — команда завершается.
        if (target == null || target.IsDead() || priest.IsEnemy(target))
        {
            priest.setHealTarget(null);
            return true;
        }

        // Проверяем, что цель всё ещё в радиусе видимости жреца.
        float distance = priest.GetDistance(target);
        if (distance > priest.getSightRange())
        {
            priest.setHealTarget(null);
            return true;
        }

        // Запоминаем цель лечения для отрисовки пунктирной линии и объект-цель для сенсоров.
        priest.setHealTarget(target);
        priest.setTargetObject(target);

        // Накапливаем лечение в игровых секундах.
        float delta = Gdx.graphics.getDeltaTime() * world.getGameSpeed();
        healAccum += UnitPriest.HEAL_PER_SECOND * delta;
        int healToApply = (int) healAccum;
        if (healToApply > 0)
        {
            healAccum -= healToApply;

            // Оверхила нет: лечим не больше недостающего здоровья и не больше маны.
            int missingHp = target.getMaxHealth() - target.getHealth();
            int actual = Math.min(healToApply, Math.min(missingHp, (int) priest.getMana()));

            if (actual > 0)
            {
                // Критически раненый союзник (менее 20% здоровья).
                boolean criticalTarget = BattleUnitCommon.IsCriticallyWounded(target);

                target.setHealth(target.getHealth() + actual);
                priest.setMana(priest.getMana() - actual * UnitPriest.MANA_PER_HEAL);

                priest.IncreaseFit(HealFitValue(actual, criticalTarget), BattleUnitCommon.FitType.HEALED_ALLIES);
            }
        }

        // Канал активен — блокируем реген маны в этом тике.
        priest.setHealingThisTick(true);
        return false;
    }

    // Фит за факт лечения: множитель за applied-HP, еще ×2 за критически раненую цель.
    private static int HealFitValue(int actual, boolean criticalTarget)
    {
        int fitValue = actual * UnitPriest.HEAL_FIT_MULTIPLIER;
        if (criticalTarget)
        {
            fitValue = fitValue * 2;
        }
        return fitValue;
    }

    @Override
    public boolean IsPersistentOrder()
    {
        return true;
    }

    // Название команды.
    @Override
    public String GetName()
    {
        return "Лечит союзника";
    }
}
