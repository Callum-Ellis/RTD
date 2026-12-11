package mapdesigner;

// stores the two sets of rules used when a run starts.
enum Difficulty {
    // settings in order: rounds, lives, cannon price multiplier, enemy speed multiplier, first wave size, and starting spawn delay.
    // then come the earlier debut offset, the amount of weak robots kept in later waves, and damage lists for the three tiers.
    EASY(40, 200, 0.85f, 0.90f, 4, 0.60f, 0, 0.89,
            new double[]{1.0, 1.8, 2.5}, new double[]{1.0, 1.60, 2.0}),
    HARD(60, 100, 1.08f, 1.13f, 5, 0.50f, 2, 0.81,
            new double[]{1.0, 2.1, 3.0}, new double[]{1.0, 1.90, 2.5});

    final int totalRounds;
    final int startingLives;
    final float speedMultiplier;
    final int firstRoundSize;
    final float spawnInterval;
    final int tierLead;
    final double lowerTierRetention;
    private final float priceMultiplier;
    private final double[] cannonDamage;
    private final double[] fireDamage;

    // save the settings so the wave manager, tower shop, and attacks can read them later.
    Difficulty(int totalRounds, int startingLives, float priceMultiplier, float speedMultiplier,
               int firstRoundSize, float spawnInterval, int tierLead, double lowerTierRetention,
               double[] cannonDamage, double[] fireDamage) {
        this.totalRounds = totalRounds;
        this.startingLives = startingLives;
        this.priceMultiplier = priceMultiplier;
        this.speedMultiplier = speedMultiplier;
        this.firstRoundSize = firstRoundSize;
        this.spawnInterval = spawnInterval;
        this.tierLead = tierLead;
        this.lowerTierRetention = lowerTierRetention;
        this.cannonDamage = cannonDamage;
        this.fireDamage = fireDamage;
    }

    // multiply the base cannon price and round to the nearest five gold.
    int price(int basePrice) {
        return Math.round(basePrice * priceMultiplier / 5f) * 5;
    }

    // damage lists start at position zero, so tier one reads position zero and tier three reads position two.
    double damage(boolean fireShooter, int tier) {
        return (fireShooter ? fireDamage : cannonDamage)[tier - 1];
    }
}
