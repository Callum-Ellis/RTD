package mapdesigner;

// holds the stats for the larger robots. Main uses their tiers to decide which children they release.
enum HeavyRobotTier implements EnemyTier {
    // each row gives base health, speed multiplier, lives lost on escape, drawing size, debut round, and image.
    SIEGE(45, 0.55f, 5, 1.8f, 24, "Siege.png"),
    REINFORCED(90, 0.42f, 10, 2.1f, 31, "Reinforced.png"),
    TITAN(240, 0.26f, 20, 2.7f, 38, "Titan.png");

    private final int health;
    final float speedMultiplier;
    final int livesOnEscape;
    final float spriteScale;
    final int firstRound;
    final String spriteFile;

    HeavyRobotTier(int health, float speedMultiplier, int livesOnEscape, float spriteScale,
                   int firstRound, String spriteFile) {
        this.health = health;
        this.speedMultiplier = speedMultiplier;
        this.livesOnEscape = livesOnEscape;
        this.spriteScale = spriteScale;
        this.firstRound = firstRound;
        this.spriteFile = spriteFile;
    }

    // give the wave manager the starting health used by its scaling rules.
    @Override
    public int health() {
        return health;
    }
}
