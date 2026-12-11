package mapdesigner;

import com.jme3.asset.AssetManager;
import com.jme3.material.Material;
import com.jme3.material.RenderState.BlendMode;
import com.jme3.math.ColorRGBA;
import com.jme3.scene.Geometry;
import com.jme3.scene.Mesh;
import com.jme3.scene.VertexBuffer.Type;

// draws the see-through circle(tm)
final class TowerRange extends Geometry {
    private static final int SIDES = 64;
    private static final ColorRGBA RANGE_COLOR = new ColorRGBA(0.56f, 0.88f, 1f, 1f);
    private static final ColorRGBA BLOCKED_COLOR = new ColorRGBA(1f, 0.37f, 0.34f, 1f);

    // build one circle to reuse for all radius previews.
    TowerRange(AssetManager assets) {
        super("Tower range", makeCircle());
        Material material = new Material(assets, "Common/MatDefs/Misc/Unshaded.j3md");
        material.setBoolean("VertexColor", true);
        material.getAdditionalRenderState().setBlendMode(BlendMode.Alpha);
        setMaterial(material);
        setCullHint(CullHint.Always);
    }

    // move and resize the circle, and use the warning color for a blocked placement.
    void show(float x, float y, float layer, float radius, boolean blocked) {
        getMaterial().setColor("Color", blocked ? BLOCKED_COLOR : RANGE_COLOR);
        setLocalTranslation(x, y, layer);
        setLocalScale(radius, radius, 1f);
        setCullHint(CullHint.Inherit);
    }

    // divide the circle into small triangles
    private static Mesh makeCircle() {

        int vertexCount = 1 + SIDES * 2;
        float[] positions = new float[vertexCount * 3];
        float[] colors = new float[vertexCount * 4];
        int[] triangles = new int[SIDES * 9];
        putVertex(positions, colors, 0, 0f, 0f, 0.15f);
        for (int i = 0; i < SIDES; i++) {
            double angle = 2 * Math.PI * i / SIDES;
            float x = (float) Math.cos(angle);
            float y = (float) Math.sin(angle);
            int inner = 1 + i;
            int nextInner = 1 + (i + 1) % SIDES;
            int outer = inner + SIDES;
            int nextOuter = nextInner + SIDES;
            putVertex(positions, colors, inner, x * 0.96f, y * 0.96f, 0.15f);
            putVertex(positions, colors, outer, x, y, 0.82f);

            int triangle = i * 9;
            triangles[triangle] = 0;
            triangles[triangle + 1] = inner;
            triangles[triangle + 2] = nextInner;
            triangles[triangle + 3] = inner;
            triangles[triangle + 4] = outer;
            triangles[triangle + 5] = nextOuter;
            triangles[triangle + 6] = inner;
            triangles[triangle + 7] = nextOuter;
            triangles[triangle + 8] = nextInner;
        }

        Mesh circle = new Mesh();
        circle.setBuffer(Type.Position, 3, positions);
        circle.setBuffer(Type.Color, 4, colors);
        circle.setBuffer(Type.Index, 3, triangles);
        circle.updateBound();
        circle.setStatic();
        return circle;
    }

    private static void putVertex(float[] positions, float[] colors, int index, float x, float y, float alpha) {
        positions[index * 3] = x;
        positions[index * 3 + 1] = y;
        colors[index * 4] = 1f;
        colors[index * 4 + 1] = 1f;
        colors[index * 4 + 2] = 1f;
        colors[index * 4 + 3] = alpha;
    }
}
