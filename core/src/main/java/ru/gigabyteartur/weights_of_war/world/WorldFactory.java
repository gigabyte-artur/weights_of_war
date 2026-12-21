package ru.gigabyteartur.weights_of_war.world;

import ru.gigabyteartur.weights_of_war.GameWorld;

public final class WorldFactory
{
    private WorldFactory() {}

    public static GameWorld Create(WorldScenario scenario)
    {
        return Create(scenario, new RunOptions());
    }

    public static GameWorld Create(WorldScenario scenario, RunOptions options)
    {
        GameWorld world = new GameWorld();
        world.Init(scenario, options);
        return world;
    }
}
