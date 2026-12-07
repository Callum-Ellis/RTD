# jMonkey Map Designer

Open this folder in IntelliJ as a Gradle project. Use JDK 21 or newer and run the Gradle **run** task. On macOS you can also run `./gradlew run` from this folder.

Edit `src/main/resources/maps/map.txt`, then rerun the project to preview your changes. Each character is one 16 × 16 tile. Give every row the same number of characters and use `_` for blank space. Click a tile in the preview to place a marker and see its column, row, tile type, and sprite. The first column and first row are both zero.

| Symbol | Terrain | Sprite filename |
| --- | --- | --- |
| `d` | Dirt | `dirt.png` |
| `g` | Grass | `grass.png` |
| `s` | Sand | `sand.png` |
| `~` | Water | `water.png` |
| `h` | Low hill | `low_hill.png` |
| `H` | High hill | `high_hill.png` |
| `.` | Path | `path.png` |
| `B` | Wooden bridge | `bridge.png` |

Put your PNGs in `src/main/resources/art/tiles` and use the filenames above. Tiles with missing art show a temporary solid color. The map uses 16 × 16 world units per tile, and 16 × 16 PNGs match the scale of the existing sprites. Use `_` for empty space. The bridge uses a temporary plank sprite until you add your own art. Hills use built-in grassy tops and shaded rock faces. Add `low_hill.png` or `high_hill.png` to replace the corresponding hill preview with your own sprite.

`Tile.java` defines the symbols and filenames. `MapView.java` uses an `EnumMap<Tile, Material>` to share sprite materials among tiles of the same type.

## Check what an object is on

`tileUnder` looks up the tile at a jMonkeyEngine object's world position. For a character, put the origin of its node at its feet. Move the sprite within that node to line up the art.

```java
Tile ground = map.tileUnder(character);

if (ground == Tile.WATER) {
    System.out.println("Standing on water");
} else if (ground == Tile.LOW_HILL) {
    System.out.println("Standing on a low hill");
} else if (ground == Tile.HIGH_HILL) {
    System.out.println("Standing on a high hill");
}
```

Use `map.tileAtWorld(x, y)` if you already have a position, or `map.tileAt(column, row)` if you have text-map coordinates. Empty cells and points outside the map return `Tile.EMPTY`. The check uses one point, so a wide object's corners can be checked separately with `tileAtWorld`.

## River loop map

The playable map is a 64 × 40 rectangle. The entrance is at column 0, row 8 and the exit is at column 0, row 25. The river loop has a radius of 9 tiles, and `B` marks the sections that cross water.

`map.tileUnder(enemy).isPath()` returns true for both normal path and bridge tiles. Use an ordered list of waypoints for movement through the crossings.
