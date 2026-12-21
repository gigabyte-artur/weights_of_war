package ru.gigabyteartur.weights_of_war.world;

import com.badlogic.gdx.graphics.Color;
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

    public WorldScenario(String id, String name, List<CoreSpec> cores, WorldRules rules,
                         TrainingProfile training, boolean randomCores, float timeLimitSeconds)
    {
        this(id, name, cores, rules, training, randomCores, timeLimitSeconds, false);
    }

    private WorldScenario(String id, String name, List<CoreSpec> cores, WorldRules rules,
                          TrainingProfile training, boolean randomCores, float timeLimitSeconds, boolean standardSaves)
    {
        if (!id.matches("[a-z0-9][a-z0-9-]*")) throw new IllegalArgumentException("Invalid scenario id: " + id);
        if (cores.isEmpty()) throw new IllegalArgumentException("A scenario needs at least one core");
        this.id = id;
        this.name = Objects.requireNonNull(name);
        this.cores = Collections.unmodifiableList(new ArrayList<>(cores));
        this.rules = Objects.requireNonNull(rules);
        this.training = training != null ? training : TrainingProfile.Standard();
        this.randomCores = randomCores;
        this.timeLimitSeconds = timeLimitSeconds;
        this.standardSaves = standardSaves;
    }

    WorldScenario UseStandardSaves()
    {
        return new WorldScenario(id, name, cores, rules, training, randomCores, timeLimitSeconds, true);
    }

    public boolean isStandardSaves() { return standardSaves; }

    public WorldScenario WithRules(WorldRules rules)
    {
        return new WorldScenario(id, name, cores, rules, training, randomCores, timeLimitSeconds);
    }

    public WorldScenario WithTraining(TrainingProfile training)
    {
        return new WorldScenario(id, name, cores, rules, training, randomCores, timeLimitSeconds);
    }

    public WorldScenario WithTimeLimit(float seconds)
    {
        return new WorldScenario(id, name, cores, rules, training, randomCores, seconds);
    }

    public String getId() { return id; }
    public String getName() { return name; }
    public List<CoreSpec> getCores() { return cores; }
    public WorldRules getRules() { return rules; }
    public TrainingProfile getTraining() { return training; }
    public boolean isRandomCores() { return randomCores; }
    public float getTimeLimitSeconds() { return timeLimitSeconds; }
}
