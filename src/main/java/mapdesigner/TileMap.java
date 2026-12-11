package mapdesigner;

import com.jme3.math.Vector3f;
import com.jme3.scene.Spatial;

import java.io.IOException;
import java.util.List;

// stores the map as rows and columns of Tile values. it also translates between tile numbers and positions in the world.
public final class TileMap {
    // the game uses sixteen world units per tile
    public static final int TILE_SIZE = 16;

    // rows and columns start at zero, in the top left of the text file
    public static final class Cell {
        private final int column;
        private final int row;

        public Cell(int column, int row) {
            this.column = column;
            this.row = row;
        }

        public int column() {
            return column;
        }

        public int row() {
            return row;
        }

        @Override
        public boolean equals(Object other) {
            if (!(other instanceof Cell)) {
                return false;
            }
            Cell cell = (Cell) other;
            return column == cell.column && row == cell.row;
        }

        @Override
        public int hashCode() {
            return 31 * column + row;
        }

        @Override
        public String toString() {
            return "(" + column + ", " + row + ")";
        }
    }

    // the first bracket selects a row and the second selects a column.
    private final Tile[][] grid; // access the grid in row, column

    private TileMap(Tile[][] grid) {
        this.grid = grid;
    }

    // read the level from the resources folder before parsing its symbols.
    public static TileMap load(String resource) throws IOException {
        return parse(TextFiles.readLines(resource));
    }

    // require a rectangular grid. turn each letter into terrain and report the exact location of invalid symbols.
    public static TileMap parse(List<String> rows) {
        if (rows.isEmpty() || rows.get(0).isEmpty()) {
            throw new IllegalArgumentException("The map is empty");
        }

        int width = rows.get(0).length();
        Tile[][] grid = new Tile[rows.size()][width];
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

    // a lookup off the edge returns empty terrain
    public Tile tileAt(int column, int row) {
        if (!contains(column, row)) {
            return Tile.EMPTY;
        }
        return grid[row][column];
    }

    // check the bounds before using a row and column to access the array.
    boolean contains(int column, int row) {
        return column >= 0 && column < width() && row >= 0 && row < height();
    }

    // jmonkey y goes up, so the bottom map row starts at world y zero
    int worldY(int row) {
        return (height() - 1 - row) * TILE_SIZE;
    }

    // start at the left side of the column and move halfway across the tile.
    float centerX(int column) {
        return column * TILE_SIZE + TILE_SIZE / 2f;
    }

    // start at the bottom of the row in world coordinates and move halfway up.
    float centerY(int row) {
        return worldY(row) + TILE_SIZE / 2f;
    }

    // turn a point back into a tile address. the vertical axis is flipped because the text map counts downward.
    public Cell cellAtWorld(float x, float y) {
        if (!Float.isFinite(x) || !Float.isFinite(y)
                || x < 0 || y < 0 || x >= (float) width() * TILE_SIZE || y >= (float) height() * TILE_SIZE) {
            return null;
        }

        int column = (int) (x / TILE_SIZE);
        int row = height() - 1 - (int) (y / TILE_SIZE);
        return new Cell(column, row);
    }

    // combine the coordinate conversion and the terrain lookup for shots and effects.
    public Tile tileAtWorld(float x, float y) {
        Cell cell = cellAtWorld(x, y);
        if (cell == null) {
            return Tile.EMPTY;
        }
        return tileAt(cell.column(), cell.row());
    }

    // use the object's origin as its contact point and ignore its drawing layer (z)
    public Tile tileUnder(Spatial object) {
        Vector3f position = object.getWorldTranslation();
        return tileAtWorld(position.x, position.y);
    }
}
