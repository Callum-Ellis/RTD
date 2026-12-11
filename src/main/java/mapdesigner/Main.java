package mapdesigner;

import com.jme3.app.SimpleApplication;
import com.jme3.asset.TextureKey;
import com.jme3.font.BitmapFont;
import com.jme3.input.KeyInput;
import com.jme3.input.MouseInput;
import com.jme3.input.RawInputListenerAdapter;
import com.jme3.input.controls.ActionListener;
import com.jme3.input.controls.KeyTrigger;
import com.jme3.input.event.KeyInputEvent;
import com.jme3.input.event.MouseButtonEvent;
import com.jme3.input.event.MouseMotionEvent;
import com.jme3.material.Material;
import com.jme3.material.RenderState.BlendMode;
import com.jme3.math.Vector3f;
import com.jme3.scene.Node;
import com.jme3.scene.Spatial;
import com.jme3.system.AppSettings;
import com.jme3.texture.Texture;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.EnumMap;

// start here. Main opens the game, connects the other classes, and decides which screen gets input.
// jMonkeyEngine calls the methods marked with @Override at events such as startup, resizing, or each frame.
public final class Main extends SimpleApplication implements ActionListener {
    private static final int DEBUG_GOLD = 100;
    private static final int[] ROOMBA_KEYS = {
        KeyInput.KEY_1, KeyInput.KEY_2, KeyInput.KEY_3, KeyInput.KEY_4, KeyInput.KEY_5, KeyInput.KEY_9
    };
    private static final int[] HEAVY_ROBOT_KEYS = {KeyInput.KEY_6, KeyInput.KEY_7, KeyInput.KEY_8};

    // these fields belong to the current run. a field is a value the object keeps between calls to its methods.
    private TileMap map;
    private MapLayout mapLayout;
    private Difficulty difficulty;
    // an EnumMap looks up a loaded image by enemy type, so each robot of that type can share the same artwork.
    private final EnumMap<RoombaTier, Material> roombaMaterials = new EnumMap<>(RoombaTier.class);
    private final EnumMap<HeavyRobotTier, Material> heavyRobotMaterials = new EnumMap<>(HeavyRobotTier.class);
    private final EnumMap<DishwasherTier, Material> dishwasherMaterials = new EnumMap<>(DishwasherTier.class);
    private Battlefield battlefield;
    private RoundManager rounds;
    private TowerBoard towers;
    private StartMenu startMenu;
    private TowerShop towerShop;
    private GameHud hud;
    private boolean doubleSpeed;
    private ResultScreen result;
    private Tutorial tutorial;
    private RunStats stats;
    private GameAudio audio;
    private CloudLeaderboard cloud;
    private LeaderboardScreen leaderboard;
    private PauseMenu pauseMenu;
    // a Node groups things the engine draws. the interface node holds everything positioned in screen pixels.
    private final Node interfaceNode = new Node("Game interface");
    private BitmapFont font;
    private BitmapFont bodyFont;
    private boolean leftShiftDown;
    private boolean rightShiftDown;

    // Java starts here. setting up the window is separate from building the game screens inside it.
    public static void main(String[] args) {
        AppSettings settings = new AppSettings(true);
        settings.setTitle("Proximitas: RR");
        settings.setResolution(1280, 800);
        settings.setResizable(true);

        Main app = new Main();
        app.setSettings(settings);
        app.setShowSettings(false);
        app.setDisplayFps(false);
        app.setDisplayStatView(false);
        app.start();
    }

    // the engine calls this once, when the window, input, and asset loader are ready to use.
    @Override
    public void simpleInitApp() {
        flyCam.setEnabled(false);
        inputManager.setCursorVisible(true);
        viewPort.setBackgroundColor(UiTheme.INK);
        font = assetManager.loadFont("Interface/Fonts/LuckiestGuy.fnt");
        bodyFont = assetManager.loadFont("Interface/Fonts/SourceSans3.fnt");
        cloud = new CloudLeaderboard();
        if (getAudioRenderer() != null) {
            audio = new GameAudio(assetManager);
        }
        guiNode.attachChild(interfaceNode);
        showStartMenu();
        configureInput();
    }

    // replace the current screen with a fresh menu, centered using the camera's window dimensions.
    void showStartMenu() {
        clearScreen();
        startMenu = new StartMenu(assetManager, font, bodyFont);
        startMenu.layout(cam.getWidth(), cam.getHeight());
        interfaceNode.attachChild(startMenu);
    }

    // detach the old pictures and controls, then clear the references used to tell which screen is active.
    // null means there is currently no object in that field.
    private void clearScreen() {
        if (audio != null) {
            audio.reset();
        }
        rootNode.detachAllChildren();
        interfaceNode.detachAllChildren();
        startMenu = null;
        result = null;
        rounds = null;
        battlefield = null;
        towerShop = null;
        hud = null;
        doubleSpeed = false;
        tutorial = null;
        leaderboard = null;
        pauseMenu = null;
        leftShiftDown = false;
        rightShiftDown = false;
    }

    // from the title screen the leaderboard takes over. during a paused run it opens over the pause menu.
    void showLeaderboard() {
        if (pauseMenu == null) {
            clearScreen();
        } else {
            pauseMenu.setCardVisible(false);
        }
        leaderboard = new LeaderboardScreen(assetManager, font, bodyFont, this, cloud);
        if (pauseMenu != null) {
            leaderboard.setLocalTranslation(0, 0, 26);
        }
        interfaceNode.attachChild(leaderboard);
        leaderboard.layout(cam.getWidth(), cam.getHeight());
    }

    // return to the screen that opened the leaderboard and reveal the pause card if a run is waiting.
    void closeLeaderboard() {
        if (pauseMenu == null) {
            showStartMenu();
        } else {
            leaderboard.removeFromParent();
            leaderboard = null;
            pauseMenu.setCardVisible(true);
        }
    }

    // cancel any unfinished tower drag before showing the pause controls over the map.
    private void pauseGame() {
        leftShiftDown = false;
        rightShiftDown = false;
        towerShop.cancelDrag();
        if (tutorial != null) {
            tutorial.setDragging(false);
        }
        pauseMenu = new PauseMenu(assetManager, font, bodyFont);
        interfaceNode.attachChild(pauseMenu);
        pauseMenu.layout(cam.getWidth(), cam.getHeight());
    }

    // remove the pause screen. the normal frame update will resume on the next frame.
    void resumeGame() {
        pauseMenu.removeFromParent();
        pauseMenu = null;
    }

    // use the same difficulty and map for a fresh run. the introductory tutorial is skipped on restart.
    void restartGame() {
        startGame(difficulty, mapLayout, false);
    }

    // build a new run in order: load the map, load the pictures, create the gameplay systems, and attach the UI.
    void startGame(Difficulty difficulty, MapLayout layout, boolean showTutorial) {
        clearScreen();
        this.difficulty = difficulty;
        mapLayout = layout;
        stats = new RunStats();
        // the tile file tells the game what the ground is. a separate route file tells enemies where to turn.
        EnemyPath enemyPath;
        try {
            map = TileMap.load(layout.tiles);
            enemyPath = EnemyPath.load(map, layout.route, layout.laps);
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
        rootNode.attachChild(new MapView(map, assetManager));
        for (RoombaTier tier : RoombaTier.values()) {
            roombaMaterials.put(tier, loadSpriteMaterial("art/enemies/" + tier.spriteFile()));
        }
        // each heavy type gets its own picture before the run starts.
        for (HeavyRobotTier tier : HeavyRobotTier.values()) {
            heavyRobotMaterials.put(tier, loadSpriteMaterial("art/enemies/" + tier.spriteFile));
        }
        for (DishwasherTier tier : DishwasherTier.values()) {
            dishwasherMaterials.put(tier, loadSpriteMaterial("art/enemies/" + tier.spriteFile));
        }
        // a Material tells the engine how to draw a surface. these materials hold the images for the projectiles and towers.
        Material cannonballMaterial = loadSpriteMaterial("art/projectiles/cannonball_1.png");
        Material towerMaterial = loadSpriteMaterial("art/towers/Cannonball_tower_1.png");
        Material upgradedMaterial = loadSpriteMaterial("art/towers/Cannonball_tower_2.png");
        Material tierThreeCannonballMaterial = loadSpriteMaterial("art/towers/Cannonball_tower_3.png");
        towers = new TowerBoard(map, rootNode, towerMaterial, upgradedMaterial, tierThreeCannonballMaterial, difficulty);
        towers.setAudio(audio);
        towers.enableFire(assetManager, rootNode, loadSpriteMaterial("art/towers/FireShooter1.png"),
                loadSpriteMaterial("art/towers/FireShooter2.png"), loadSpriteMaterial("art/towers/FireShooter3.png"));
        towers.enableBuoys(assetManager, loadSpriteMaterial("art/towers/AttackBuoy.png"));
        CannonballEffects effects = new CannonballEffects(assetManager, rootNode);
        battlefield = new Battlefield(map, enemyPath, towers, cannonballMaterial, effects, rootNode, difficulty.startingLives);
        battlefield.trackStats(stats);
        // the round manager calls these supplied actions to spawn an enemy or award gold and score when a round ends.
        rounds = new RoundManager(difficulty, this::spawnWaveEnemy, bonus -> {
            towers.addGold(bonus);
            stats.clearRound();
        });

        // an overhead view with parallel projection keeps every tile the same size on screen.
        cam.setParallelProjection(true);
        cam.lookAtDirection(Vector3f.UNIT_Z.negate(), Vector3f.UNIT_Y);
        towerShop = new TowerShop(map, towers, cam, assetManager, font, bodyFont, towerMaterial,
                rootNode, interfaceNode, this::towerPlaced);
        hud = new GameHud(assetManager, font, bodyFont);
        interfaceNode.attachChild(hud);
        if (showTutorial) {
            tutorial = new Tutorial(assetManager, font, bodyFont, map, layout, rootNode);
            interfaceNode.attachChild(tutorial);
        }
        fitMap();
        updateHud();
    }

    // tpf is the time in seconds since the previous frame. skip the simulation when nothing is playing or the pause menu is open.
    @Override
    public void simpleUpdate(float tpf) {
        if (rounds == null || rounds.isFinished() || pauseMenu != null) {
            return;
        }
        if (audio != null) {
            audio.update(tpf);
        }
        simulateStep(tpf);
        // running a second normal step gives 2x speed while still checking collisions and movement between steps.
        if (doubleSpeed && !rounds.isFinished()) {
            simulateStep(tpf);
        }
        towerShop.clearDestroyedSelection();
        towerShop.updateMoney();
        updateHud();
        // once the run ends, clear the active enemies and shots, show the result panel, and handle the leaderboard submission.
        if (rounds.isFinished()) {
            battlefield.endGame();
            towerShop.cancelDrag();
            boolean won = rounds.phase() == RoundManager.Phase.WON;
            if (audio != null) {
                audio.playResult(won);
            }
            result = new ResultScreen(assetManager, font, bodyFont, difficulty, won,
                    rounds.round(), battlefield.lives(), stats);
            dismissTutorial();
            interfaceNode.attachChild(result);
            result.layout(cam.getWidth(), cam.getHeight());
            if (stats.isPractice()) {
                result.setOnlineStatus("Practice run. Debug controls were used.", false);
            } else if (cloud.isConfigured() && cloud.username().isEmpty()) {
                result.setOnlineStatus("Sign in from the leaderboard before your next run.", false);
            } else if (!cloud.username().isEmpty() && stats.score() > 0) {
                submitScore();
            }
        }
    }

    // one slice of gameplay updates attacks, counts wave spawns and results, then moves enemies along the route.
    private void simulateStep(float seconds) {
        if (rounds.phase() == RoundManager.Phase.ACTIVE && battlefield.lives() > 0) {
            stats.advance(seconds);
        }
        if (battlefield.lives() > 0) {
            battlefield.update(seconds);
        }
        rounds.update(seconds, battlefield.lives(), battlefield.hasEnemies());
        if (!rounds.isFinished()) {
            battlefield.moveEnemies(seconds);
        }
    }

    // the network reply can arrive later. enqueue puts the result-screen change back on the game thread.
    // only update the same result screen that sent the request.
    void submitScore() {
        ResultScreen screen = result;
        screen.setOnlineStatus("Saving score...", false);
        cloud.save(difficulty, stats).whenComplete((unused, error) -> enqueue(() -> {
            if (result == screen) {
                screen.setOnlineStatus(error == null ? "Score submitted." : CloudLeaderboard.errorMessage(error),
                        error != null && !cloud.username().isEmpty());
            }
        }));
    }

    // raw mouse and keyboard events go to the topmost active screen first. a paused game never sends its clicks to the tower shop.
    private void configureInput() {
        inputManager.addRawInputListener(new RawInputListenerAdapter() {
            @Override
            public void onKeyEvent(KeyInputEvent event) {
                if (leaderboard != null) {
                    leaderboard.key(event);
                }
            }

            @Override
            public void onMouseButtonEvent(MouseButtonEvent event) {
                boolean click = event.getButtonIndex() == MouseInput.BUTTON_LEFT && event.isPressed();
                if (leaderboard != null) {
                    if (click) {
                        leaderboard.click(event.getX(), event.getY());
                    }
                } else if (pauseMenu != null) {
                    if (click) {
                        pauseMenu.click(event.getX(), event.getY(), Main.this);
                    }
                } else if (startMenu != null || result != null) {
                    if (click && startMenu != null) {
                        startMenu.click(event.getX(), event.getY(), Main.this);
                    } else if (click) {
                        result.click(event.getX(), event.getY(), Main.this);
                    }
                } else if (click && tutorial != null && tutorial.click(event.getX(), event.getY())) {
                    if (tutorial.isDone()) {
                        dismissTutorial();
                    }
                    updateHud();
                } else if (click && !towerShop.isDragging() && hud.speedButtonContains(event.getX(), event.getY())) {
                    doubleSpeed = !doubleSpeed;
                    hud.setDoubleSpeed(doubleSpeed);
                } else if (click && hud.click(event.getX(), event.getY())) {
                    startRound();
                } else {
                    towerShop.onMouseButtonEvent(event);
                    if (tutorial != null) {
                        tutorial.setDragging(towerShop.isDragging());
                    }
                }
            }

            @Override
            public void onMouseMotionEvent(MouseMotionEvent event) {
                if (leaderboard != null) {
                    leaderboard.hover(event.getX(), event.getY());
                } else if (pauseMenu != null) {
                    pauseMenu.hover(event.getX(), event.getY());
                } else if (startMenu != null) {
                    startMenu.updateHover(event.getX(), event.getY());
                } else if (result != null) {
                    result.hover(event.getX(), event.getY());
                } else {
                    hud.hover(event.getX(), event.getY());
                    if (tutorial != null) {
                        tutorial.hover(event.getX(), event.getY());
                    }
                    towerShop.onMouseMotionEvent(event);
                }
            }
        });

        // a mapping gives a key press a name. onAction receives that name so it can respond without handling raw key numbers.
        inputManager.addMapping("Left shift", new KeyTrigger(KeyInput.KEY_LSHIFT));
        inputManager.addMapping("Right shift", new KeyTrigger(KeyInput.KEY_RSHIFT));
        // the plus above the letters shares the equals key
        inputManager.addMapping("Spawn enemy", new KeyTrigger(KeyInput.KEY_EQUALS), new KeyTrigger(KeyInput.KEY_ADD));
        // tilde shares the backtick key
        inputManager.addMapping("Add gold", new KeyTrigger(KeyInput.KEY_GRAVE));
        inputManager.addMapping("Start round", new KeyTrigger(KeyInput.KEY_SPACE));
        if (inputManager.hasMapping(INPUT_MAPPING_EXIT)) {
            inputManager.deleteMapping(INPUT_MAPPING_EXIT);
        }
        inputManager.addMapping("Pause game", new KeyTrigger(KeyInput.KEY_ESCAPE));
        inputManager.addListener(this, "Left shift", "Right shift", "Spawn enemy", "Add gold", "Start round", "Pause game");

        for (RoombaTier tier : RoombaTier.values()) {
            String action = "Spawn " + tier.name();
            inputManager.addMapping(action, new KeyTrigger(ROOMBA_KEYS[tier.ordinal()]));
            inputManager.addListener((ActionListener) (name, pressed, tpf) -> {
                if (isDebugPress(pressed)) {
                    spawnRoomba(tier);
                }
            }, action);
        }
        for (HeavyRobotTier tier : HeavyRobotTier.values()) {
            String action = "Spawn " + tier.name();
            inputManager.addMapping(action, new KeyTrigger(HEAVY_ROBOT_KEYS[tier.ordinal()]));
            inputManager.addListener((ActionListener) (name, pressed, tpf) -> {
                if (isDebugPress(pressed)) {
                    stats.markPractice();
                    spawnHeavy(tier, RoundManager.STARTING_ROOMBA_SPEED * difficulty.speedMultiplier);
                }
            }, action);
        }
    }

    // respond to named key actions. the pressed flag distinguishes a key going down from a key being released.
    @Override
    public void onAction(String name, boolean pressed, float tpf) {
        if (name.equals("Pause game") && pressed) {
            if (leaderboard != null) {
                closeLeaderboard();
            } else if (pauseMenu != null) {
                resumeGame();
            } else if (battlefield != null && !rounds.isFinished()) {
                pauseGame();
            }
            return;
        }
        if (battlefield == null || pauseMenu != null) {
            return;
        }
        if (name.equals("Left shift")) {
            leftShiftDown = pressed;
        } else if (name.equals("Right shift")) {
            rightShiftDown = pressed;
        } else if (name.equals("Start round") && pressed) {
            startRound();
        } else if (isDebugPress(pressed)) {
            if (name.equals("Spawn enemy")) {
                spawnRoomba(RoombaTier.TIER_1);
            } else if (name.equals("Add gold")) {
                stats.markPractice();
                towers.addGold(DEBUG_GOLD);
            }
        }
    }

    // require Shift and an active, unpaused run for the practice shortcuts.
    private boolean isDebugPress(boolean pressed) {
        return rounds != null && !rounds.isFinished() && pauseMenu == null
                && pressed && (leftShiftDown || rightShiftDown);
    }

    // the shop calls this after a successful purchase. it plays the sound and advances the tutorial.
    private void towerPlaced() {
        if (audio != null) {
            audio.playPlacement();
        }
        if (tutorial != null) {
            tutorial.towerPlaced();
            updateHud();
        }
    }

    // the tutorial can hold the first wave until the player has placed a tower or skipped the lesson.
    private void startRound() {
        if (tutorial == null || tutorial.canStartRound()) {
            dismissTutorial();
            rounds.startRound();
            updateHud();
        }
    }

    // the tutorial owns both a screen card and a separate outline drawn on the map, so remove both.
    private void dismissTutorial() {
        if (tutorial != null) {
            tutorial.removeStarterOutline();
            tutorial.removeFromParent();
            tutorial = null;
        }
    }

    // give the heads-up display the latest lives, gold, score and round state.
    private void updateHud() {
        hud.update(battlefield.lives(), towers.money(), stats, rounds, tutorial == null || tutorial.canStartRound());
    }

    // when the window changes size, lay out the visible screens again with the new dimensions.
    @Override
    public void reshape(int width, int height) {
        super.reshape(width, height);
        if (width <= 0 || height <= 0) {
            return;
        }
        if (leaderboard != null) {
            leaderboard.layout(width, height);
        }
        if (startMenu != null) {
            startMenu.layout(width, height);
        } else if (towerShop != null) {
            fitMap();
            if (pauseMenu != null) {
                pauseMenu.layout(width, height);
            }
            if (result != null) {
                result.layout(width, height);
            }
        }
    }

    // a key release may be missed when switching apps. reset Shift and cancel any drag to clear stale input.
    @Override
    public void loseFocus() {
        super.loseFocus();
        leftShiftDown = false;
        rightShiftDown = false;
        if (towerShop != null) {
            towerShop.cancelDrag();
            if (tutorial != null) {
                tutorial.setDragging(false);
            }
        }
    }

    // fit the whole map between the hud and the shop and leave the tiles square
    private void fitMap() {
        float width = cam.getWidth();
        float height = cam.getHeight();
        float mapWidth = map.width() * TileMap.TILE_SIZE;
        float mapHeight = map.height() * TileMap.TILE_SIZE;
        float header = GameHud.headerHeight(width, height);
        float shopWidth = TowerShop.panelWidth(width);
        // use the smaller of the width and height scales so the entire board fits without stretching.
        float scale = Math.min((width - shopWidth) / mapWidth, (height - header) / mapHeight);
        float halfWidth = width / (2f * scale);
        float halfHeight = height / (2f * scale);

        cam.setFrustum(1f, 50f, -halfWidth, halfWidth, halfHeight, -halfHeight);
        cam.setLocation(new Vector3f(mapWidth / 2f + shopWidth / (2f * scale),
                mapHeight / 2f + header / (2f * scale), 10f));
        towerShop.layout(width, height, header, scale);
        hud.layout(width, height, rounds);
        if (tutorial != null) {
            tutorial.layout(width - shopWidth, height - header);
        }
    }

    // use a fresh node or sprite with its origin in the center of the enemy
    public EnemyPathFollower spawnEnemy(Spatial visual, float tilesPerSecond) {
        return spawnEnemy(visual, tilesPerSecond, RoombaTier.TIER_1.health());
    }

    // custom and keyboard spawns mark the run as practice so it cannot submit a leaderboard score.
    public EnemyPathFollower spawnEnemy(Spatial visual, float tilesPerSecond, int health) {
        stats.markPractice();
        return battlefield.spawnEnemy(visual, tilesPerSecond, health);
    }

    public EnemyPathFollower spawnRoomba(RoombaTier tier) {
        stats.markPractice();
        return spawnRoomba(tier, RoundManager.STARTING_ROOMBA_SPEED * difficulty.speedMultiplier);
    }

    // give a standard robot its sprite, current-round health, and fire immunity if it is red.
    private EnemyPathFollower spawnRoomba(RoombaTier tier, float speed) {
        Enemy sprite = new Enemy("Robot", roombaMaterials.get(tier));
        return battlefield.spawnRoomba(sprite, speed, rounds.scaledHealth(tier), tier == RoombaTier.RED);
    }

    // choose the matching spawn method for the type supplied by the round manager.
    private EnemyPathFollower spawnWaveEnemy(EnemyTier tier, float speed) {
        return switch (tier) {
            case HeavyRobotTier heavy -> spawnHeavy(heavy, speed);
            case DishwasherTier dishwasher -> spawnDishwasher(dishwasher, speed);
            case RoombaTier robot -> spawnRoomba(robot, speed);
            default -> throw new IllegalArgumentException("Unknown enemy tier: " + tier);
        };
    }

    // a destroyed dishwasher releases its contents at the same point on the route. slight speed differences let the children spread out afterward.
    private EnemyPathFollower spawnDishwasher(DishwasherTier tier, float waveSpeed) {
        Enemy sprite = new Enemy(tier.name(), dishwasherMaterials.get(tier));
        return battlefield.spawnLargeRobot(sprite, waveSpeed * tier.speedMultiplier, rounds.scaledHealth(tier),
                tier.spriteScale, tier.livesOnEscape, parent -> {
                    for (int i = 0; i < tier.contentsCount; i++) {
                        float childSpeed = waveSpeed * (1f - i * 0.10f);
                        spawnWaveEnemy(tier.contents, childSpeed).resumeFrom(parent);
                    }
                });
    }

    // a heavy robot produces two smaller units when destroyed, with one moving a little slower than the other.
    private EnemyPathFollower spawnHeavy(HeavyRobotTier tier, float waveSpeed) {
        Enemy sprite = new Enemy(tier.name(), heavyRobotMaterials.get(tier));
        return battlefield.spawnHeavy(sprite, waveSpeed, tier, rounds.scaledHealth(tier), parent -> {
            spawnSplitRobot(tier, waveSpeed, parent);
            spawnSplitRobot(tier, waveSpeed * 0.85f, parent);
        });
    }

    // select the children for a heavy enemy and copy the parent's progress through the track and loop.
    private void spawnSplitRobot(HeavyRobotTier tier, float speed, EnemyPathFollower parent) {
        EnemyPathFollower child = switch (tier) {
            case SIEGE -> spawnRoomba(RoombaTier.TIER_5, speed);
            case REINFORCED -> spawnHeavy(HeavyRobotTier.SIEGE, speed);
            case TITAN -> spawnHeavy(HeavyRobotTier.REINFORCED, speed);
        };
        child.resumeFrom(parent);
    }

    // load an image from the game resources. nearest filtering keeps the pixel art sharp, and alpha lets transparent pixels show the scenery beneath.
    private Material loadSpriteMaterial(String assetPath) {
        TextureKey key = new TextureKey(assetPath, true);
        key.setGenerateMips(false);
        Texture texture = assetManager.loadTexture(key);
        texture.setMagFilter(Texture.MagFilter.Nearest);
        texture.setMinFilter(Texture.MinFilter.NearestNoMipMaps);

        Material material = new Material(assetManager, "Common/MatDefs/Misc/Unshaded.j3md");
        material.setTexture("ColorMap", texture);
        material.setFloat("AlphaDiscardThreshold", 0.1f);
        material.getAdditionalRenderState().setBlendMode(BlendMode.Alpha);
        return material;
    }
}
