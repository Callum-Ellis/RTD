package mapdesigner;

import com.jme3.asset.AssetManager;
import com.jme3.font.BitmapFont;
import com.jme3.font.BitmapText;
import com.jme3.math.ColorRGBA;
import com.jme3.scene.Geometry;
import com.jme3.scene.Node;

// a reusable button each screen decides what clicking it does.
final class UiButton {
    private final Geometry face;
    private final Geometry shadow;
    private final BitmapText label;
    private ColorRGBA color;
    private ColorRGBA hoverColor;
    private boolean enabled = true;
    private boolean hovered;

    // attach the three pieces to the screen
    UiButton(Node parent, AssetManager assets, BitmapFont font, String title, ColorRGBA color, ColorRGBA hoverColor) {
        shadow = UiTheme.panel(parent, title + " shadow", assets, UiTheme.INK);
        face = UiTheme.panel(parent, title + " button", assets, color);
        label = UiTheme.label(parent, font, title, UiTheme.INK);
        this.color = color;
        this.hoverColor = hoverColor;
    }

    // reuse the same shape when the label or colors change
    void style(String title, ColorRGBA color, ColorRGBA hoverColor, boolean enabled) {
        label.setText(title);
        face.setName(title + " button");
        this.color = color;
        this.hoverColor = hoverColor;
        this.enabled = enabled;
        updateColor();
    }

    // draw the shadow first, the face in front of it, and the text above the face.
    void layout(float x, float y, float z, float width, float height, float fontSize) {
        UiTheme.place(shadow, x, y - height * 0.08f, z, width, height);
        UiTheme.place(face, x, y, z + 1f, width, height);
        UiTheme.center(label, x + width / 2f, y + height * 0.5f + fontSize * 0.57f, fontSize, z + 2f);
    }

    // only a visible, enabled button should respond to a click inside its bounds.
    boolean contains(float x, float y) {
        return enabled && face.getLocalCullHint() != Geometry.CullHint.Always && UiTheme.contains(face, x, y);
    }

    // hide or reveal all three pieces at once.
    void setVisible(boolean visible) {
        var cull = visible ? Geometry.CullHint.Inherit : Geometry.CullHint.Always;
        shadow.setCullHint(cull);
        face.setCullHint(cull);
        label.setCullHint(cull);
    }

    // only recolor the button when the pointer crosses its edge.
    void hover(float x, float y) {
        boolean next = UiTheme.contains(face, x, y);
        if (hovered != next) {
            hovered = next;
            updateColor();
        }
    }

    // use the highlight color while the enabled button is under the cursor.
    private void updateColor() {
        face.getMaterial().setColor("Color", enabled && hovered ? hoverColor : color);
    }
}
