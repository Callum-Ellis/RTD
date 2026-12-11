package mapdesigner;

// each tile has a map symbol, a sprite filename, and a color while the art is missing
public enum Tile {
    // each line lists the letter in the map file, the image name, and a backup color used when there is no picture.
    EMPTY('_', null, 0x000000),
    DIRT('d', "dirt.png", 0x93674E),
    GRASS('g', "grass.png", 0x789655),
    SAND('s', "sand.png", 0xD7BE80),
    WATER('~', "water.png", 0x4C82AA),
    LOW_HILL('h', "low_hill.png", 0x547D57),
    HIGH_HILL('H', "high_hill.png", 0x394F46),
    PATH('.', "path.png", 0xAE9A83),
    BRIDGE('B', "bridge.png", 0xA76C42);

    private final char symbol;
    private final String sprite;
    private final int previewColor;

    Tile(char symbol, String sprite, int previewColor) {
        this.symbol = symbol;
        this.sprite = sprite;
        this.previewColor = previewColor;
    }

    // give the renderer a solid color to use as a backup.
    int previewColor() {
        return previewColor;
    }

    public String sprite() {
        return sprite;
    }

    // enemy routes can use both ground paths and bridges
    public boolean isPath() {
        return this == PATH || this == BRIDGE;
    }

    // both elevations give towers the range and damage rules for high ground.
    public boolean isHill() {
        return this == LOW_HILL || this == HIGH_HILL;
    }

    // the extra height changes where the shot looks like it is rolling probably
    float cannonballLift() {
        if (this == HIGH_HILL) {
            return 10f;
        }
        if (this == LOW_HILL) {
            return 6f;
        }
        return 0f;
    }

    public boolean isLowGround() {
        // the brown dirt patches beside the river are muddy low ground
        return this == DIRT;
    }

    static Tile fromSymbol(char symbol) {

        for (Tile tile : values()) {
            if (tile.symbol == symbol) {
                return tile;
            }
        }
        throw new IllegalArgumentException("Unknown tile symbol '" + symbol + "'");
    }
}
