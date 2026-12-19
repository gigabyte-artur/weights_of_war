package ru.gigabyteartur.weights_of_war.buildings;

import ru.gigabyteartur.weights_of_war.TextureCache;

// Мастерская инженера: нейтральное здание, захватываемое как медицинская палатка. Ни золота,
// ни радиуса действия у неё нет — вместо этого каждая мастерская под контролем реальной
// фракции восстанавливает прочность всех зданий этой фракции на всей карте. Юниты чинятся
// и без мастерских (BattleUnitCommon), зданию же ремонтировать больше нечем.
public class BuildingEngineersWorkshop extends BuildingCapturableNeutral
{
    public final static int DEFAULT_WIDTH = 80;              // Ширина мастерской.
    public final static int DEFAULT_HEIGHT = 80;             // Высота мастерской.
    public final static int DEFAULT_MAX_HEALTH = 500;        // Прочность мастерской: её нельзя снизить навсегда.
    // Насколько одна мастерская ускоряет восстановление прочности зданий владельца, HP
    // в игровую секунду. Бонус линейный: три мастерской дают 3 HP/сек, а не 1.01^3.
    public final static float BUILDING_REGEN_PER_WORKSHOP = 1f;

    public BuildingEngineersWorkshop()
    {
        super();
        SetDefaultSize();
    }

    public BuildingEngineersWorkshop(int x, int y)
    {
        super(x, y);
        SetDefaultSize();
    }

    @Override
    public void SetMainTexture()
    {
        mainTexture = TextureCache.GetTexture("engineersworkshop.png");
    }

    @Override
    public String GetClassName()
    {
        return "Мастерская инженера";
    }

    // Установка размеров и здоровья по умолчанию.
    private void SetDefaultSize()
    {
        setWidthHeight(DEFAULT_WIDTH, DEFAULT_HEIGHT);
        setMaxHealth(DEFAULT_MAX_HEALTH);
        setInitialHealth(DEFAULT_MAX_HEALTH);
        // Обзор не задаётся, как у шахты и палатки: нейтральная фракция мастерской делит
        // туман войны с варварскими ядрами, поэтому заданный обзор достался бы и варварам.
    }
}
