package mapdesigner;

// maps offered by the game menu.
enum MapLayout {
    // the values list the visible name, tile file, route file, laps around the loop, and gold-outlined starter tile.
    RIVER("River Crossing", "/maps/map.txt", "/maps/enemy-route.txt", 2, new TileMap.Cell(4, 13)),
    PONDS("Pond Circuit", "/maps/ponds.txt", "/maps/ponds-route.txt", 1, new TileMap.Cell(6, 6));

    final String name;
    final String tiles;
    final String route;
    final int laps;
    final TileMap.Cell starterTile;

    // store those settings together so starting, restarting, and the tutorial use the same map.
    MapLayout(String name, String tiles, String route, int laps, TileMap.Cell starterTile) {
        this.name = name;
        this.tiles = tiles;
        this.route = route;
        this.laps = laps;
        this.starterTile = starterTile;
    }
}
