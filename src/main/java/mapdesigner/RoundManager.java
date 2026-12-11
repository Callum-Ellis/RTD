package mapdesigner;

import java.util.ArrayList;
import java.util.Collections;
import java.util.function.IntConsumer;

final class RoundManager {
    // a wave is waiting, active, won, or lost.
    enum Phase { READY, ACTIVE, WON, LOST }

    // each entry keeps the type to spawn and any extra pause after it.
    private record Spawn(EnemyTier tier, float pauseAfter) {}


    interface EnemySpawner {
        void spawn(EnemyTier tier, float speed);
    }

    // these settings control wave size, timing, when different enemies start to appear.
    static final float STARTING_ROOMBA_SPEED = 4f;
    private static final double ROUND_MULTIPLIER = 1.2;
    private static final int GROUPED_FIRST_ROUND = 19;
    private static final int SHOWCASE_ROUND = 35;
    private static final float GROUP_PAUSE = 0.55f;
    private static final float MAX_SPEED = 12f;
    private static final float MIN_SPAWN_INTERVAL = 0.04f;
    private static final int ROUND_BONUS_BASE = 100;
    private static final int RED_FIRST_ROUND = 22;
    private static final int GREEN_PER_RED = 12;
    private static final int EASY_HEALTH_RAMP_START = 32;
    private static final double EASY_HEALTH_RAMP_STEP = 0.04;

    private final Difficulty difficulty;
    private final EnemySpawner spawnEnemy;
    private final IntConsumer addGold;
    // the list contains the current wave in spawn order. nextEnemy points to the first entry that has not been sent.
    private final ArrayList<Spawn> wave = new ArrayList<>();
    private Phase phase = Phase.READY;
    private int round = 1;
    private int nextEnemy;
    private float secondsUntilSpawn;
    private float waveSpeed;
    private float waveInterval;

    // remember the rules and the actions used for spawning and awarding gold.
    RoundManager(Difficulty difficulty, EnemySpawner spawnEnemy, IntConsumer addGold) {
        this.difficulty = difficulty;
        this.spawnEnemy = spawnEnemy;
        this.addGold = addGold;
    }

    // the round number shown in the HUD starts at one.
    int round() {
        return round;
    }

    // give later rounds tougher enemies, including extra health increase near the end of Easy mode(tm).
    double scaledHealth(EnemyTier tier) {
        double health = tier.health() * Math.pow(1.10, round / 10);
        if (difficulty == Difficulty.EASY && round >= EASY_HEALTH_RAMP_START) {
            int steps = round - EASY_HEALTH_RAMP_START + 1;
            health *= 1 + steps * EASY_HEALTH_RAMP_STEP;
        }
        return health;
    }

    // Easy and Hard end at different round numbers.
    int totalRounds() {
        return difficulty.totalRounds;
    }

    // tell the UI whether the start button should be available or the wave is already running.
    Phase phase() {
        return phase;
    }

    // both a win and a loss stop further wave updates.
    boolean isFinished() {
        return phase == Phase.WON || phase == Phase.LOST;
    }

    // build a full spawn list when the player starts a waiting wave.
    void startRound() {
        if (phase != Phase.READY) {
            return;
        }

        double multiplier = Math.pow(ROUND_MULTIPLIER, round - 1);
        // round 35 and the finale have larger counts than ordinary waves.
        boolean milestone = round == SHOWCASE_ROUND || round == difficulty.totalRounds;
        int regularLimit = difficulty == Difficulty.HARD ? 1250 : 1000;
        int milestoneSize = difficulty == Difficulty.HARD ? 2200 : 2000;
        int enemies = milestone ? milestoneSize : (int) Math.min(regularLimit,
                Math.round(difficulty.firstRoundSize * multiplier));
        waveSpeed = (float) Math.min(MAX_SPEED, STARTING_ROOMBA_SPEED * difficulty.speedMultiplier * multiplier);
        waveInterval = (float) Math.max(MIN_SPAWN_INTERVAL, difficulty.spawnInterval / multiplier);
        // each count includes that tier and the tiers above it
        int blueOrHigher = countAtLeast(enemies, 6);
        int greenOrHigher = countAtLeast(enemies, 12);
        int orangeCap = (int) (enemies * (difficulty == Difficulty.HARD ? 0.78 : 0.72));
        int orangeOrHigher = Math.min(orangeCap, countAtLeast(enemies, 19));
        // Alternate purple-heavy rounds with rounds that send more orange Roombas (so the player doesnt get bored)
        double purpleShare = (difficulty == Difficulty.HARD ? 0.45 : 0.35) + 0.10 * (round % 3);
        if (milestone) {
            purpleShare = difficulty == Difficulty.HARD ? 0.70 : 0.60;
        }
        int purple = Math.min((int) (enemies * purpleShare), countAtLeast(enemies, 27));
        int green = greenOrHigher - orangeOrHigher;
        int red = round < RED_FIRST_ROUND ? 0 : (green + GREEN_PER_RED / 2) / GREEN_PER_RED;
        // make the faster group first. some green Roombas are swapped for fireproof red to make the player annoyed
        var lightRobots = new ArrayList<Spawn>();
        addRobots(lightRobots, RoombaTier.TIER_1, enemies - blueOrHigher);
        addRobots(lightRobots, RoombaTier.TIER_2, blueOrHigher - greenOrHigher);
        addRobots(lightRobots, RoombaTier.TIER_3, green - red);
        addRobots(lightRobots, RoombaTier.RED, red);

        wave.clear();
        if (round < GROUPED_FIRST_ROUND) {
            wave.addAll(lightRobots);
            addRobots(wave, RoombaTier.TIER_4, orangeOrHigher - purple);
            Collections.shuffle(wave);
        } else {
            addRoombaGroups(lightRobots, orangeOrHigher - purple, purple, enemies);
        }
        addDishwashers();
        addHeavyRobots();

        nextEnemy = 0;
        secondsUntilSpawn = 0f;
        phase = Phase.ACTIVE;
    }

    // divide later waves into groups of light, orange, and purple robots. leave a brief gap between groups.
    private void addRoombaGroups(ArrayList<Spawn> lightRobots, int orange, int purple, int enemies) {
        Collections.shuffle(lightRobots);
        int groups = Math.clamp((enemies + 79) / 80, 2, 12);
        for (int i = 0; i < groups; i++) {
            int start = lightRobots.size() * i / groups;
            int end = lightRobots.size() * (i + 1) / groups;
            wave.addAll(lightRobots.subList(start, end));
            addRobots(wave, RoombaTier.TIER_4, orange * (i + 1) / groups - orange * i / groups);
            addRobots(wave, RoombaTier.TIER_5, purple * (i + 1) / groups - purple * i / groups);
            if (i + 1 < groups) {
                Spawn last = wave.getLast();
                wave.set(wave.size() - 1, new Spawn(last.tier(), GROUP_PAUSE));
            }
        }
    }

    // add each unlocked dishwasher type at spaced positions so they do not all arrive together.
    private void addDishwashers() {
        for (DishwasherTier tier : DishwasherTier.values()) {
            if (round < tier.firstRound) {
                continue;
            }
            int count = Math.min(3, 1 + (round - tier.firstRound) / 5);
            // Spread these through the wave so the Roombas they carry arrive in groups.
            int waveSize = wave.size();
            for (int i = 0; i < count; i++) {
                wave.add(waveSize * (i + 1) / (count + 1) + i, new Spawn(tier, 0f));
            }
        }
    }

    // first check for defeat. if a wave is active, pay its completion $$$$ or advance the spawn timer.
    void update(float seconds, int lives, boolean enemiesOnMap) {
        if (isFinished()) {
            return;
        }
        if (lives == 0) {
            phase = Phase.LOST;
            return;
        }
        if (phase != Phase.ACTIVE) {
            return;
        }

        //
        if (nextEnemy == wave.size() && !enemiesOnMap) {
            addGold.accept(ROUND_BONUS_BASE + round);
            if (round == difficulty.totalRounds) {
                phase = Phase.WON;
            } else {
                round++;
                phase = Phase.READY;
            }
            return;
        }

        secondsUntilSpawn -= seconds;
        // keep sending robots until the delay to the next spawn is positive.
        while (nextEnemy < wave.size() && secondsUntilSpawn <= 0f) {
            Spawn spawn = wave.get(nextEnemy);
            float speed = spawn.tier() == RoombaTier.TIER_5 ? waveSpeed * 0.85f : waveSpeed;
            spawnEnemy.spawn(spawn.tier(), speed);
            nextEnemy++;
            secondsUntilSpawn += waveInterval + spawn.pauseAfter();
        }
    }

    // pick the strongest heavy robot unlocked in this difficulty and add a few toward the end of the wave.
    private void addHeavyRobots() {
        HeavyRobotTier latest = null;
        for (HeavyRobotTier tier : HeavyRobotTier.values()) {
            if (round >= tier.firstRound - difficulty.tierLead) {
                latest = tier;
            }
        }
        if (latest == null) {
            return;
        }
        int roundsSinceDebut = round - latest.firstRound + difficulty.tierLead;
        int count = Math.min(5, 1 + roundsSinceDebut / 4);
        if (difficulty == Difficulty.EASY && latest == HeavyRobotTier.TITAN) {
            count += Math.min(2, roundsSinceDebut);
        }
        int lastRobot = wave.size();
        // space the heavy units through the second half, with one ending the wave
        for (int i = 1; i <= count; i++) {
            wave.add(lastRobot / 2 + (lastRobot - lastRobot / 2) * i / count + i - 1, new Spawn(latest, 0f));
        }
    }

    // count this tier and all tougher ones together. subtracting the next count later gives just the robots in this tier.
    private int countAtLeast(int enemies, int firstRound) {
        int roundsAvailable = Math.max(0, round - firstRound + difficulty.tierLead + 1);
        // the older the tier, the more of the wave it and higher tiers take up
        double share = 1 - Math.pow(difficulty.lowerTierRetention, roundsAvailable);
        return (int) Math.round(enemies * share);
    }

    private static void addRobots(ArrayList<Spawn> group, RoombaTier tier, int count) {
        for (int i = 0; i < count; i++) {
            group.add(new Spawn(tier, 0f));
        }
    }
}
