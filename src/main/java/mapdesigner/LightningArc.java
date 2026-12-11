package mapdesigner;

import com.jme3.asset.AssetManager;
import com.jme3.material.Material;
import com.jme3.material.RenderState.BlendMode;
import com.jme3.material.RenderState.FaceCullMode;
import com.jme3.math.ColorRGBA;
import com.jme3.math.Vector3f;
import com.jme3.renderer.queue.RenderQueue;
import com.jme3.scene.Geometry;
import com.jme3.scene.Mesh;
import com.jme3.scene.VertexBuffer.Type;
import com.jme3.util.BufferUtils;

import java.nio.FloatBuffer;
import java.util.concurrent.ThreadLocalRandom;

// draws the moving glow, branches and bright center of the buoy's lightning. BuoyLink handles what it hits (W BuoyLink in the chat).
final class LightningArc extends Geometry {
    private static final int MAIN_SEGMENTS = 6;
    private static final int BRANCHES = 2;
    private static final int STRIPS = MAIN_SEGMENTS * 3 + BRANCHES * 4;
    private static final float FLICKER_INTERVAL = 1f / 24f;
    private static final float HEIGHT = 2.6f;
    private static final ColorRGBA HALO = new ColorRGBA(0.18f, 0.67f, 1f, 0.25f);
    private static final ColorRGBA BLUE = new ColorRGBA(0.32f, 0.83f, 1f, 0.85f);
    private static final ColorRGBA WHITE = new ColorRGBA(0.89f, 0.99f, 1f, 1f);
    private static final ColorRGBA CLEAR = new ColorRGBA(0.32f, 0.83f, 1f, 0f);

    // the endpoints stay attached to the buoys. the middle points shift to make the light flicker.
    private final Vector3f[] points = new Vector3f[MAIN_SEGMENTS + 1];
    private final Vector3f forward;
    private final Vector3f across;
    private final Vector3f elbow = new Vector3f();
    private final Vector3f tip = new Vector3f();
    private final FloatBuffer positions = BufferUtils.createFloatBuffer(STRIPS * 4 * 3);
    private final FloatBuffer colors = BufferUtils.createFloatBuffer(STRIPS * 4 * 4);
    private float untilFlicker;

    // prepare one mesh for the bolt. vertex positions say where to draw it and color values say how bright each point is.
    LightningArc(Vector3f start, Vector3f end, Material material) {
        super("Lightning", new Mesh());
        points[0] = start.clone();
        points[MAIN_SEGMENTS] = end.clone();
        for (int i = 1; i < MAIN_SEGMENTS; i++) {
            points[i] = new Vector3f();
        }
        forward = end.subtract(start).normalizeLocal();
        across = new Vector3f(-forward.y, forward.x, 0f);

        // the indices tell jmonkey which four corners make up each strip, drawn as two triangles.
        int[] indices = new int[STRIPS * 6];
        for (int i = 0; i < STRIPS; i++) {
            int vertex = i * 4;
            int index = i * 6;
            indices[index] = vertex;
            indices[index + 1] = vertex + 1;
            indices[index + 2] = vertex + 2;
            indices[index + 3] = vertex + 2;
            indices[index + 4] = vertex + 1;
            indices[index + 5] = vertex + 3;
        }
        getMesh().setBuffer(Type.Position, 3, positions);
        getMesh().setBuffer(Type.Color, 4, colors);
        getMesh().setBuffer(Type.Index, 3, indices);
        getMesh().setDynamic();
        setMaterial(material);
        setQueueBucket(RenderQueue.Bucket.Translucent);
        flicker(0f);
    }

    // let the color and transparency vary across the mesh so the bolt can glow and fade at its edges.
    static Material createMaterial(AssetManager assets) {
        Material material = new Material(assets, "Common/MatDefs/Misc/Unshaded.j3md");
        material.setBoolean("VertexColor", true);
        material.getAdditionalRenderState().setBlendMode(BlendMode.Alpha);
        material.getAdditionalRenderState().setDepthWrite(false);
        material.getAdditionalRenderState().setFaceCullMode(FaceCullMode.Off);
        return material;
    }

    // update the zigzag at a limited rate, keeping the animation from rebuilding geometry every frame.
    void flicker(float seconds) {
        untilFlicker -= seconds;
        if (untilFlicker > 0f) {
            return;
        }
        untilFlicker = FLICKER_INTERVAL;
        var random = ThreadLocalRandom.current();
        // reuse the existing arrays and write the new positions and colors into them.
        positions.clear();
        colors.clear();

        for (int i = 1; i < MAIN_SEGMENTS; i++) {
            float along = (i + random.nextFloat(-0.23f, 0.23f)) / MAIN_SEGMENTS;
            float offset = random.nextFloat(1.1f, 3.4f) * (i % 2 == 0 ? 1f : -1f);
            points[i].interpolateLocal(points[0], points[MAIN_SEGMENTS], along);
            points[i].addLocal(across.x * offset, across.y * offset, 0f);
        }

        for (int i = 0; i < MAIN_SEGMENTS; i++) {
            strip(points[i], points[i + 1], 2.8f, HALO, HALO);
        }

        // draw small forks off the main line and fade their tips out.
        for (int i = 0; i < BRANCHES; i++) {
            Vector3f start = points[2 + i * 2];
            float side = i == 0 ? -1f : 1f;
            elbow.set(start).addLocal(forward.x * 3f + across.x * 5f * side,
                    forward.y * 3f + across.y * 5f * side, 0f);
            float reach = random.nextFloat(7f, 11f) * side;
            tip.set(start).addLocal(forward.x * 8f + across.x * reach,
                    forward.y * 8f + across.y * reach, 0f);
            strip(start, elbow, 1.6f, HALO, HALO);
            strip(elbow, tip, 1.4f, HALO, CLEAR);
            strip(start, elbow, 0.55f, WHITE, BLUE);
            strip(elbow, tip, 0.4f, BLUE, CLEAR);
        }

        for (int i = 0; i < MAIN_SEGMENTS; i++) {
            strip(points[i], points[i + 1], 1.15f, BLUE, BLUE);
            strip(points[i], points[i + 1], 0.52f, WHITE, WHITE);
        }
        // make the newly written values available to the renderer and tell it that the mesh changed.
        positions.flip();
        colors.flip();
        getMesh().getBuffer(Type.Position).setUpdateNeeded();
        getMesh().getBuffer(Type.Color).setUpdateNeeded();
        getMesh().updateBound();
    }

    // find the two sides of a line segment and draw a thin rectangle between them.
    private void strip(Vector3f start, Vector3f end, float halfWidth, ColorRGBA from, ColorRGBA to) {
        float dx = end.x - start.x;
        float dy = end.y - start.y;
        float scale = halfWidth / (float) Math.sqrt(dx * dx + dy * dy);
        float x = -dy * scale;
        float y = dx * scale;
        vertex(start.x + x, start.y + y, from);
        vertex(start.x - x, start.y - y, from);
        vertex(end.x + x, end.y + y, to);
        vertex(end.x - x, end.y - y, to);
    }

    // append one position and its matching color to the two arrays.
    private void vertex(float x, float y, ColorRGBA color) {
        positions.put(x).put(y).put(HEIGHT);
        colors.put(color.r).put(color.g).put(color.b).put(color.a);
    }
}
