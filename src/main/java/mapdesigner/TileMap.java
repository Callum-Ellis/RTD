package mapdesigner;

import com.jme3.scene.Spatial;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;

public final class TileMap {
    public static final int TILE_SIZE = 16;

    // rows and columns start at zero, in the top left of the text file
    public record Cell(int column, int row) {}

    private final Tile[][] grid;

    private TileMap(Tile[][] grid) {
        this.grid = grid;
    }

    public static TileMap load(String resource) throws IOException {
        var stream = TileMap.class.getResourceAsStream(resource);
        if (stream == null) {
            throw new IOException("Map file not found: " + resource);
        }
        try (var reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            return parse(reader.lines().toList());
        }
    }

    public static TileMap parse(List<String> rows) {
        if (rows.isEmpty() || rows.getFirst().isEmpty()) {
            throw new IllegalArgumentException("The map is empty");
        }

        int width = rows.getFirst().length();
        var grid = new Tile[rows.size()][width];
        for (int row = 0; row < rows.size(); row++) {
            String line = rows.get(row);
            if (line.length() != width) {
                throw new IllegalArgumentException("Row " + (row + 1) + " must have " + width + " symbols");
            }
            for (int column = 0; column < width; column++) {
                try {
                    grid[row][column] = Tile.fromSymbol(line.charAt(column));
                } catch (IllegalArgumentException error) {
                    throw new IllegalArgumentException(error.getMessage()
                            + " at row " + (row + 1) + ", column " + (column + 1), error);
                }
            }
        }
        return new TileMap(grid);
    }

    public int width() {
        return grid[0].length;
    }

    public int height() {
        return grid.length;
    }

    public Tile tileAt(int column, int row) {
        if (column < 0 || column >= width() || row < 0 || row >= height()) {
            return Tile.EMPTY;
        }
        return grid[row][column];
    }

    // jmonkey y goes up, so the bottom map row starts at world y zero
    int worldY(int row) {
        return (height() - 1 - row) * TILE_SIZE;
    }

    public Cell cellAtWorld(float x, float y) {
        if (!Float.isFinite(x) || !Float.isFinite(y)
                || x < 0 || y < 0 || x >= (float) width() * TILE_SIZE || y >= (float) height() * TILE_SIZE) {
            return null;
        }

        int column = (int) (x / TILE_SIZE);
        int row = height() - 1 - (int) (y / TILE_SIZE);
        return new Cell(column, row);
    }

    public Tile tileAtWorld(float x, float y) {
        Cell cell = cellAtWorld(x, y);
        return cell == null ? Tile.EMPTY : tileAt(cell.column(), cell.row());
    }

    // use the object's origin as its contact point and ignore its drawing layer (z)
    public Tile tileUnder(Spatial object) {
        var position = object.getWorldTranslation();
        return tileAtWorld(position.x, position.y);
    }
}
