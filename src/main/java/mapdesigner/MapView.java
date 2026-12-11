package mapdesigner;

import com.jme3.asset.AssetManager;
import com.jme3.asset.AssetInfo;
import com.jme3.asset.TextureKey;
import com.jme3.material.Material;
import com.jme3.material.RenderState.BlendMode;
import com.jme3.math.ColorRGBA;
import com.jme3.renderer.queue.RenderQueue;
import com.jme3.scene.Geometry;
import com.jme3.scene.Node;
import com.jme3.scene.VertexBuffer.Type;
import com.jme3.scene.shape.Quad;
import com.jme3.texture.Texture;

import java.nio.FloatBuffer;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.Queue;

// draws the tiles. enemy movement and placement rules read TileMap directly.
final class MapView extends Node {
    private static final int[][] NEIGHBORS = {{-1, 0}, {1, 0}, {0, -1}, {0, 1}};

    // reuse a drawing material for every tile with the same terrain.
    MapView(TileMap map, AssetManager assets) {
        super("Tile map");

        // cache the art so tiles of the same type can share it
        EnumMap<Tile, TileSprite> sprites = new EnumMap<>(Tile.class);
        Quad[] hillQuads = new Quad[16];
        Quad flatQuad = new Quad(TileMap.TILE_SIZE, TileMap.TILE_SIZE);
        BridgeSpan[][] bridgeSpans = findBridgeSpans(map);
        for (int row = 0; row < map.height(); row++) {
            for (int column = 0; column < map.width(); column++) {
                Tile tile = map.tileAt(column, row);
                if (tile == Tile.EMPTY) {
                    continue;
                }

                TileSprite art = sprites.get(tile);
                if (art == null) {
                    art = loadSprite(assets, tile);
                    sprites.put(tile, art);
                }

                Quad mesh = flatQuad;
                if (art.hillAtlas) {
                    int edges = hillEdges(map, tile, column, row);
                    if (hillQuads[edges] == null) {
                        hillQuads[edges] = hillQuad(edges);
                    }
                    mesh = hillQuads[edges];
                } else if (art.bridgeDeck) {
                    mesh = bridgeSpans[row][column].quadAt(column, row);
                }
                Geometry sprite = new Geometry(tile.name(), mesh);
                sprite.setMaterial(art.material);
                sprite.setLocalTranslation(column * TileMap.TILE_SIZE, map.worldY(row), 0f);
                sprite.setQueueBucket(RenderQueue.Bucket.Transparent);
                attachChild(sprite);
            }
        }
    }

    private static final class TileSprite {
        private final Material material;
        private final boolean hillAtlas;
        private final boolean bridgeDeck;

        private TileSprite(Material material, boolean hillAtlas, boolean bridgeDeck) {
            this.material = material;
            this.hillAtlas = hillAtlas;
            this.bridgeDeck = bridgeDeck;
        }
    }

    // find groups of touching bridge tiles so each crossing can display one "deck".
    private static BridgeSpan[][] findBridgeSpans(TileMap map) {
        BridgeSpan[][] spans = new BridgeSpan[map.height()][map.width()];
        boolean[][] visited = new boolean[map.height()][map.width()];
        for (int row = 0; row < map.height(); row++) {
            for (int column = 0; column < map.width(); column++) {
                if (!visited[row][column] && map.tileAt(column, row) == Tile.BRIDGE) {
                    markBridge(map, column, row, visited, spans);
                }
            }
        }
        return spans;
    }

    // walks outward from the first bridge tile and remember the furthest edges of the crossing
    private static void markBridge(TileMap map, int column, int row, boolean[][] visited, BridgeSpan[][] spans) {
        // use a queue to visit every connected bridge tile once
        ArrayList<TileMap.Cell> bridgeTiles = new ArrayList<>();
        Queue<TileMap.Cell> toVisit = new ArrayDeque<>();
        toVisit.add(new TileMap.Cell(column, row));
        visited[row][column] = true;

        int left = column;
        int right = column;
        int top = row;
        int bottom = row;
        while (!toVisit.isEmpty()) {
            TileMap.Cell cell = toVisit.remove();
            bridgeTiles.add(cell);
            left = Math.min(left, cell.column());
            right = Math.max(right, cell.column());
            top = Math.min(top, cell.row());
            bottom = Math.max(bottom, cell.row());

            for (int[] step : NEIGHBORS) {
                int nextColumn = cell.column() + step[0];
                int nextRow = cell.row() + step[1];
                if (map.tileAt(nextColumn, nextRow) == Tile.BRIDGE && !visited[nextRow][nextColumn]) {
                    visited[nextRow][nextColumn] = true;
                    toVisit.add(new TileMap.Cell(nextColumn, nextRow));
                }
            }
        }

        // the longer dimension determines which way the deck image should face
        int width = right - left + 1;
        int height = bottom - top + 1;
        BridgeSpan span;
        if (width >= height) {
            span = new BridgeSpan(left, width, true);
        } else {
            span = new BridgeSpan(top, height, false);
        }
        for (TileMap.Cell cell : bridgeTiles) {
            spans[cell.row()][cell.column()] = span;
        }
    }

    // saves one bridge's direction, starting tile and length for all it's pieces.
    private static final class BridgeSpan {
        private final int start;
        private final int length;
        private final boolean horizontal;

        private BridgeSpan(int start, int length, boolean horizontal) {
            this.start = start;
            this.length = length;
            this.horizontal = horizontal;
        }

        // show only the matching slice of the deck image inside this square. a vertical deck also turns the image coordinates.
        Quad quadAt(int column, int row) {
            Quad quad = new Quad(TileMap.TILE_SIZE, TileMap.TILE_SIZE);
            FloatBuffer original = quad.getFloatBuffer(Type.TexCoord);
            float[] uv = new float[8];
            // spread one three-section deck across the whole crossing
            int offset = (horizontal ? column : row) - start;
            for (int i = 0; i < uv.length; i += 2) {
                float x = original.get(i);
                float y = original.get(i + 1);
                uv[i] = (offset + (horizontal ? x : 1f - y)) / length;
                uv[i + 1] = horizontal ? y : x;
            }
            quad.setBuffer(Type.TexCoord, 2, uv);
            return quad;
        }
    }

    // number the exposed sides so each combination can pick a different picture.
    private static int hillEdges(TileMap map, Tile tile, int column, int row) {
        int edges = 0;
        if (map.tileAt(column, row - 1) != tile) {
            edges += 1;
        }
        if (map.tileAt(column + 1, row) != tile) {
            edges += 2;
        }
        if (map.tileAt(column, row + 1) != tile) {
            edges += 4;
        }
        if (map.tileAt(column - 1, row) != tile) {
            edges += 8;
        }
        return edges;
    }

    // an atlas combines several pictures into one image. give this square coordinates for just its own hill piece.
    private static Quad hillQuad(int edges) {
        Quad quad = new Quad(TileMap.TILE_SIZE, TileMap.TILE_SIZE);
        // select one tile out of the 4 by 4 atlas. texture y starts at the bottom
        float left = (edges % 4) / 4f;
        float bottom = (3 - edges / 4) / 4f;
        FloatBuffer original = quad.getFloatBuffer(Type.TexCoord);
        float[] region = new float[8];
        for (int i = 0; i < region.length; i += 2) {
            region[i] = left + original.get(i) / 4f;
            region[i + 1] = bottom + original.get(i + 1) / 4f;
        }
        quad.setBuffer(Type.TexCoord, 2, region);
        return quad;
    }

    // try the level artwork first, then the built-in bridge or hill preview, then a plain color.
    private TileSprite loadSprite(AssetManager assets, Tile tile) {
        Material material = new Material(assets, "Common/MatDefs/Misc/Unshaded.j3md");
        TextureKey key = new TextureKey("art/tiles/" + tile.sprite(), true);
        AssetInfo sprite = assets.locateAsset(key);
        boolean hillAtlas = false;
        boolean bridgeDeck = false;
        if (sprite == null) {
            String preview = null;
            if (tile == Tile.BRIDGE) {
                preview = "bridge-deck-preview.png";
            } else if (tile == Tile.LOW_HILL) {
                preview = "low_hill-preview.png";
            } else if (tile == Tile.HIGH_HILL) {
                preview = "high_hill-preview.png";
            }
            if (preview != null) {
                key = new TextureKey("art/tiles/" + preview, true);
                sprite = assets.locateAsset(key);
                hillAtlas = tile.isHill();
                bridgeDeck = tile == Tile.BRIDGE;
            }
        }

        if (sprite == null) {
            int rgb = tile.previewColor();
            material.setColor("Color", new ColorRGBA(
                    ((rgb >> 16) & 0xff) / 255f, ((rgb >> 8) & 0xff) / 255f, (rgb & 0xff) / 255f, 1f));
            return new TileSprite(material, false, false);
        }

        key.setGenerateMips(false);
        Texture texture = assets.loadTexture(key);
        // use nearest filtering to keep the pixel edges ~crisp~ (slowed + reverb)
        texture.setMagFilter(Texture.MagFilter.Nearest);
        texture.setMinFilter(Texture.MinFilter.NearestNoMipMaps);

        material.setTexture("ColorMap", texture);
        material.getAdditionalRenderState().setBlendMode(BlendMode.Alpha);
        return new TileSprite(material, hillAtlas, bridgeDeck);
    }
}
