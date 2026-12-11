package mapdesigner;

import com.jme3.asset.AssetManager;
import com.jme3.material.Material;
import com.jme3.material.RenderState.BlendMode;
import com.jme3.math.ColorRGBA;
import com.jme3.renderer.queue.RenderQueue;
import com.jme3.scene.Geometry;
import com.jme3.scene.Mesh;
import com.jme3.scene.Node;
import com.jme3.scene.VertexBuffer.Type;
import com.jme3.scene.shape.Quad;

import java.util.ArrayList;

// draws the dust, ripples, shadows and rings made by cannonballs. the hit and damage rules live in Cannonball.
final class CannonballEffects {
    // cap the number of little effects on screen so many towers can fire at the same time.
    private static final int MAX_PARTICLES = 256;
    private static final ColorRGBA DUST = new ColorRGBA(0.92f, 0.76f, 0.53f, 0.72f);
    private static final ColorRGBA GRASS = new ColorRGBA(0.81f, 0.90f, 0.43f, 0.75f);
    private static final ColorRGBA STONE = new ColorRGBA(0.74f, 0.75f, 0.66f, 0.83f);
    private static final ColorRGBA MUD = new ColorRGBA(0.59f, 0.34f, 0.17f, 0.94f);
    private static final ColorRGBA WATER = new ColorRGBA(0.73f, 0.95f, 1f, 0.88f);
    private static final ColorRGBA WOOD = new ColorRGBA(1f, 0.77f, 0.40f, 0.85f);

    private final AssetManager assets;
    private final Node particles = new Node("Cannonball terrain effects");
    // keep finished effects for reuse instead of making a new object for each puff of dust.
    private final ArrayList<Particle> available = new ArrayList<>();
    private final float[][] burstDirections = {{1f, 0f}, {-1f, 0f}, {0f, 1f}, {0f, -1f},
            {0.7f, 0.7f}, {-0.7f, -0.7f}};
    private final Mesh fleck = new Quad(1f, 1f);
    private final Mesh ripple = makeCircle(false);
    private final Mesh shadowMesh = makeCircle(true);
    private final Material shadowMaterial;

    // make the group for effects and give all projectile shadows a shared material.
    CannonballEffects(AssetManager assets, Node world) {
        this.assets = assets;
        shadowMaterial = new Material(assets, "Common/MatDefs/Misc/Unshaded.j3md");
        shadowMaterial.setColor("Color", new ColorRGBA(0.015f, 0.025f, 0.035f, 0.42f));
        shadowMaterial.getAdditionalRenderState().setBlendMode(BlendMode.Alpha);
        shadowMaterial.getAdditionalRenderState().setDepthWrite(false);
        world.attachChild(particles);
    }

    // make a faint shape the cannonball can resize as it moves over hills.
    Geometry makeShadow() {
        Geometry shadow = new Geometry("Cannonball shadow", shadowMesh);
        shadow.setMaterial(shadowMaterial);
        shadow.setQueueBucket(RenderQueue.Bucket.Translucent);
        shadow.setLocalTranslation(0f, -2f, -1.5f);
        return shadow;
    }

    // choose a mark that looks right on each tile, such as a ripple over water or dust on a path.
    void trail(Tile tile, float x, float y, float directionX, float directionY) {
        switch (tile) {
            case WATER:
                emit("Water ripple", ripple, WATER, x, y, 0f, 0f, 3f, 18f, 0.27f);
                break;
            case DIRT:
                emit("Mud fleck", fleck, MUD, x, y, -directionX * 14f, -directionY * 14f, 3f, 1f, 0.23f);
                break;
            case BRIDGE:
                emit("Wood chip", fleck, WOOD, x, y, -directionX * 24f, -directionY * 24f, 2f, 0f, 0.14f);
                break;
            case LOW_HILL:
            case HIGH_HILL:
                emit("Hill grit", fleck, STONE, x, y, -directionX * 20f, -directionY * 20f, 3f, 1f, 0.20f);
                break;
            case GRASS:
                emit("Grass clipping", fleck, GRASS, x, y, -directionX * 15f, -directionY * 15f, 2f, 1f, 0.18f);
                break;
            case PATH:
            case SAND:
                emit("Dust puff", fleck, DUST, x, y, -directionX * 12f, -directionY * 12f, 3f, 9f, 0.23f);
                break;
            case EMPTY:
                break;
        }
    }

    // tier two shows a single ring that grows out to the splash radius.
    void splashWave(float x, float y, float radius) {
        emit("Splash ring", ripple, new ColorRGBA(1f, 0.78f, 0.49f, 0.75f),
                x, y, 0f, 0f, 4f, (radius * 2f - 4f) / 0.18f, 0.18f);
    }

    // tier three shows two rings to distinguish its stronger blast.
    void shockwave(float x, float y, float radius) {
        emit("Shockwave", ripple, new ColorRGBA(0.48f, 0.91f, 1f, 1f),
                x, y, 0f, 0f, 6f, (radius * 2f - 6f) / 0.24f, 0.24f);
        emit("Shockwave inner ring", ripple, new ColorRGBA(0.95f, 0.98f, 1f, 1f),
                x, y, 0f, 0f, 3f, (radius * 1.35f - 3f) / 0.20f, 0.20f);
    }

    // scatter several short-lived flecks around a mud impact.
    void mudSplash(float x, float y) {
        for (float[] direction : burstDirections) {
            emit("Mud splash", fleck, MUD, x, y, direction[0] * 70f, direction[1] * 70f, 4f, 0f, 0.3f);
        }
    }

    // draw a ripple or a cluster of dust where a cannonball drops onto lower ground.
    void hillLanding(Tile tile, float x, float y, float directionX, float directionY) {
        if (tile == Tile.EMPTY) {
            return;
        }
        if (tile == Tile.WATER) {
            emit("Hill landing ripple", ripple, WATER, x, y, 0f, 0f, 7f, 31f, 0.32f);
            return;
        }

        ColorRGBA color = DUST;
        if (tile.isHill()) {
            color = STONE;
        } else if (tile.isLowGround()) {
            color = MUD;
        } else if (tile == Tile.BRIDGE) {
            color = WOOD;
        }
        // kick the dust behind the ball and out to both sides of its path
        for (int side = -1; side <= 1; side++) {
            float velocityX = -directionX * 22f + directionY * side * 27f;
            float velocityY = -directionY * 22f - directionX * side * 27f;
            emit("Hill landing puff", fleck, color, x, y, velocityX, velocityY, 3.5f, 10f, 0.27f);
        }
    }

    // age the active effects and return the expired ones to the reuse list.
    void update(float seconds) {
        for (int i = particles.getQuantity() - 1; i >= 0; i--) {
            Particle particle = (Particle) particles.getChild(i);
            if (particle.advance(seconds)) {
                particle.removeFromParent();
                available.add(particle);
            }
        }
    }

    // take an old effect if one is available, set its new motion, and add it to the group that gets drawn.
    private void emit(String name, Mesh mesh, ColorRGBA color, float x, float y, float velocityX,
                      float velocityY, float size, float growth, float lifetime) {
        if (particles.getQuantity() >= MAX_PARTICLES) {
            return;
        }

        Particle particle;
        if (available.isEmpty()) {
            particle = new Particle(assets);
        } else {
            particle = available.remove(available.size() - 1);
        }
        particle.reset(name, mesh, color, x, y, velocityX, velocityY, size, growth, lifetime);
        particles.attachChild(particle);
    }

    // a mesh is a set of points and connections. arrange points in a circle for the ripples and filled shadows.
    private static Mesh makeCircle(boolean filled) {
        int sides = 16;
        int firstEdgeVertex = filled ? 1 : 0;
        int edgeVertices = filled ? sides + 1 : sides;
        float[] vertices = new float[(firstEdgeVertex + edgeVertices) * 3];
        for (int i = 0; i < edgeVertices; i++) {
            double angle = 2 * Math.PI * i / sides;
            int index = (firstEdgeVertex + i) * 3;
            vertices[index] = (float) Math.cos(angle) / 2f;
            vertices[index + 1] = (float) Math.sin(angle) / 2f;
        }
        Mesh circle = new Mesh();
        circle.setMode(filled ? Mesh.Mode.TriangleFan : Mesh.Mode.LineLoop);
        circle.setBuffer(Type.Position, 3, vertices);
        circle.updateBound();
        circle.setStatic();
        return circle;
    }

    // one particle knows how fast to move, grow and fade before it disappears.
    private static final class Particle extends Geometry {
        private final ColorRGBA color = new ColorRGBA();
        private float alpha;
        private float lifetime;
        private float age;
        private float velocityX;
        private float velocityY;
        private float size;
        private float growth;

        Particle(AssetManager assets) {
            Material material = new Material(assets, "Common/MatDefs/Misc/Unshaded.j3md");
            material.getAdditionalRenderState().setBlendMode(BlendMode.Alpha);
            material.getAdditionalRenderState().setDepthWrite(false);
            setMaterial(material);
            // draw the trail after the terrain so its fading pixels stay visible
            setQueueBucket(RenderQueue.Bucket.Translucent);
        }

        // prepare a reused particle as if it had just been created.
        void reset(String name, Mesh mesh, ColorRGBA tint, float x, float y, float velocityX,
                   float velocityY, float size, float growth, float lifetime) {
            setName(name);
            setMesh(mesh);
            setLocalTranslation(x, y, 1.25f);
            setLocalScale(size, size, 1f);
            color.set(tint);
            getMaterial().setColor("Color", color);
            alpha = color.a;
            age = 0f;
            this.lifetime = lifetime;
            this.velocityX = velocityX;
            this.velocityY = velocityY;
            this.size = size;
            this.growth = growth;
        }

        // move and fade this effect. return true when it is ready to be removed.
        boolean advance(float seconds) {
            age += seconds;
            if (age >= lifetime) {
                return true;
            }
            move(velocityX * seconds, velocityY * seconds, 0f);
            float grownSize = size + age * growth;
            setLocalScale(grownSize, grownSize, 1f);
            color.a = alpha * (1f - age / lifetime);
            getMaterial().setColor("Color", color);
            return false;
        }
    }
}
