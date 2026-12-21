package ru.gigabyteartur.weights_of_war.world;

import ru.gigabyteartur.weights_of_war.training.TrainingProfile;
import java.util.Random;

public final class RunOptions
{
    private Long seed;
    private Random random;
    private Boolean randomCores;
    private TrainingProfile training;
    private String savesDirectory;
    private String donorDirectory;
    private boolean networkLoading = true;
    private boolean networkSaving = true;
    private float gameSpeed = 2f;
    private int maxGenerations;
    private Float timeLimitSeconds;

    public RunOptions WithSeed(long seed) { this.seed = seed; this.random = null; return this; }
    public RunOptions WithRandom(Random random) { this.random = random; this.seed = null; return this; }
    public RunOptions WithRandomCores(boolean enabled) { randomCores = enabled; return this; }
    public RunOptions WithTraining(TrainingProfile profile) { training = profile; return this; }
    public RunOptions WithSavesDirectory(String path) { savesDirectory = path; return this; }
    public RunOptions WithDonorDirectory(String path) { donorDirectory = path; return this; }
    public RunOptions WithNetworkLoading(boolean enabled) { networkLoading = enabled; return this; }
    public RunOptions WithNetworkSaving(boolean enabled) { networkSaving = enabled; return this; }
    public RunOptions WithGameSpeed(float speed) { gameSpeed = speed; return this; }
    public RunOptions WithMaxGenerations(int generations) { maxGenerations = generations; return this; }
    public RunOptions WithTimeLimit(float seconds) { timeLimitSeconds = seconds; return this; }

    public RunOptions ReadArguments(String[] args, int start)
    {
        for (int i = start; i < args.length; i++)
        {
            String option = args[i];
            switch (option)
            {
                case "--no-load": WithNetworkLoading(false); break;
                case "--no-save": WithNetworkSaving(false); break;
                case "--seed": WithSeed(Long.parseLong(ArgumentValue(args, ++i, option))); break;
                case "--generations": WithMaxGenerations(Integer.parseInt(ArgumentValue(args, ++i, option))); break;
                case "--seconds": WithTimeLimit(Float.parseFloat(ArgumentValue(args, ++i, option))); break;
                case "--speed": WithGameSpeed(Float.parseFloat(ArgumentValue(args, ++i, option))); break;
                case "--saves": WithSavesDirectory(ArgumentValue(args, ++i, option)); break;
                case "--donors": WithDonorDirectory(ArgumentValue(args, ++i, option)); break;
                case "--fitness":
                    String fitness = ArgumentValue(args, ++i, option);
                    if (fitness.equals("standard")) WithTraining(TrainingProfile.Standard());
                    else if (fitness.equals("kills")) WithTraining(TrainingProfile.KillsOnly());
                    else throw new IllegalArgumentException("Unknown fitness: " + fitness + ". Available: standard, kills");
                    break;
                default: throw new IllegalArgumentException("Unknown option: " + option);
            }
        }
        if (!Float.isFinite(gameSpeed) || gameSpeed <= 0f || maxGenerations < 0
                || timeLimitSeconds != null && (!Float.isFinite(timeLimitSeconds) || timeLimitSeconds < 0f))
            throw new IllegalArgumentException("Speed must be positive; generation and time limits must be non-negative");
        return this;
    }

    private static String ArgumentValue(String[] args, int index, String option)
    {
        if (index >= args.length || args[index].startsWith("--"))
            throw new IllegalArgumentException("Missing value for " + option);
        return args[index];
    }

    public Random CreateRandom() { return random != null ? random : seed != null ? new Random(seed) : new Random(); }
    public boolean RandomCores(WorldScenario scenario) { return randomCores != null ? randomCores : scenario.isRandomCores(); }
    public TrainingProfile Training(WorldScenario scenario) { return training != null ? training : scenario.getTraining(); }
    public String getSavesDirectory() { return savesDirectory; }
    public String getDonorDirectory() { return donorDirectory; }
    public boolean isNetworkLoading() { return networkLoading; }
    public boolean isNetworkSaving() { return networkSaving; }
    public float getGameSpeed() { return gameSpeed; }
    public int getMaxGenerations() { return maxGenerations; }
    public float TimeLimit(WorldScenario scenario) { return timeLimitSeconds != null ? timeLimitSeconds : scenario.getTimeLimitSeconds(); }

    public RunOptions ForGame(int gameNumber)
    {
        RunOptions options = new RunOptions();
        options.seed = seed != null ? seed + gameNumber - 1 : null;
        options.random = random;
        options.randomCores = randomCores;
        options.training = training;
        options.savesDirectory = savesDirectory;
        options.donorDirectory = donorDirectory;
        options.networkLoading = networkLoading;
        options.networkSaving = networkSaving;
        options.gameSpeed = gameSpeed;
        options.maxGenerations = maxGenerations;
        options.timeLimitSeconds = timeLimitSeconds;
        return options;
    }
}
