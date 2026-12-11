package mapdesigner;

// the same robot sprite shape with different colors and health (a rainbow of roombas, one could say)
public enum RoombaTier implements EnemyTier {
    // each row pairs a starting health with an image. red Roombas reuse the green tier's base health and get fire immunity when spawned.
    TIER_1(1, "Roomba.png"),
    TIER_2(3, "Roomba_Blue.png"),
    TIER_3(4, "Roomba_Green.png"),
    TIER_4(5, "Roomba_Orange.png"),
    TIER_5(10, "Roomba_Purple.png"),
    RED(TIER_3.health(), "Roomba_Red.png");

    private final int health;
    private final String spriteFile;

    RoombaTier(int health, String spriteFile) {
        this.health = health;
        this.spriteFile = spriteFile;
    }

    // return the base hit points for this tier.
    @Override
    public int health() {
        return health;
    }

    String spriteFile() {
        return spriteFile;
    }
}
