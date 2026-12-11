package mapdesigner;

import com.jme3.material.Material;
import com.jme3.math.FastMath;
import com.jme3.math.Quaternion;
import com.jme3.math.Vector3f;
import com.jme3.renderer.queue.RenderQueue;
import com.jme3.scene.Geometry;
import com.jme3.scene.Node;
import com.jme3.scene.Spatial;
import com.jme3.scene.shape.Quad;

// the uber basic four-way cannon. other tower families reuse its artwork, tier and position but have their own attacks.
class CannonballTower extends Node {
    static final float RANGE = 3f * TileMap.TILE_SIZE;
    private static final float HILL_RANGE_MULTIPLIER = 1.5f;
    private static final float BASE_VOLLEYS_PER_SECOND = 0.952f;
    static final float SPRITE_SCALE = 1.4f;
    static final float SPRITE_SIZE = TileMap.TILE_SIZE * SPRITE_SCALE;
    private static final float SPRITE_ANGLE = FastMath.QUARTER_PI;
    // a diagonal shot uses equal x and y directions. muzzle offset starts the shot at the edge of the tower.
    private static final float DIAGONAL = FastMath.sin(SPRITE_ANGLE);
    private static final float MUZZLE_OFFSET = SPRITE_SIZE / 2f;
    private final Geometry sprite;
    protected final Difficulty difficulty;
    private final Tile terrain;
    private final float range;
    private float cooldown;
    private int tier = 1;

    // draw a tower at the center of its tile and rotate its sprite to match the shot directions.
    CannonballTower(Material spriteMaterial, float x, float y, Tile terrain, Difficulty difficulty) {
        super("Cannonball tower");
        this.terrain = terrain;
        this.difficulty = difficulty;
        range = rangeOn(terrain);
        setLocalTranslation(x, y, 1.5f);
        sprite = new Geometry("Cannonball tower sprite", new Quad(SPRITE_SIZE, SPRITE_SIZE));
        sprite.setMaterial(spriteMaterial);
        sprite.setQueueBucket(RenderQueue.Bucket.Transparent);
        centerSprite(sprite, 0f, 0f, 0f, SPRITE_SIZE);
        attachChild(sprite);
    }

    static void centerSprite(Geometry sprite, float x, float y, float z, float size) {
        // when rotated about its lower-left corner, the sprite center moves straight up
        sprite.setLocalRotation(new Quaternion().fromAngleNormalAxis(SPRITE_ANGLE, Vector3f.UNIT_Z));
        sprite.setLocalTranslation(x, y - size * DIAGONAL, z);
    }

    // hill placements detect enemies farther away.
    static float rangeOn(Tile terrain) {
        return terrain.isHill() ? RANGE * HILL_RANGE_MULTIPLIER : RANGE;
    }

    // the tier starts at one and is used by the shop and the attack rules.
    int tier() {
        return tier;
    }

    // get the chosen difficulty's damage for the current tier
    double baseDamage() {
        return difficulty.damage(false, tier);
    }

    // raise the tier and swap the image. keep the same fraction of the volley cooldown remaining.
    void upgrade(Material upgradedMaterial) {
        if (tier >= 3) {
            return;
        }
        float previousInterval = volleyInterval();
        tier++;
        sprite.setMaterial(upgradedMaterial);
        cooldown *= volleyInterval() / previousInterval;
    }

    // divide one second by the rate to get how long the cannon waits between volleys.
    private float volleyInterval() {
        float volleysPerSecond = switch (tier) {
            case 3 -> 1.92f;
            case 2 -> 1.44f;
            default -> BASE_VOLLEYS_PER_SECOND;
        };
        return 1f / volleysPerSecond;
    }

    // count down before looking for a target in range. a volley shoots in all four diagonals.
    void updateFiring(float tpf, Node enemies, Node shots, Material cannonballMaterial) {
        if (cooldown > 0f) {
            cooldown -= tpf;
            if (cooldown > 0f) {
                return;
            }
        }

        if (!hasEnemyInRange(enemies)) {
            cooldown = 0f;
            return;
        }

        // line up the four shots with the rotated barrels
        fire(shots, cannonballMaterial, DIAGONAL, DIAGONAL);
        fire(shots, cannonballMaterial, -DIAGONAL, DIAGONAL);
        fire(shots, cannonballMaterial, -DIAGONAL, -DIAGONAL);
        fire(shots, cannonballMaterial, DIAGONAL, -DIAGONAL);
        float interval = volleyInterval();
        cooldown = Math.max(0f, cooldown + interval);
    }

    // compare squared distances with the squared range. this checks closeness without computing a square root each time.
    private boolean hasEnemyInRange(Node enemies) {
        Vector3f origin = getLocalTranslation();
        for (Spatial enemy : enemies.getChildren()) {
            Vector3f position = enemy.getLocalTranslation();
            float dx = position.x - origin.x;
            float dy = position.y - origin.y;
            if (dx * dx + dy * dy <= range * range) {
                return true;
            }
        }
        return false;
    }

    // create one shot at the correct barrel and let Battlefield advance it on later steps.
    private void fire(Node shots, Material cannonballMaterial, float directionX, float directionY) {
        Vector3f origin = getLocalTranslation();
        Cannonball shot = new Cannonball(cannonballMaterial, origin.x + directionX * MUZZLE_OFFSET,
                origin.y + directionY * MUZZLE_OFFSET, directionX, directionY, terrain, baseDamage(), tier);
        shots.attachChild(shot);
    }
}
