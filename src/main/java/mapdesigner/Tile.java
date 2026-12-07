package mapdesigner;

// each tile has a map symbol, a sprite filename, and a color while the art is missing
public enum Tile {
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

    static Tile fromSymbol(char symbol) {
        for (Tile tile : values()) {
            if (tile.symbol == symbol) {
                return tile;
            }
        }
        throw new IllegalArgumentException("Unknown tile symbol '" + symbol + "'");
    }
}
