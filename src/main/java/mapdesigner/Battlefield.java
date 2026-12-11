package mapdesigner;

import com.jme3.material.Material;
import com.jme3.scene.Node;
import com.jme3.scene.Spatial;

import java.util.ArrayList;
import java.util.function.Consumer;

// keeps track of what is on the map during play: enemies, cannonballs, lives, and robots.
final class Battlefield {

    private static final float ENEMY_SPRITE_SCALE = 1.4f;
    // the 16x16 roomba art has a visible 10x13 body
    private static final float ROOMBA_PIXEL_SIZE = TileMap.TILE_SIZE * ENEMY_SPRITE_SCALE / 16f;
    private static final EnemyUnit.Hitbox ROOMBA_HITBOX =
            new EnemyUnit.Hitbox(5f * ROOMBA_PIXEL_SIZE, 6.5f * ROOMBA_PIXEL_SIZE, -0.5f * ROOMBA_PIXEL_SIZE);

    private final TileMap map;
    private final EnemyPath path;
    private final TowerBoard towers;
    private final Material cannonballMaterial;
    private final CannonballEffects effects;
    private final Node enemies = new Node("Enemies");
    private final Node shots = new Node("Cannonballs");
    // adds child robots after all the current damage checks have finished.
    private final ArrayList<Runnable> pendingSplits = new ArrayList<>();
    private int lives;
    private RunStats stats;

    // create groups for enemies and shots so other methods can find and update them quickly.
    Battlefield(TileMap map, EnemyPath path, TowerBoard towers, Material cannonballMaterial,
                CannonballEffects effects, Node world, int startingLives) {
        this.map = map;
        this.path = path;
        this.towers = towers;
        this.cannonballMaterial = cannonballMaterial;
        this.effects = effects;
        lives = startingLives;
        world.attachChild(enemies);
        world.attachChild(shots);
    }

    // save the score tracker to use whenever an enemy is destroyed.
    void trackStats(RunStats stats) {
        this.stats = stats;
    }

    // report how many robots escaping the player can still survive.
    int lives() {
        return lives;
    }

    // the wave manager uses this to wait for the last enemy before declaring the wave finished.
    boolean hasEnemies() {
        return enemies.getQuantity() != 0;
    }

    // advance each enemy along the path. loop backward because a robot can remove itself on reaching the exit (seppuko removed)
    void moveEnemies(float seconds) {

        for (int i = enemies.getQuantity() - 1; i >= 0; i--) {
            enemies.getChild(i).getControl(EnemyPathFollower.class).controlUpdate(seconds);
        }
    }

    // clear anything that would otherwise stay moving or shooting behind the result screen. fixes lag by a lot
    void endGame() {
        enemies.detachAllChildren();
        shots.detachAllChildren();
    }

    // advance the attacks and their pictures. once the damage pass finishes, release any child robots it queued up.
    void update(float seconds) {
        effects.update(seconds);
        towers.updateFire(seconds, enemies);
        // go backwards so a shot can remove itself without skipping another shot
        for (int index = shots.getQuantity() - 1; index >= 0; index--) {
            Cannonball shot = (Cannonball) shots.getChild(index);
            shot.updateFlight(seconds, enemies, map, effects);
        }
        towers.updateFiring(seconds, enemies, shots, cannonballMaterial);
        towers.updateBuoys(seconds, enemies);
        // wait until the damage pass ends before adding new targets
        pendingSplits.forEach(Runnable::run);
        pendingSplits.clear();
    }

    EnemyPathFollower spawnEnemy(Spatial visual, float tilesPerSecond, int health) {
        return spawnEnemy(visual, tilesPerSecond, health, EnemyUnit.Hitbox.POINT, ENEMY_SPRITE_SCALE, 1, false, false, null);
    }


    EnemyPathFollower spawnRoomba(Enemy visual, float tilesPerSecond, double health, boolean fireproof) {
        return spawnEnemy(visual, tilesPerSecond, health, ROOMBA_HITBOX, ENEMY_SPRITE_SCALE, 1, fireproof, true, null);
    }

    // read the heavy enemy's speed, size and escape cost from its tier class.
    EnemyPathFollower spawnHeavy(Enemy visual, float waveSpeed, HeavyRobotTier tier, double health,
                                 Consumer<EnemyPathFollower> split) {
        return spawnLargeRobot(visual, waveSpeed * tier.speedMultiplier, health, tier.spriteScale,
                tier.livesOnEscape, split);
    }

    // scale the hitbox with the art so the whole body can be hit (no more Neo in the Matrix level dodging)
    EnemyPathFollower spawnLargeRobot(Enemy visual, float speed, double health, float scale, int livesOnEscape,
                                      Consumer<EnemyPathFollower> split) {
        float pixel = TileMap.TILE_SIZE * scale / 20f;
        EnemyUnit.Hitbox hitbox = new EnemyUnit.Hitbox(9f * pixel, 8f * pixel, 0f);
        return spawnEnemy(visual, speed, health, hitbox, scale, livesOnEscape, false, false, split);
    }

    // build an enemy from its health, picture, and movement. tell movement how many lives to subtract if it escapes.
    private EnemyPathFollower spawnEnemy(Spatial visual, float tilesPerSecond, double health,
                                         EnemyUnit.Hitbox hitbox, float scale, int livesOnEscape,
                                         boolean fireproof, boolean roomba, Consumer<EnemyPathFollower> split) {
        EnemyPathFollower movement = new EnemyPathFollower(path, tilesPerSecond,
                () -> lives = Math.max(0, lives - livesOnEscape));
        // Main advances movement itself so normal speed and 2x speed use the same gameplay steps rather than sphagetti
        movement.setEnabled(false);
        // this block runs only on defeat. pay the reward, update the score, and make children if this enemy splits.
        EnemyUnit enemy = new EnemyUnit(health, () -> {
            towers.addGold(1);
            if (stats != null) {
                stats.defeatRobot();
            }
            if (split != null) {
                pendingSplits.add(() -> split.accept(movement));
            }
        }, hitbox, fireproof, roomba);
        enemy.setLocalTranslation(0f, 0f, 2f);
        // scale the artwork around the enemy's center without moving its path
        Node artwork = new Node("Enemy artwork");
        artwork.setLocalScale(scale, scale, 1f);
        artwork.attachChild(visual);
        enemy.attachChild(artwork);
        enemy.addControl(movement);
        enemies.attachChild(enemy);
        return movement;
    }

}
