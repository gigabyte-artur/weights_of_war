package ru.gigabyteartur.weights_of_war.buildings;

import ru.gigabyteartur.weights_of_war.GameWorld;
import ru.gigabyteartur.weights_of_war.TextureCache;

// Медицинская палатка: нейтральное здание, захватываемое как золотая шахта. Ни золота,
// ни радиуса действия у неё нет — вместо этого каждая палатка под контролем реальной
// фракции ускоряет восстановление здоровья всех юнитов этой фракции на всей карте.
public class BuildingMedicalTent extends BuildingCapturableNeutral
{
    public final static int DEFAULT_WIDTH = 80;              // Ширина палатки.
    public final static int DEFAULT_HEIGHT = 80;             // Высота палатки.
    public final static int DEFAULT_MAX_HEALTH = 500;        // Прочность палатки: её нельзя снизить навсегда.
    // Насколько одна палатка ускоряет регенерацию здоровья юнитов владельца, доля
    // стандартной скорости. Бонус линейный: три палатки дают 1 + 3 * 0.3, а не 1.3^3.
    public final static float REGEN_BONUS_PER_TENT = 0.3f;

    public BuildingMedicalTent()
    {
        super();
        SetDefaultSize();
    }

    public BuildingMedicalTent(int x, int y)
    {
        super(x, y);
        SetDefaultSize();
    }

    @Override
    public void SetMainTexture()
    {
        mainTexture = TextureCache.GetTexture("medicaltent.png");
    }

    @Override
    public String GetClassName()
    {
        return "Медицинская палатка";
    }

    // Установка размеров и здоровья по умолчанию.
    private void SetDefaultSize()
    {
        setWidthHeight(DEFAULT_WIDTH, DEFAULT_HEIGHT);
        setMaxHealth(DEFAULT_MAX_HEALTH);
        setInitialHealth(DEFAULT_MAX_HEALTH);
        // Обзор не задаётся, как у шахты: нейтральная фракция палатки делит туман войны
        // с варварскими ядрами, поэтому заданный обзор достался бы и варварам.
    }
}