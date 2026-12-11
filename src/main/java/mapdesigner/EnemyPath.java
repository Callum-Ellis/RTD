package mapdesigner;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

// turns a text file of route coordinates into a checked list of positions the enemies can walk through.
public final class EnemyPath {
    // a point saves the exact x and y location in the world
    static final class Point {
        final float x;
        final float y;

        Point(float x, float y) {
            this.x = x;
            this.y = y;
        }
    }

    private final ArrayList<Point> points;

    private EnemyPath(ArrayList<Point> points) {
        this.points = points;
    }

    // read the packaged route file, then validate and join its sections.
    public static EnemyPath load(TileMap map, String resource, int loopLaps) throws IOException {
        return parse(map, TextFiles.readLines(resource), loopLaps);
    }

    // blank lines separate the road into the approach, the closed loop, and the exit.
    static EnemyPath parse(TileMap map, List<String> lines, int loopLaps) {
        if (loopLaps < 1) {
            throw new IllegalArgumentException("The small loop needs at least one lap");
        }

        ArrayList<ArrayList<TileMap.Cell>> sections = new ArrayList<>();
        ArrayList<TileMap.Cell> section = new ArrayList<>();
        for (String line : lines) {
            if (line.isBlank()) {
                if (!section.isEmpty()) {
                    sections.add(section);
                    section = new ArrayList<>();
                }
            } else {
                section.add(readCell(line));
            }
        }
        if (!section.isEmpty()) {
            sections.add(section);
        }
        if (sections.size() != 3) {
            throw new IllegalArgumentException("The route needs three sections: approach, loop, and exit");
        }
        for (ArrayList<TileMap.Cell> part : sections) {
            if (part.size() < 2) {
                throw new IllegalArgumentException("Each route section needs at least two waypoints");
            }
        }

        // all three sections must meet at the same spot. an enemy reaches it, circles back an amount of times, and leaves along the exit.
        ArrayList<TileMap.Cell> approach = sections.get(0);
        ArrayList<TileMap.Cell> loop = sections.get(1);
        ArrayList<TileMap.Cell> exit = sections.get(2);
        TileMap.Cell junction = approach.get(approach.size() - 1);
        if (!junction.equals(loop.get(0)) || !junction.equals(loop.get(loop.size() - 1)) || !junction.equals(exit.get(0))) {
            throw new IllegalArgumentException("The approach, loop, and exit must meet at the same junction");
        }

        ArrayList<Point> route = toPoints(map, approach);
        ArrayList<Point> loopPoints = toPoints(map, loop);
        ArrayList<Point> exitPoints = toPoints(map, exit);
        for (int lap = 0; lap < loopLaps; lap++) {
            appendAfterJunction(route, loopPoints);
        }
        appendAfterJunction(route, exitPoints);
        return new EnemyPath(route);
    }

    private static void appendAfterJunction(ArrayList<Point> route, ArrayList<Point> section) {
        // the route already ends at this section's first point
        for (int index = 1; index < section.size(); index++) {
            route.add(section.get(index));
        }
    }

    // turn a text line such as 6,4 into a column and row. map starts counting at topp left
    private static TileMap.Cell readCell(String line) {
        String[] parts = line.split(",", -1);
        if (parts.length == 2) {
            try {
                return new TileMap.Cell(Integer.parseInt(parts[0].strip()), Integer.parseInt(parts[1].strip()));
            } catch (NumberFormatException error) {
                throw new IllegalArgumentException("Expected column,row in enemy route: " + line, error);
            }
        }
        throw new IllegalArgumentException("Expected column,row in enemy route: " + line);
    }

    // turn each tile number into the center of that tile in the game world.
    // test the tiles between the listed turns as well as the turns themselves.
    private static ArrayList<Point> toPoints(TileMap map, List<TileMap.Cell> cells) {
        ArrayList<Point> points = new ArrayList<>();
        for (TileMap.Cell cell : cells) {
            requirePathTile(map, cell.column(), cell.row());
            points.add(new Point(map.centerX(cell.column()), map.centerY(cell.row())));
        }

        // check every tile between turns so a segment can't cut across land or water
        for (int i = 1; i < cells.size(); i++) {
            TileMap.Cell start = cells.get(i - 1);
            TileMap.Cell end = cells.get(i);
            // Integer.compare gives -1, 0, or 1, which tells the loop whether to move left, stay even, or move right on that axis.
            int columnStep = Integer.compare(end.column(), start.column());
            int rowStep = Integer.compare(end.row(), start.row());
            if (columnStep == 0 && rowStep == 0) {
                throw new IllegalArgumentException("Repeated waypoint in enemy route: " + start);
            }
            if (columnStep != 0 && rowStep != 0) {
                throw new IllegalArgumentException("Enemy route waypoints must move along one axis: " + start + " to " + end);
            }

            int column = start.column() + columnStep;
            int row = start.row() + rowStep;
            while (column != end.column() || row != end.row()) {
                requirePathTile(map, column, row);
                column += columnStep;
                row += rowStep;
            }
        }
        return points;
    }

    // if a route runs through scenery, stop loading and report the location that needs to be corrected.
    private static void requirePathTile(TileMap map, int column, int row) {
        if (!map.tileAt(column, row).isPath()) {
            throw new IllegalArgumentException("Enemy route leaves the path at column " + column + ", row " + row);
        }
    }

    // the movement code asks for points one at a time as it reaches each turn.
    Point point(int index) {
        return points.get(index);
    }

    // the number of points lets the movement code detect the last one.
    int size() {
        return points.size();
    }
}
