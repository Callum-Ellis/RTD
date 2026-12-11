package mapdesigner;

import com.jme3.material.Material;
import com.jme3.scene.Node;
import com.jme3.scene.Spatial;

// a tower that lays oil and waits for it to ignite. nearby robots start the next attack when the tower is ready.
final class FireShooterTower extends CannonballTower {
    private final Tile terrain;
    private final FireShooterSystem fire;
    private FireShooterSystem.Burn burn;
    private float reloadLeft;

    // a tower placed in mud starts by preparing a basin burn.
    FireShooterTower(Material material, float x, float y, Tile terrain, Difficulty difficulty, FireShooterSystem fire) {
        super(material, x, y, terrain, difficulty);
        setName("Fire Shooter");
        this.terrain = terrain;
        this.fire = fire;
        if (terrain.isLowGround()) {
            burn = fire.layOil(this, null, terrain);
        }
    }

    // higher tiers reach farther, with an additional range bonus on hills.
    static float radius(Tile tile, int tier) {
        return (tier + 2f) * TileMap.TILE_SIZE * (tile.isHill() ? 1.5f : 1f);
    }

    // read the range for the tower's current tier and terrain.
    float fireRange() {
        return radius(terrain, tier());
    }

    // use the fire damage table for the selected difficulty.
    @Override
    double baseDamage() {
        return difficulty.damage(true, tier());
    }

    // wait for the current burn to finish and reload, then look for a new target.
    @Override
    void updateFiring(float seconds, Node enemies, Node shots, Material unused) {
        if (burn != null) {
            if (burn.active()) {
                return;
            }
            burn = null;
            reloadLeft = 2f;
            return;
        }

        reloadLeft = Math.max(0f, reloadLeft - seconds);
        if (reloadLeft > 0f) {
            return;
        }

        Spatial target = fire.findTarget(this, enemies, fireRange(), terrain.isLowGround());
        if (target != null) {
            burn = fire.layOil(this, target, terrain);
        }
    }
}
