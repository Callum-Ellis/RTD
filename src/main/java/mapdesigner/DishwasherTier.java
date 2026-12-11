package mapdesigner;

// holds the stats and cargo/babies for the three versions of the dishwasher enemy.
enum DishwasherTier implements EnemyTier {
    // each row gives the debut round, health, speed multiplier, lives lost on escape, drawing size, and image.
    // the last two values give the child type and how many to release when the dishwasher is destroyed.
    DISHWASHER(25, 32, 0.68f, 3, 1.7f, "Dishwasher.png", RoombaTier.TIER_3, 4),
    INDUSTRIAL(40, 65, 0.56f, 6, 1.9f, "Dishwasher_Industrial.png", RoombaTier.TIER_4, 5),
    DELUXE(50, 135, 0.42f, 12, 2.2f, "Dishwasher_Deluxe.png", INDUSTRIAL, 3);

    final int firstRound;
    private final int health;
    final float speedMultiplier;
    final int livesOnEscape;
    final float spriteScale;
    final String spriteFile;
    final EnemyTier contents;
    final int contentsCount;

    DishwasherTier(int firstRound, int health, float speedMultiplier, int livesOnEscape,
                   float spriteScale, String spriteFile, EnemyTier contents, int contentsCount) {
        this.firstRound = firstRound;
        this.health = health;
        this.speedMultiplier = speedMultiplier;
        this.livesOnEscape = livesOnEscape;
        this.spriteScale = spriteScale;
        this.spriteFile = spriteFile;
        this.contents = contents;
        this.contentsCount = contentsCount;
    }

    // give the wave manager the starting health before it applies that round's multiplier.
    @Override
    public int health() {
        return health;
    }
}
