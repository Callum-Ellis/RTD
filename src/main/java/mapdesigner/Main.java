package mapdesigner;

import com.jme3.app.SimpleApplication;
import com.jme3.font.BitmapText;
import com.jme3.input.MouseInput;
import com.jme3.input.controls.ActionListener;
import com.jme3.input.controls.MouseButtonTrigger;
import com.jme3.material.Material;
import com.jme3.math.ColorRGBA;
import com.jme3.math.Vector3f;
import com.jme3.scene.Geometry;
import com.jme3.scene.Node;
import com.jme3.scene.shape.Quad;
import com.jme3.system.AppSettings;

import java.io.IOException;
import java.io.UncheckedIOException;

public final class Main extends SimpleApplication {
    private TileMap map;
    private Node marker;
    private BitmapText tileLabel;

    public static void main(String[] args) {
        var settings = new AppSettings(true);
        settings.setTitle("Robots Tower Defense");
        settings.setResolution(1280, 800);
        settings.setResizable(true);
        settings.setAudioRenderer(null);

        var app = new Main();
        app.setSettings(settings);
        app.setShowSettings(false);
        app.setDisplayFps(false);
        app.setDisplayStatView(false);
        app.start();
    }

    @Override
    public void simpleInitApp() {
        flyCam.setEnabled(false);
        inputManager.setCursorVisible(true);
        viewPort.setBackgroundColor(new ColorRGBA(0.035f, 0.057f, 0.077f, 1f));

        try {
            map = TileMap.load("/maps/map.txt");
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
        rootNode.attachChild(new MapView(map, assetManager));

        var font = assetManager.loadFont("Interface/Fonts/LuckiestGuy.fnt");
        tileLabel = new BitmapText(font);
        tileLabel.setSize(22f);
        tileLabel.setText("Click a tile!");
        guiNode.attachChild(tileLabel);

        cam.setParallelProjection(true);
        cam.lookAtDirection(Vector3f.UNIT_Z.negate(), Vector3f.UNIT_Y);
        fitMap();

        inputManager.addMapping("Inspect tile", new MouseButtonTrigger(MouseInput.BUTTON_LEFT));
        inputManager.addListener((ActionListener) (name, pressed, tpf) -> {
            if (pressed) {
                inspectTile();
            }
        }, "Inspect tile");
    }

    @Override
    public void reshape(int width, int height) {
        super.reshape(width, height);
        if (map != null && width > 0 && height > 0) {
            fitMap();
        }
    }

    // fit the whole map with room for the inspector text at the top
    private void fitMap() {
        float width = cam.getWidth();
        float height = cam.getHeight();
        float mapWidth = map.width() * TileMap.TILE_SIZE;
        float mapHeight = map.height() * TileMap.TILE_SIZE;
        float header = 0f;
        float scale = Math.min(width / mapWidth, height / mapHeight);
        float halfWidth = width / (2f * scale);
        float halfHeight = height / (2f * scale);

        cam.setFrustum(1f, 50f, -halfWidth, halfWidth, halfHeight, -halfHeight);
        cam.setLocation(new Vector3f(mapWidth / 2f, mapHeight / 2f + header / (2f * scale), 10f));
        tileLabel.setLocalTranslation(16f, height - 12f, 0f);
    }

    private void inspectTile() {
        // turn the mouse position in the window into a point on the map
        var point = cam.getWorldCoordinates(inputManager.getCursorPosition(), 0f);
        var cell = map.cellAtWorld(point.x, point.y);
        if (cell == null) {
            return;
        }

        if (marker == null) {
            marker = makeMarker();
            rootNode.attachChild(marker);
        }
        marker.setLocalTranslation(point.x, point.y, 1f);

        // this is the same check you can use with a character or another object
        Tile underMarker = map.tileUnder(marker);
        String description = underMarker == Tile.EMPTY ? "EMPTY" : underMarker.name() + "  /  " + underMarker.sprite();
        tileLabel.setText("Column " + cell.column() + "   Row " + cell.row() + "   |   " + description);
    }

    private Node makeMarker() {
        // the marker nodes origin is in the middle of the yellow square
        var material = new Material(assetManager, "Common/MatDefs/Misc/Unshaded.j3md");
        material.setColor("Color", new ColorRGBA(1f, 0.86f, 0.38f, 1f));
        var square = new Geometry("Inspector square", new Quad(4f, 4f));
        square.setMaterial(material);
        square.setLocalTranslation(-2f, -2f, 0f);
        var anchor = new Node("Inspector marker");
        anchor.attachChild(square);
        return anchor;
    }
}
