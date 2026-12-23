package ru.gigabyteartur.weights_of_war.world;

import com.badlogic.gdx.graphics.Color;
import ru.gigabyteartur.weights_of_war.GameWorld;
import ru.gigabyteartur.weights_of_war.training.TrainingProfile;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

public final class WorldScenario
{
    public static final class CoreSpec
    {
        private final String name;
        private final String teamName;
        private final Color color;
        private final float xFrac;
        private final float yFrac;
        private final boolean scripted;

        public CoreSpec(String name, String teamName, Color color, float xFrac, float yFrac)
        {
            this(name, teamName, color, xFrac, yFrac, false);
        }

        public CoreSpec(String name, String teamName, Color color, float xFrac, float yFrac, boolean scripted)
        {
            this.name = Objects.requireNonNull(name);
            this.teamName = teamName;
            this.color = new Color(color);
            this.xFrac = xFrac;
            this.yFrac = yFrac;
            this.scripted = scripted;
        }

        public String getName() { return name; }
        public String getTeamName() { return teamName; }
        public Color getColor() { return new Color(color); }
        public float getXFrac() { return xFrac; }
        public float getYFrac() { return yFrac; }
        public boolean isScripted() { return scripted; }
    }

    private final String id;
    private final String name;
    private final List<CoreSpec> cores;
    private final WorldRules rules;
    private final TrainingProfile training;
    private final boolean randomCores;
    private final float timeLimitSeconds;
    private final boolean standardSaves;
    private final int mapWidth;
    private final int mapHeight;

    public WorldScenario(String id, String name, List<CoreSpec> cores, WorldRules rules,
                         TrainingProfile training, boolean randomCores, float timeLimitSeconds)
    {
        this(id, name, cores, rules, training, randomCores, timeLimitSeconds, false,
                GameWorld.MAP_WIDTH, GameWorld.MAP_HEIGHT);
    }

    private WorldScenario(String id, String name, List<CoreSpec> cores, WorldRules rules,
                          TrainingProfile training, boolean randomCores, float timeLimitSeconds, boolean standardSaves)
    {
        this(id, name, cores, rules, training, randomCores, timeLimitSeconds, standardSaves,
                GameWorld.MAP_WIDTH, GameWorld.MAP_HEIGHT);
    }

    private WorldScenario(String id, String name, List<CoreSpec> cores, WorldRules rules,
                          TrainingProfile training, boolean randomCores, float timeLimitSeconds,
                          boolean standardSaves, int mapWidth, int mapHeight)
    {
        if (!id.matches("[a-z0-9][a-z0-9-]*")) throw new IllegalArgumentException("Invalid scenario id: " + id);
        if (cores.isEmpty()) throw new IllegalArgumentException("A scenario needs at least one core");
        if (mapWidth <= 0 || mapHeight <= 0) throw new IllegalArgumentException("Map size must be positive: " + mapWidth + "x" + mapHeight);
        this.id = id;
        this.name = Objects.requireNonNull(name);
        this.cores = Collections.unmodifiableList(new ArrayList<>(cores));
        this.rules = Objects.requireNonNull(rules);
        this.training = training != null ? training : TrainingProfile.Standard();
        this.randomCores = randomCores;
        this.timeLimitSeconds = timeLimitSeconds;
        this.standardSaves = standardSaves;
        this.mapWidth = mapWidth;
        this.mapHeight = mapHeight;
    }

    WorldScenario UseStandardSaves()
    {
        return new WorldScenario(id, name, cores, rules, training, randomCores, timeLimitSeconds, true, mapWidth, mapHeight);
    }

    public boolean isStandardSaves() { return standardSaves; }

    public WorldScenario WithRules(WorldRules rules)
    {
        return new WorldScenario(id, name, cores, rules, training, randomCores, timeLimitSeconds, false, mapWidth, mapHeight);
    }

    public WorldScenario WithTraining(TrainingProfile training)
    {
        return new WorldScenario(id, name, cores, rules, training, randomCores, timeLimitSeconds, false, mapWidth, mapHeight);
    }

    public WorldScenario WithTimeLimit(float seconds)
    {
        return new WorldScenario(id, name, cores, rules, training, randomCores, seconds, false, mapWidth, mapHeight);
    }

    // Размер карты сценария в мировых единицах. Отличается от стандарта — мир
    // пишется в собственный каталог экспериментов (standardSaves сброшен).
    public WorldScenario WithMapSize(int width, int height)
    {
        return new WorldScenario(id, name, cores, rules, training, randomCores, timeLimitSeconds, false, width, height);
    }

    public String getId() { return id; }
    public String getName() { return name; }
    public List<CoreSpec> getCores() { return cores; }
    public WorldRules getRules() { return rules; }
    public TrainingProfile getTraining() { return training; }
    public boolean isRandomCores() { return randomCores; }
    public float getTimeLimitSeconds() { return timeLimitSeconds; }
    public int getMapWidth() { return mapWidth; }
    public int getMapHeight() { return mapHeight; }
}
