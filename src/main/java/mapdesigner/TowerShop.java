package mapdesigner;

import com.jme3.asset.AssetManager;
import com.jme3.font.BitmapFont;
import com.jme3.font.BitmapText;
import com.jme3.input.MouseInput;
import com.jme3.input.RawInputListenerAdapter;
import com.jme3.input.event.MouseButtonEvent;
import com.jme3.input.event.MouseMotionEvent;
import com.jme3.material.Material;
import com.jme3.material.RenderState.BlendMode;
import com.jme3.math.ColorRGBA;
import com.jme3.math.Vector2f;
import com.jme3.math.Vector3f;
import com.jme3.renderer.Camera;
import com.jme3.renderer.queue.RenderQueue;
import com.jme3.scene.Geometry;
import com.jme3.scene.Node;
import mapdesigner.TowerBoard.Type;

import static mapdesigner.UiTheme.center;
import static mapdesigner.UiTheme.contains;
import static mapdesigner.UiTheme.image;
import static mapdesigner.UiTheme.label;
import static mapdesigner.UiTheme.place;
import static mapdesigner.UiTheme.solid;

// draws the shop and handles buying, dragging, selecting, upgrading and selling. TowerBoard decides which purchases are valid (W servant)
final class TowerShop extends RawInputListenerAdapter {
    private static final ColorRGBA VALID_DROP = new ColorRGBA(0.37f, 0.97f, 0.61f, 0.48f);
    private static final ColorRGBA INVALID_DROP = new ColorRGBA(1f, 0.28f, 0.25f, 0.48f);

    private final TileMap map;
    private final Camera camera;
    private final TowerBoard board;
    private final Runnable onTowerPlaced;
    private final Geometry panel;
    private final Geometry divider;
    private final TowerCard cannonCard;
    private final TowerCard fireCard;
    private final TowerCard buoyCard;
    private final Geometry draggedIcon;
    private final Geometry cellHighlight;
    private final TowerRange range;
    private final BitmapText title;
    private final BitmapText shopHelp;
    private final Geometry feedbackPanel;
    private final BitmapText message;
    private final BitmapText messageDetail;
    private int displayedMoney = -1;
    private String feedback;
    private final Node terrainHint = new Node("Tower terrain hint");
    private final Geometry terrainHintBackground;
    private final BitmapText terrainHintTitle;
    private final BitmapText terrainHintEffect;
    private final BitmapText terrainHintDetail;
    private final Node towerMenu = new Node("Tower menu");
    private final Node upgradeOption = new Node("Upgrade option");
    private final Geometry upgradeButton;
    private final BitmapText upgradeName;
    private final BitmapText upgradeCost;
    private final Geometry sellButton;
    private final BitmapText sellLabel;

    private float panelX;
    private float dragIconSize;
    private float mapScale;
    private float mapScreenTop;
    private float dragX;
    private float dragY;
    private float pointerX = -1f;
    private float pointerY = -1f;
    // remember the selected placed tower separately from the type currently being dragged from the shop.
    private TileMap.Cell selectedTower;
    private boolean dragging;
    private Type draggedType;

    // create shop cards, placement previews, the little terrain popup, and the selected tower controls.
    TowerShop(TileMap map, TowerBoard board, Camera camera, AssetManager assets, BitmapFont display, BitmapFont body,
              Material towerMaterial, Node world, Node gui, Runnable onTowerPlaced) {
        this.map = map;
        this.camera = camera;
        this.board = board;
        this.onTowerPlaced = onTowerPlaced;

        Node shop = new Node("Turret Shop");
        gui.attachChild(shop);
        panel = image(shop, "Shop panel", solid(assets, UiTheme.PAPER));
        divider = image(shop, "Shop edge", solid(assets, UiTheme.SLATE));
        cannonCard = new TowerCard(shop, assets, display, body, Type.CANNONBALL, "Cannonball tower", "Cannonball", "Four diagonal shots", towerMaterial);
        fireCard = new TowerCard(shop, assets, display, body, Type.FIRE, "Fire shooter", "Fire Shooter",
                "Attacks robots with fire", board.fireMaterial());
        buoyCard = new TowerCard(shop, assets, display, body, Type.BUOY, "Attack buoy", "Attack Buoy",
                "Link two in water", board.buoyMaterial());
        title = label(shop, display, "Tower Shop", UiTheme.INK);
        shopHelp = label(shop, body, "Drag a tower onto the map.", UiTheme.MUTED);
        feedbackPanel = UiTheme.panel(shop, "Shop feedback", assets, UiTheme.SOFT_BLUE);
        message = label(shop, body, "", UiTheme.INK);
        messageDetail = label(shop, body, "", UiTheme.MUTED);
        showMessage("");
        updateMoney();

        draggedIcon = image(shop, "Dragged tower", towerMaterial);
        draggedIcon.setCullHint(Geometry.CullHint.Always);
        range = new TowerRange(assets);
        shop.attachChild(range);

        shop.attachChild(terrainHint);
        terrainHintBackground = UiTheme.panel(terrainHint, "Terrain hint background", assets, UiTheme.DEEP);
        terrainHintTitle = label(terrainHint, display, "", UiTheme.SOFT_BLUE);
        terrainHintEffect = label(terrainHint, body, "", UiTheme.WHITE);
        terrainHintDetail = label(terrainHint, body, "", UiTheme.WHITE);
        terrainHint.setCullHint(Node.CullHint.Always);

        shop.attachChild(towerMenu);
        towerMenu.attachChild(upgradeOption);
        upgradeButton = UiTheme.panel(upgradeOption, "Upgrade button", assets, UiTheme.SLATE);
        upgradeName = label(upgradeOption, display, "Upgrade to Tier 2", UiTheme.WHITE);
        upgradeCost = label(upgradeOption, body, "", UiTheme.GOLD);
        sellButton = UiTheme.panel(towerMenu, "Sell button", assets, UiTheme.DEEP);
        sellLabel = label(towerMenu, body, "", UiTheme.WHITE);
        towerMenu.setCullHint(Node.CullHint.Always);

        cellHighlight = image(world, "Placement highlight", solid(assets, VALID_DROP));
        cellHighlight.getMaterial().getAdditionalRenderState().setBlendMode(BlendMode.Alpha);
        cellHighlight.setQueueBucket(RenderQueue.Bucket.Transparent);
        cellHighlight.setCullHint(Geometry.CullHint.Always);
    }

    // reserve part of the window for the shop but cap its width on larger screens.
    static float panelWidth(float windowWidth) {
        return Math.min(264f, windowWidth * 0.32f);
    }


    static float shopScale(float width, float panelTop) {
        return Math.min(1f, Math.min(panelWidth(width) / 260f, panelTop / 520f));
    }

    // stack the cards and feedback bar. if the window resizes, refresh the drag or selection to match.
    void layout(float width, float height, float header, float mapScale) {
        float shopWidth = panelWidth(width);
        panelX = width - shopWidth;
        float panelTop = height - header;
        float scale = shopScale(width, panelTop);
        float left = panelX + 16f * scale;
        float cardWidth = shopWidth - 32f * scale;
        float cardHeight = 94f * scale;
        float cardBottom = panelTop - 171f * scale;
        float fireBottom = cardBottom - cardHeight - 10f * scale;
        float buoyBottom = fireBottom - cardHeight - 10f * scale;
        dragIconSize = Math.max(28f * CannonballTower.SPRITE_SCALE, CannonballTower.SPRITE_SIZE * mapScale);
        this.mapScale = mapScale;
        mapScreenTop = panelTop;

        place(panel, panelX, 0f, 1f, shopWidth, panelTop);
        place(divider, panelX, 0f, 2f, 2f * scale, panelTop);
        UiTheme.text(title, left, panelTop - 16f * scale, 26f * scale, 5f);
        UiTheme.text(shopHelp, left, panelTop - 48f * scale, 16f * scale, 5f);
        cannonCard.layout(left, cardBottom, cardWidth, cardHeight, scale);
        fireCard.layout(left, fireBottom, cardWidth, cardHeight, scale);
        buoyCard.layout(left, buoyBottom, cardWidth, cardHeight, scale);
        place(feedbackPanel, left, buoyBottom - 69f * scale, 3f, cardWidth, 54f * scale);
        UiTheme.text(message, left + 10f * scale, buoyBottom - 23f * scale, 16f * scale, 5f);
        UiTheme.text(messageDetail, left + 10f * scale, buoyBottom - 45f * scale, 14f * scale, 5f);
        if (dragging) {
            updateDrag(dragX, dragY);
        } else {
            showSelection();
        }
    }

    // begin a click on press. finish a tower drag on release
    @Override
    public void onMouseButtonEvent(MouseButtonEvent event) {
        if (event.getButtonIndex() != MouseInput.BUTTON_LEFT) {
            return;
        }

        if (event.isPressed() && event.getY() < mapScreenTop) {
            selectAt(event.getX(), event.getY());
        } else if (!event.isPressed() && dragging) {
            String problem = dropTower(cellAtScreen(event.getX(), event.getY()));
            cancelDrag();
            showMessage(problem);
        }
    }

    // check the selected tower's actions first, then the shop cards, then the tower on the map under the cursor.
    private void selectAt(float x, float y) {
        if (selectedTower != null) {
            if (contains(sellButton, x, y)) {
                if (board.sell(selectedTower)) {
                    selectedTower = null;
                    updateMoney();
                    showMessage("");
                    showSelection();
                }
                return;
            }
            if (upgradeOption.getLocalCullHint() != Node.CullHint.Always && contains(upgradeButton, x, y)) {
                if (board.upgrade(selectedTower)) {
                    updateMoney();
                    showSelection();
                }
                return;
            }
        }

        // a card can start a drag as long as the player can afford that tower type.
        TowerCard card = null;
        if (cannonCard.contains(x, y)) {
            card = cannonCard;
        } else if (fireCard.contains(x, y)) {
            card = fireCard;
        } else if (buoyCard.contains(x, y)) {
            card = buoyCard;
        }
        if (card != null) {
            draggedType = card.type;
            draggedIcon.setMaterial(card.icon.getMaterial());
            selectedTower = null;
            int cost = card.cost;
            dragging = board.money() >= cost;
            if (dragging) {
                showMessage("");
                towerMenu.setCullHint(Node.CullHint.Always);
                updateDrag(x, y);
            } else {
                showMessage("Need $" + cost);
                showSelection();
            }
            return;
        }

        TileMap.Cell cell = cellAtScreen(x, y);
        selectedTower = null;
        if (board.towerAt(cell) != null) {
            selectedTower = cell;
        }
        showMessage("");
        showSelection();
    }

    // give the cards hover feedback and move the placement preview if a tower is being dragged.
    @Override
    public void onMouseMotionEvent(MouseMotionEvent event) {
        pointerX = event.getX();
        pointerY = event.getY();
        cannonCard.updateStyle();
        fireCard.updateStyle();
        buoyCard.updateStyle();
        updateDrag(pointerX, pointerY);
    }

    // hide the controls if the selected tower is no longer on the board.
    void clearDestroyedSelection() {
        if (selectedTower != null && board.towerAt(selectedTower) == null) {
            showSelection();
        }
    }

    // let Main keep other controls and the tutorial from interrupting a drag.
    boolean isDragging() {
        return dragging;
    }

    // hide the temporary previews and restore the view for the current selection.
    void cancelDrag() {
        if (dragging) {
            showMessage("");
        }
        dragging = false;
        draggedIcon.setCullHint(Geometry.CullHint.Always);
        cellHighlight.setCullHint(Geometry.CullHint.Always);
        showSelection();
    }


    private void updateDrag(float x, float y) {
        if (!dragging) {
            return;
        }

        dragX = x;
        dragY = y;
        TileMap.Cell cell = cellAtScreen(x, y);
        // outside the board there is no tile to highlight, so keep the range preview centered on the pointer.
        if (cell == null) {
            cellHighlight.setCullHint(Geometry.CullHint.Always);
            float radius = draggedType == Type.BUOY ? AttackBuoy.RANGE : CannonballTower.RANGE;
            range.show(x, y, 4.5f, radius * mapScale, false);
            terrainHint.setCullHint(Node.CullHint.Always);
            showMessage("Drop on the map");
        } else {
            String problem = board.placementProblem(cell, draggedType);
            boolean blocked = !problem.isEmpty();
            showMessage(blocked ? problem : "Release to place");
            cellHighlight.getMaterial().setColor("Color", blocked ? INVALID_DROP : VALID_DROP);
            place(cellHighlight, cell.column() * TileMap.TILE_SIZE, map.worldY(cell.row()), 1f,
                    TileMap.TILE_SIZE, TileMap.TILE_SIZE);
            cellHighlight.setCullHint(Geometry.CullHint.Inherit);
            showRangeAt(cell, blocked);
            if (blocked) {
                terrainHint.setCullHint(Node.CullHint.Always);
            } else {
                showTerrainHint(cell, x, y, dragIconSize / 2f);
            }
        }
        placeTowerIcon(draggedIcon, x, y, 6f, dragIconSize);
        draggedIcon.setCullHint(Geometry.CullHint.Inherit);
    }

    // clear an empty selection or draw the range, terrain hint and menu for the tower there.
    private void showSelection() {
        if (board.towerAt(selectedTower) == null) {
            selectedTower = null;
            range.setCullHint(Geometry.CullHint.Always);
            towerMenu.setCullHint(Node.CullHint.Always);
            terrainHint.setCullHint(Node.CullHint.Always);
        } else {
            Vector3f center = showRangeAt(selectedTower, false);
            showTerrainHint(selectedTower, center.x, center.y, CannonballTower.SPRITE_SIZE * mapScale / 2f);
            showTowerMenu(board.towerAt(selectedTower), center);
        }
    }

    // work out the radius from the type, tier and terrain
    private Vector3f showRangeAt(TileMap.Cell cell, boolean blocked) {
        Vector3f worldCenter = new Vector3f(map.centerX(cell.column()), map.centerY(cell.row()), 0f);
        Vector3f center = camera.getScreenCoordinates(worldCenter);
        Tile tile = map.tileAt(cell.column(), cell.row());
        CannonballTower tower = board.towerAt(cell);
        float radius = CannonballTower.rangeOn(tile);
        if (dragging ? draggedType == Type.BUOY : tower instanceof AttackBuoy) {
            radius = AttackBuoy.RANGE;
        } else if (dragging ? draggedType == Type.FIRE : tower instanceof FireShooterTower) {
            radius = FireShooterTower.radius(tile, dragging ? 1 : tower.tier());
        }
        radius *= mapScale;
        range.show(center.x, center.y, 0f, radius, blocked);
        return center;
    }

    // make a upgrade and sell menu next to a placed tower
    private void showTowerMenu(CannonballTower tower, Vector3f center) {
        boolean canUpgrade = board.canUpgrade(tower);
        float margin = Math.min(6f, panelX * 0.1f);
        float width = Math.min(184f, panelX - margin * 2f);
        float sellHeight = Math.min(32f, mapScreenTop * 0.14f);
        float upgradeHeight = Math.min(52f, mapScreenTop * 0.25f);
        float rowGap = Math.min(4f, mapScreenTop * 0.03f);
        float height = canUpgrade ? sellHeight + rowGap + upgradeHeight : sellHeight;
        float gap = CannonballTower.SPRITE_SIZE * mapScale / 2f + 6f;
        float left = Math.max(margin, Math.min(center.x - width / 2f, panelX - width - margin));
        float bottom = center.y + gap;
        // if the popup would run into the HUD, try the space below the tower instead.
        if (bottom + height > mapScreenTop - 6f) {
            float spaceBelow = center.y - gap;
            if (terrainHint.getLocalCullHint() != Node.CullHint.Always) {
                spaceBelow = terrainHintBackground.getLocalTranslation().y - rowGap;
            }
            bottom = Math.max(6f, spaceBelow - height);
        }

        float menuCenter = left + width / 2f;
        sellLabel.setText("Sell for $" + board.sellValue(tower));
        place(sellButton, left, bottom, 7f, width, sellHeight);
        float sellTextSize = Math.min(16f, Math.min(width / 11f, sellHeight * 0.54f));
        center(sellLabel, menuCenter, bottom + sellHeight * 0.77f, sellTextSize, 8f);

        if (canUpgrade) {
            float upgradeBottom = bottom + sellHeight + rowGap;
            if (tower instanceof AttackBuoy) {
                upgradeName.setText("Tier 2: Damage arc");
            } else if (tower instanceof FireShooterTower) {
                upgradeName.setText(tower.tier() == 1 ? "Tier 2: Stronger fire" : "Tier 3: Fire surge!");
            } else {
                upgradeName.setText(tower.tier() == 1 ? "Tier 2: Splash shots" : "Tier 3: Shockwave!");
            }
            int cost = board.upgradeCost(tower);
            boolean affordable = board.money() >= cost;
            upgradeButton.getMaterial().setColor("Color", affordable ? UiTheme.SLATE : UiTheme.DEEP);
            upgradeCost.setText(affordable ? "$" + cost : "Need $" + cost);
            upgradeCost.setColor(affordable ? UiTheme.GOLD : UiTheme.SOFT_BLUE);
            place(upgradeButton, left, upgradeBottom, 7f, width, upgradeHeight);
            float textSize = Math.min(16f, Math.min(width / 11f, upgradeHeight / 3f));
            center(upgradeName, menuCenter, upgradeBottom + upgradeHeight * 0.89f, textSize, 8f);
            center(upgradeCost, menuCenter, upgradeBottom + upgradeHeight * 0.46f, textSize, 8f);
        }
        upgradeOption.setCullHint(canUpgrade ? Node.CullHint.Inherit : Node.CullHint.Always);
        towerMenu.setCullHint(Node.CullHint.Inherit);
    }


    private TileMap.Cell cellAtScreen(float x, float y) {
        if (x < 0 || x >= panelX || y < 0 || y >= mapScreenTop) {
            return null;
        }

        Vector3f point = camera.getWorldCoordinates(new Vector2f(x, y), 0f);
        return map.cellAtWorld(point.x, point.y);
    }


    private String dropTower(TileMap.Cell cell) {
        String problem = board.place(cell, draggedType);
        if (problem.isEmpty()) {
            selectedTower = cell;
            updateMoney();
            onTowerPlaced.run();
        }
        return problem;
    }

    // only redo the affordability colors and menu layout when the gold balance changes.
    void updateMoney() {
        if (displayedMoney == board.money()) {
            return;
        }
        displayedMoney = board.money();
        cannonCard.updateStyle();
        fireCard.updateStyle();
        buoyCard.updateStyle();
        if (selectedTower != null && board.towerAt(selectedTower) != null) {
            showSelection();
        }
    }

    // explain how the selected tile or buoy changes the tower's effects.
    private void showTerrainHint(TileMap.Cell cell, float x, float y, float halfSprite) {
        Tile tile = map.tileAt(cell.column(), cell.row());
        CannonballTower tower = board.towerAt(cell);
        boolean fireShooter = dragging ? draggedType == Type.FIRE : tower instanceof FireShooterTower;
        if (dragging ? draggedType == Type.BUOY : tower instanceof AttackBuoy) {
            terrainHintTitle.setText("Attack Buoy");
            boolean upgraded = !dragging && tower.tier() == 2;
            terrainHintEffect.setText(upgraded ? "4 shock damage per robot" : "4-tile links / stuns 5 per arc");
            terrainHintDetail.setText(upgraded ? "Stuns 10 / takes +50% damage" : "Stunned robots take +30% damage");
        } else if (tile.isLowGround() && fireShooter) {
            terrainHintTitle.setText("Basin fire");
            terrainHintEffect.setText("Fire spreads across low ground");
            terrainHintDetail.setText("Damages robots as they pass");
        } else if (tile.isLowGround()) {
            terrainHintTitle.setText("Mud splash");
            terrainHintEffect.setText("Slows nearby robots");
            terrainHintDetail.setText("Half speed for 1.5s");
        } else if (tile.isHill()) {
            terrainHintTitle.setText("Hill boost");
            terrainHintEffect.setText("1.5x range / " + Cannonball.HILL_DAMAGE_MULTIPLIER + "x damage");
            if (fireShooter) {
                terrainHintDetail.setText("Longer fire trail");
            } else {
                terrainHintDetail.setText("Shots accelerate");
            }
        } else {
            terrainHint.setCullHint(Node.CullHint.Always);
            return;
        }

        float textSize = Math.min(14f, Math.min(panelX / 24f, mapScreenTop / 12f));
        terrainHintTitle.setSize(textSize);
        terrainHintEffect.setSize(textSize);
        terrainHintDetail.setSize(textSize);
        float padding = textSize * 0.5f;
        float widestLine = Math.max(terrainHintTitle.getLineWidth(),
                Math.max(terrainHintEffect.getLineWidth(), terrainHintDetail.getLineWidth()));
        float width = widestLine + padding * 2f;
        float lineHeight = terrainHintTitle.getLineHeight();
        float height = lineHeight * 3f + padding * 2f;
        // shrink the hint near the map edge so it can fit under the sprite
        float roomBelow = Math.max(1f, y - halfSprite);
        float fit = Math.min(1f, Math.min(panelX / width, roomBelow / (height + padding)));
        textSize *= fit;
        padding *= fit;
        lineHeight *= fit;
        width *= fit;
        height *= fit;
        float left = Math.max(0f, Math.min(x - width / 2f, panelX - width));
        float bottom = Math.max(0f, y - halfSprite - padding - height);
        float center = left + width / 2f;
        float top = bottom + height - padding;

        place(terrainHintBackground, left, bottom, 6.25f, width, height);
        center(terrainHintTitle, center, top, textSize, 6.5f);
        center(terrainHintEffect, center, top - lineHeight, textSize, 6.5f);
        center(terrainHintDetail, center, top - lineHeight * 2f, textSize, 6.5f);
        terrainHint.setCullHint(Node.CullHint.Inherit);
    }

    // give a reason when tower placing fails
    private void showMessage(String words) {
        if (words.equals(feedback)) {
            return;
        }
        feedback = words;
        if (words.isEmpty()) {
            message.setText("Click a placed tower");
            messageDetail.setText("to upgrade or sell it.");
            message.setColor(UiTheme.INK);
        } else {
            message.setText(words);
            messageDetail.setText("");
            message.setColor(words.equals("Release to place") || words.equals("Drop on the map") ? UiTheme.INK : UiTheme.ERROR);
        }
    }


    private final class TowerCard {
        private final ColorRGBA pocketColor = UiTheme.SOFT_BLUE;
        private final Geometry edge;
        private final Geometry face;
        private final Geometry pocket;
        private final Geometry icon;
        private final BitmapText name;
        private final BitmapText description;
        private final BitmapText price;
        private final Type type;
        private final int cost;
        private ColorRGBA lastFace;
        private ColorRGBA lastPrice;

        TowerCard(Node shop, AssetManager assets, BitmapFont display, BitmapFont body, Type type,
                  String id, String title, String detail, Material material) {
            this.type = type;
            cost = board.buildCost(type);
            edge = UiTheme.panel(shop, id + " card edge", assets, UiTheme.SLATE);
            face = UiTheme.panel(shop, id + " card", assets, UiTheme.WHITE);
            pocket = UiTheme.panel(shop, id + " tray", assets, pocketColor);
            icon = image(shop, id + " icon", material);
            name = label(shop, display, title, UiTheme.INK);
            description = label(shop, body, detail, UiTheme.MUTED);
            price = label(shop, body, "$" + cost, UiTheme.SLATE);
        }

        // fit the picture and description together within one card.
        void layout(float x, float y, float width, float height, float scale) {
            place(edge, x, y - 3f * scale, 2f, width, height);
            place(face, x, y, 3f, width, height);
            place(pocket, x + 9f * scale, y + 16f * scale, 4f, 59f * scale, 62f * scale);
            placeTowerIcon(icon, x + 39f * scale, y + height / 2f, 5f, 47f * scale);
            float textX = x + 78f * scale;
            UiTheme.text(name, textX, y + 78f * scale, 19f * scale, 5f);
            UiTheme.text(description, textX, y + 54f * scale, 14f * scale, 5f);
            UiTheme.text(price, textX, y + 29f * scale, 18f * scale, 5f);
            updateStyle();
        }

        // a click anywhere on the card's face selects that tower.
        boolean contains(float x, float y) {
            return UiTheme.contains(face, x, y);
        }

        // change hover and price colors only when needed.
        void updateStyle() {
            ColorRGBA nextFace = contains(pointerX, pointerY) ? UiTheme.SOFT_BLUE : UiTheme.WHITE;
            ColorRGBA nextPrice = board.money() >= cost ? UiTheme.SLATE : UiTheme.MUTED;
            if (nextFace != lastFace) {
                face.getMaterial().setColor("Color", nextFace);
                lastFace = nextFace;
            }
            if (nextPrice != lastPrice) {
                price.setColor(nextPrice);
                lastPrice = nextPrice;
            }
        }
    }

    // reuse the same rotation as the real tower so the shop picture matches it.
    private static void placeTowerIcon(Geometry icon, float x, float y, float z, float size) {
        icon.setLocalScale(size, size, 1f);
        CannonballTower.centerSprite(icon, x, y, z, size);
    }
}
