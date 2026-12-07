package mapdesigner;

import com.jme3.asset.AssetManager;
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

import java.util.ArrayDeque;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;

final class MapView extends Node {
    private static final int[][] NEIGHBORS = {{-1, 0}, {1, 0}, {0, -1}, {0, 1}};

    MapView(TileMap map, AssetManager assets) {
        super("Tile map");

        // each symbol becomes a tile enum, which finds its sprite material in this map
        var sprites = new EnumMap<Tile, TileSprite>(Tile.class);
        var hillQuads = new HashMap<Integer, Quad>();
        var quad = new Quad(TileMap.TILE_SIZE, TileMap.TILE_SIZE);
        var bridgeSpans = bridgeSpans(map);
        for (int row = 0; row < map.height(); row++) {
            for (int column = 0; column < map.width(); column++) {
                Tile tile = map.tileAt(column, row);
                if (tile == Tile.EMPTY) {
                    continue;
                }

                // tiles of the same kind share the same material and texture
                TileSprite art = sprites.computeIfAbsent(tile, type -> loadSprite(assets, type));
                Quad mesh = quad;
                if (art.hillAtlas()) {
                    int edges = hillEdges(map, tile, column, row);
                    mesh = hillQuads.computeIfAbsent(edges, MapView::hillQuad);
                } else if (art.bridgeDeck()) {
                    mesh = bridgeSpans.get(new TileMap.Cell(column, row)).quadAt(column, row);
                }
                var sprite = new Geometry(tile.name(), mesh);
                sprite.setMaterial(art.material());
                sprite.setLocalTranslation(column * TileMap.TILE_SIZE, map.worldY(row), 0f);
                sprite.setQueueBucket(RenderQueue.Bucket.Transparent);
                attachChild(sprite);
            }
        }
    }

    private record TileSprite(Material material, boolean hillAtlas, boolean bridgeDeck) {}

    private static Map<TileMap.Cell, BridgeSpan> bridgeSpans(TileMap map) {
        var spans = new HashMap<TileMap.Cell, BridgeSpan>();
        var visited = new boolean[map.height()][map.width()];
        for (int row = 0; row < map.height(); row++) {
            for (int column = 0; column < map.width(); column++) {
                if (visited[row][column] || map.tileAt(column, row) != Tile.BRIDGE) continue;

                var cells = new ArrayDeque<TileMap.Cell>();
                var edge = new ArrayDeque<TileMap.Cell>();
                edge.add(new TileMap.Cell(column, row));
                visited[row][column] = true;
                int left = column, right = column, top = row, bottom = row;
                while (!edge.isEmpty()) {
                    var cell = edge.remove();
                    cells.add(cell);
                    left = Math.min(left, cell.column());
                    right = Math.max(right, cell.column());
                    top = Math.min(top, cell.row());
                    bottom = Math.max(bottom, cell.row());
                    for (int[] step : NEIGHBORS) {
                        int x = cell.column() + step[0], y = cell.row() + step[1];
                        if (map.tileAt(x, y) == Tile.BRIDGE && !visited[y][x]) {
                            visited[y][x] = true;
                            edge.add(new TileMap.Cell(x, y));
                        }
                    }
                }
                int width = right - left + 1, height = bottom - top + 1;
                var span = width >= height ? new BridgeSpan(left, width, true) : new BridgeSpan(top, height, false);
                for (var cell : cells) spans.put(cell, span);
            }
        }
        return spans;
    }

    private record BridgeSpan(int start, int length, boolean horizontal) {
        Quad quadAt(int column, int row) {
            var quad = new Quad(TileMap.TILE_SIZE, TileMap.TILE_SIZE);
            var original = quad.getFloatBuffer(Type.TexCoord);
            var uv = new float[8];
            // spread one three-section deck across the whole crossing
            int offset = (horizontal ? column : row) - start;
            for (int i = 0; i < uv.length; i += 2) {
                float x = original.get(i), y = original.get(i + 1);
                uv[i] = (offset + (horizontal ? x : 1f - y)) / length;
                uv[i + 1] = horizontal ? y : x;
            }
            quad.setBuffer(Type.TexCoord, 2, uv);
            return quad;
        }
    }

    private static int hillEdges(TileMap map, Tile tile, int column, int row) {
        // the atlas uses one bit per exposed edge, going clockwise from north
        int edges = 0;
        if (map.tileAt(column, row - 1) != tile) edges |= 1;
        if (map.tileAt(column + 1, row) != tile) edges |= 2;
        if (map.tileAt(column, row + 1) != tile) edges |= 4;
        if (map.tileAt(column - 1, row) != tile) edges |= 8;
        return edges;
    }

    private static Quad hillQuad(int edges) {
        var quad = new Quad(TileMap.TILE_SIZE, TileMap.TILE_SIZE);
        // select one tile out of the 4 by 4 atlas. texture y starts at the bottom
        float left = (edges % 4) / 4f;
        float bottom = (3 - edges / 4) / 4f;
        var original = quad.getFloatBuffer(Type.TexCoord);
        float[] region = new float[8];
        for (int i = 0; i < region.length; i += 2) {
            region[i] = left + original.get(i) / 4f;
            region[i + 1] = bottom + original.get(i + 1) / 4f;
        }
        quad.setBuffer(Type.TexCoord, 2, region);
        return quad;
    }

    private TileSprite loadSprite(AssetManager assets, Tile tile) {
        var material = new Material(assets, "Common/MatDefs/Misc/Unshaded.j3md");
        var key = new TextureKey("art/tiles/" + tile.sprite(), true);
        var sprite = assets.locateAsset(key);
        boolean hillAtlas = false;
        boolean bridgeDeck = false;
        if (sprite == null) {
            // use the built-in art until the player drops in a sprite
            String preview = switch (tile) {
                case BRIDGE -> "bridge-deck-preview.png";
                case LOW_HILL -> "low_hill-preview.png";
                case HIGH_HILL -> "high_hill-preview.png";
                default -> null;
            };
            if (preview != null) {
                key = new TextureKey("art/tiles/" + preview, true);
                sprite = assets.locateAsset(key);
                hillAtlas = tile == Tile.LOW_HILL || tile == Tile.HIGH_HILL;
                bridgeDeck = tile == Tile.BRIDGE;
            }
        }

        // a missing png still shows up as terrain in the preview
        if (sprite == null) {
            int rgb = tile.previewColor();
            material.setColor("Color", new ColorRGBA(
                    ((rgb >> 16) & 0xff) / 255f, ((rgb >> 8) & 0xff) / 255f, (rgb & 0xff) / 255f, 1f));
            return new TileSprite(material, false, false);
        }

        key.setGenerateMips(false);
        Texture texture = assets.loadTexture(key);
        // use nearest filtering to keep the pixel edges crisp
        texture.setMagFilter(Texture.MagFilter.Nearest);
        texture.setMinFilter(Texture.MinFilter.NearestNoMipMaps);

        material.setTexture("ColorMap", texture);
        material.getAdditionalRenderState().setBlendMode(BlendMode.Alpha);
        return new TileSprite(material, hillAtlas, bridgeDeck);
    }
}
