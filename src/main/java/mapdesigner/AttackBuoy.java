package mapdesigner;

import com.jme3.material.Material;
import com.jme3.scene.Node;

// a water tower that only attacks through an electric link/line. it reuses the regular tower's upgrade path.
final class AttackBuoy extends CannonballTower {
    // two attack buoys (buoyi?) can link when their centers are at most four tiles apart.
    static final float RANGE = 4f * TileMap.TILE_SIZE;
    static final int BASE_STUN_LIMIT = 5;
    static final int UPGRADED_STUN_LIMIT = 10;

    AttackBuoy(Material material, float x, float y, Difficulty difficulty) {
        super(material, x, y, Tile.WATER, difficulty);
        setName("Attack Buoy");
    }

    // tier one can stun five at a time. tier two can stun ten per connected pair (maybe overpowered)
    int stunLimit() {
        return tier() == 2 ? UPGRADED_STUN_LIMIT : BASE_STUN_LIMIT;
    }

    @Override
    void updateFiring(float seconds, Node enemies, Node shots, Material cannonballMaterial) {
        // BuoyLink(TM) handles the attack only once per connected pair.
    }
}
