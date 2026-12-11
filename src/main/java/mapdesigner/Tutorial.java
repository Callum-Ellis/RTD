package mapdesigner;

import com.jme3.asset.AssetManager;
import com.jme3.font.BitmapFont;
import com.jme3.font.BitmapText;
import com.jme3.font.LineWrapMode;
import com.jme3.font.Rectangle;
import com.jme3.material.Material;
import com.jme3.scene.Geometry;
import com.jme3.scene.Node;

// guides the player through the goal, terrain, tower placement, and first round.
final class Tutorial extends Node {
    // each step chooses what the card says and whether the player can start the wave.
    private enum Step { GOAL, TERRAIN, PLACE, START, DONE }

    private static final float WIDTH = 428f;
    private static final float HEIGHT = 179f;
    private final Geometry surface;
    private final Node starterOutline = new Node("Tutorial starter tile");
    private final boolean hasStarterTile;
    private final MapLayout layout;
    private final BitmapText title;
    private final BitmapText instructions;
    private final UiButton skip;
    private final UiButton next;
    private final Node nextArea = new Node("Tutorial next action");
    private Step step = Step.GOAL;
    private boolean placedTower;
    private float scale = 1f;

    Tutorial(AssetManager assets, BitmapFont display, BitmapFont body, TileMap map, MapLayout layout, Node world) {
        super("Tutorial");
        this.layout = layout;
        TileMap.Cell starter = layout.starterTile;
        hasStarterTile = map.tileAt(starter.column(), starter.row()).isLowGround();
        if (hasStarterTile) {
            createStarterOutline(assets, map, starter);
            world.attachChild(starterOutline);
        }
        surface = UiTheme.panel(this, "Tutorial surface", assets, UiTheme.PAPER);
        UiTheme.place(UiTheme.panel(this, "Tutorial shadow", assets, UiTheme.DEEP), 0, -4, 15, WIDTH, HEIGHT);
        UiTheme.place(surface, 0, 0, 16, WIDTH, HEIGHT);
        title = UiTheme.label(this, display, "", UiTheme.INK);
        title.setName("Tutorial heading");
        UiTheme.text(title, 19f, 157f, 25f, 17f);
        instructions = UiTheme.label(this, body, "", UiTheme.INK);
        instructions.setName("Tutorial instructions");
        instructions.setBox(new Rectangle(0f, 0f, WIDTH - 38f, 79f));
        instructions.setLineWrapMode(LineWrapMode.Word);
        UiTheme.text(instructions, 19f, 119f, 17f, 17f);
        skip = new UiButton(this, assets, body, "Skip tutorial", UiTheme.SOFT_BLUE, UiTheme.WHITE);
        skip.layout(19f, 15f, 17f, 118f, 34f, 15f);
        attachChild(nextArea);
        next = new UiButton(nextArea, assets, body, "Next", UiTheme.GOLD, UiTheme.GOLD_HOVER);
        next.layout(WIDTH - 123f, 15f, 17f, 104f, 34f, 17f);
        show(Step.GOAL);
    }

    // draw four gold strips at the edges of the tile so the center still shows its terrain.
    private void createStarterOutline(AssetManager assets, TileMap map, TileMap.Cell starter) {
        Material gold = UiTheme.solid(assets, UiTheme.GOLD);
        float size = TileMap.TILE_SIZE;
        float edge = 1.5f;
        float x = starter.column() * size;
        float y = map.worldY(starter.row());
        UiTheme.place(UiTheme.image(starterOutline, "Top edge", gold), x, y + size - edge, 1.2f, size, edge);
        UiTheme.place(UiTheme.image(starterOutline, "Bottom edge", gold), x, y, 1.2f, size, edge);
        UiTheme.place(UiTheme.image(starterOutline, "Left edge", gold), x, y, 1.2f, edge, size);
        UiTheme.place(UiTheme.image(starterOutline, "Right edge", gold), x + size - edge, y, 1.2f, edge, size);
    }

    // the outline belongs to the map drawing group, so remove it separately.
    void removeStarterOutline() {
        starterOutline.removeFromParent();
    }

    // fit the card near the bottom of the visible map area.
    void layout(float mapWidth, float mapHeight) {
        scale = Math.min(1f, Math.min(mapWidth / 560f, mapHeight / 390f));
        setLocalScale(scale, scale, 1f);
        setLocalTranslation(mapWidth - (WIDTH + 12f) * scale, 12f * scale, 0f);
    }

    // allow the first wave only after the player places a tower or skips the lesson.
    boolean canStartRound() {
        return step == Step.START || step == Step.DONE;
    }

    boolean isDone() {
        return step == Step.DONE;
    }

    // remember early placements as well as placements made during the dedicated lesson.
    void towerPlaced() {
        placedTower = true;
        if (step == Step.PLACE) {
            show(Step.START);
        }
    }

    //steps
    private void show(Step step) {
        this.step = step;
        starterOutline.setCullHint(step == Step.PLACE ? CullHint.Inherit : CullHint.Always);
        switch (step) {
            case GOAL -> {
                title.setText(layout == MapLayout.PONDS ? "Defend the ponds" : "Defend the river crossing");
                instructions.setText("Stop the Robots on the path! Each one that escapes costs a life. "
                        + "Survive every round to win.");
            }
            case TERRAIN -> {
                title.setText("Use the terrain");
                instructions.setText(layout == MapLayout.PONDS
                        ? "Cannons in mud slow nearby robots on impact. Fire Shooters can ignite mud basins. "
                                + "Link Attack Buoys across a bridge to stun Roombas."
                        : "Hills boost range and damage. On muddy ground, cannonballs slow nearby robots "
                                + "and Fire Shooters ignite the low ground.");
            }
            case PLACE -> {
                title.setText("Place your first tower");
                instructions.setText(hasStarterTile
                        ? "Try the gold-outlined mud tile. Diagonal shots cross the path several times, "
                                + "and mud slows robots near each hit."
                        : "Drag a Cannonball tower from the shop onto a clear tile near a bend. "
                                + "Place it where its diagonal shots can cross the path.");
            }
            case START -> {
                title.setText("Start the first wave");
                instructions.setText("Click Start round or press Space. Earn gold by defeating Robots, "
                        + "then click your towers to upgrade or sell them.");
            }
            case DONE -> {
                return;
            }
        }
        nextArea.setCullHint(step == Step.GOAL || step == Step.TERRAIN ? CullHint.Inherit : CullHint.Always);
    }

    void setDragging(boolean dragging) {
        setCullHint(dragging ? CullHint.Always : CullHint.Inherit);
    }


    boolean click(float x, float y) {
        if (getLocalCullHint() == CullHint.Always) {
            return false;
        }
        float localX = localX(x);
        float localY = localY(y);
        if (skip.contains(localX, localY)) {
            show(Step.DONE);
        } else if (nextArea.getLocalCullHint() != CullHint.Always && next.contains(localX, localY)) {
            show(step == Step.GOAL ? Step.TERRAIN : placedTower ? Step.START : Step.PLACE);
        }
        return UiTheme.contains(surface, localX, localY);
    }

    // locate the cursor within the card
    void hover(float x, float y) {
        skip.hover(localX(x), localY(y));
        next.hover(localX(x), localY(y));
    }

    // undo the card movement and scale to turn a window location into a local coordinate.
    private float localX(float x) {
        return (x - getLocalTranslation().x) / scale;
    }

    private float localY(float y) {
        return (y - getLocalTranslation().y) / scale;
    }
}
