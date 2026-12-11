package mapdesigner;

import com.jme3.asset.AssetManager;
import com.jme3.font.BitmapFont;
import com.jme3.font.BitmapText;
import com.jme3.material.Material;
import com.jme3.math.ColorRGBA;
import com.jme3.math.Vector3f;
import com.jme3.scene.Geometry;
import com.jme3.scene.Mesh;
import com.jme3.scene.Node;
import com.jme3.scene.VertexBuffer;
import com.jme3.scene.shape.Quad;

// stores the shared color palette
final class UiTheme {
    // the color values use hexadecimal
    static final ColorRGBA INK = color(0x202B48);
    static final ColorRGBA DEEP = color(0x30416D);
    static final ColorRGBA SLATE = color(0x536197);
    static final ColorRGBA SOFT_BLUE = color(0xCCD3EB);
    static final ColorRGBA PAPER = color(0xFFF2D7);
    static final ColorRGBA WHITE = color(0xFFF9EC);
    static final ColorRGBA MUTED = color(0x505C7C);
    static final ColorRGBA GOLD = color(0xF2DA86);
    static final ColorRGBA GOLD_HOVER = color(0xFFE9A7);
    static final ColorRGBA ORANGE = color(0xF59267);
    static final ColorRGBA CORAL = color(0xFF6D61);
    static final ColorRGBA ERROR = color(0x963C36);

    private static final Mesh RECTANGLE = new Quad(1f, 1f);
    private static final Mesh ROUNDED = roundedMesh();

    private UiTheme() {
    }

    // extract the three channels and convert their range of 0 to 255 into the engine's range of 0 to 1.
    static ColorRGBA color(int rgb) {
        return new ColorRGBA((rgb >> 16 & 255) / 255f, (rgb >> 8 & 255) / 255f, (rgb & 255) / 255f, 1f);
    }

    // make a material that draws a flat color without depending on lights.
    static Material solid(AssetManager assets, ColorRGBA color) {
        Material material = new Material(assets, "Common/MatDefs/Misc/Unshaded.j3md");
        material.setColor("Color", color);
        return material;
    }

    // attach a rectangle that can show an image or a solid color.
    static Geometry image(Node parent, String name, Material material) {
        return shape(parent, name, material, RECTANGLE);
    }

    // use the shared rounded shape for a panel or button face.
    static Geometry panel(Node parent, String name, AssetManager assets, ColorRGBA color) {
        return shape(parent, name, solid(assets, color), ROUNDED);
    }

    // wrap a shape in a named object, give it a material, and attach itt
    private static Geometry shape(Node parent, String name, Material material, Mesh mesh) {
        Geometry geometry = new Geometry(name, mesh);
        geometry.setMaterial(material);
        parent.attachChild(geometry);
        return geometry;
    }

    // scale the unit shape to the requested width and height
    static void place(Geometry geometry, float x, float y, float z, float width, float height) {
        geometry.setLocalScale(width, height, 1f);
        geometry.setLocalTranslation(x, y, z);
    }

    // compare a point with the four edge s for mouse hit testing.
    static boolean contains(Geometry geometry, float x, float y) {
        Vector3f corner = geometry.getLocalTranslation();
        Vector3f size = geometry.getLocalScale();
        return x >= corner.x && x < corner.x + size.x && y >= corner.y && y < corner.y + size.y;
    }

    static BitmapText label(Node parent, BitmapFont font, String words, ColorRGBA color) {
        BitmapText label = new BitmapText(font);
        label.setText(words);
        label.setColor(color);
        parent.attachChild(label);
        return label;
    }

    // position text using its left edge and top.
    static void text(BitmapText label, float x, float top, float size, float layer) {
        label.setSize(size);
        label.setLocalTranslation(x, top, layer);
    }

    // measure the text and subtract half of its width to align its center at the requested x position.
    static void center(BitmapText label, float x, float top, float size, float layer) {
        label.setSize(size);
        label.setLocalTranslation(x - label.getLineWidth() / 2f, top, layer);
    }

    // make the corners out of short arcs. join each border point to the center so the renderer can fill the panel.
    private static Mesh roundedMesh() {
        // share this unit mesh across the UI. layout only changes the geometry's transform
        float radius = 0.14f;
        float[] cornerX = {radius, 1f - radius, 1f - radius, radius};
        float[] cornerY = {radius, radius, 1f - radius, 1f - radius};
        int pointsPerCorner = 6;
        int points = cornerX.length * pointsPerCorner;
        float[] vertices = new float[(points + 1) * 3];
        int[] indices = new int[points * 3];
        vertices[0] = 0.5f;
        vertices[1] = 0.5f;
        for (int corner = 0; corner < cornerX.length; corner++) {
            for (int step = 0; step < pointsPerCorner; step++) {
                int index = corner * pointsPerCorner + step;
                double angle = Math.PI * (1 + (corner + step / (pointsPerCorner - 1.0)) / 2);
                vertices[(index + 1) * 3] = cornerX[corner] + radius * (float) Math.cos(angle);
                vertices[(index + 1) * 3 + 1] = cornerY[corner] + radius * (float) Math.sin(angle);
                indices[index * 3 + 1] = index + 1;
                indices[index * 3 + 2] = (index + 1) % points + 1;
            }
        }
        Mesh mesh = new Mesh();
        mesh.setBuffer(VertexBuffer.Type.Position, 3, vertices);
        mesh.setBuffer(VertexBuffer.Type.Index, 3, indices);
        mesh.updateBound();
        mesh.setStatic();
        return mesh;
    }
}
