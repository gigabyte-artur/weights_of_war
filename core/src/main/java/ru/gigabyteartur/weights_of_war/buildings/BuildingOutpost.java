package ru.gigabyteartur.weights_of_war.buildings;

import ru.gigabyteartur.weights_of_war.GameWorld;
import ru.gigabyteartur.weights_of_war.TextureCache;

// Аванпост: нейтральное здание, захватываемое как медицинская палатка. Золота и радиуса
// действия у него нет — вместо этого аванпост владельца становится альтернативной точкой
// спавна волн: новая волна выпускается из случайного якоря между ядром фракции и всеми
// её аванпостами (BuildingCore.FindSpawnAnchor).
public class BuildingOutpost extends BuildingCapturableNeutral
{
    public final static int DEFAULT_WIDTH = 80;              // Ширина аванпоста.
    public final static int DEFAULT_HEIGHT = 80;             // Высота аванпоста.
    public final static int DEFAULT_MAX_HEALTH = 500;        // Прочность аванпоста: её нельзя снизить навсегда.

    public BuildingOutpost()
    {
        super();
        SetDefaultSize();
    }

    public BuildingOutpost(int x, int y)
    {
        super(x, y);
        SetDefaultSize();
    }

    @Override
    public void SetMainTexture()
    {
        mainTexture = TextureCache.GetTexture("outpost.png");
    }

    @Override
    public String GetClassName()
    {
        return "Аванпост";
    }

    // Установка размеров и здоровья по умолчанию.
    private void SetDefaultSize()
    {
        setWidthHeight(DEFAULT_WIDTH, DEFAULT_HEIGHT);
        setMaxHealth(DEFAULT_MAX_HEALTH);
        setInitialHealth(DEFAULT_MAX_HEALTH);
        // Обзор не задаётся, как у шахты и палатки: нейтральная фракция аванпоста делит
        // туман войны с варварскими ядрами, поэтому заданный обзор достался бы и варварам.
    }
}