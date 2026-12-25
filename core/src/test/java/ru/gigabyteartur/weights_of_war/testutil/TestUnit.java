package ru.gigabyteartur.weights_of_war.testutil;

import com.badlogic.gdx.graphics.Color;
import ru.gigabyteartur.weights_of_war.units.BattleUnitCommon;

/**
 * Тестовый юнит, не загружающий текстуры, чтобы тесты работали без libGDX.
 */
public class TestUnit extends BattleUnitCommon
{
    private String className = "Тест";

    public TestUnit()
    {
        super();
        setWidthHeight(10, 10);
    }

    public TestUnit(int x, int y)
    {
        super(x, y);
        setWidthHeight(10, 10);
    }

    @Override
    public void SetMainTexture()
    {
        // Намеренно пусто: текстуры в тестах не нужны.
    }

    @Override
    public Color GetClassColor()
    {
        return Color.WHITE;
    }

    @Override
    public String GetClassName()
    {
        return className;
    }

    // Тип юнита для тестов группировки: у боевых юнитов его задаёт класс, здесь — имя,
    // которым группа отличается от соседнего отряда.
    public void setClassName(String className)
    {
        this.className = className;
    }

    @Override
    public void IncreaseFit(int value, FitType fit_type)
    {
        if (fit_type == FitType.STUCK_PENALTY)
        {
            // Штраф за застревание, как у боевых юнитов: без ухода в минус.
            setFit(Math.max(0, getFit() - value));
        }
        else
        {
            setFit(getFit() + value);
        }
    }
}
