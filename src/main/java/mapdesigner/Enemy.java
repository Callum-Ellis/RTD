package mapdesigner;

import com.jme3.material.Material;
import com.jme3.renderer.queue.RenderQueue;
import com.jme3.scene.Geometry;
import com.jme3.scene.shape.Quad;

// the visible picture for one robot. EnemyUnit handles the health, and EnemyPathFollower handles the movement.
public class Enemy extends Geometry {
    // make a tile-sized square for the image and use the transparent drawing layer for its clear pixels.
    public Enemy(String name, Material spriteMaterial) {
        super(name, new Quad(TileMap.TILE_SIZE, TileMap.TILE_SIZE));
        setMaterial(spriteMaterial);
        setQueueBucket(RenderQueue.Bucket.Transparent);

        // line up the middle of the sprite with the path followers position
        float halfTile = TileMap.TILE_SIZE / 2f;
        setLocalTranslation(-halfTile, -halfTile, 0f);
    }
}
