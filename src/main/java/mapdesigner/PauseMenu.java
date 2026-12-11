package mapdesigner;

import com.jme3.asset.AssetManager;
import com.jme3.font.BitmapFont;
import com.jme3.material.RenderState.BlendMode;
import com.jme3.scene.Geometry;
import com.jme3.scene.Node;

final class PauseMenu extends Node {
    private static final float WIDTH = 430f;
    private static final float HEIGHT = 370f;

    private final Node card = new Node("Pause card");
    private final Geometry shade;
    private final UiButton resume;
    private final UiButton restart;
    private final UiButton leaderboard;
    private final UiButton home;
    private float scale = 1f;

    // sets up the shade and place the four buttons inside the card.
    PauseMenu(AssetManager assets, BitmapFont display, BitmapFont body) {
        super("Pause menu");
        var shadeColor = UiTheme.DEEP.clone();
        shadeColor.a = 0.75f;
        var shadeMaterial = UiTheme.solid(assets, shadeColor);
        shadeMaterial.getAdditionalRenderState().setBlendMode(BlendMode.Alpha);
        shade = UiTheme.image(this, "Pause scrim", shadeMaterial);

        attachChild(card);
        UiTheme.place(UiTheme.panel(card, "Pause surface", assets, UiTheme.PAPER), 0, 0, 21, WIDTH, HEIGHT);
        UiTheme.center(UiTheme.label(card, display, "Paused", UiTheme.INK), WIDTH / 2, 330, 50, 22);
        UiTheme.center(UiTheme.label(card, body, "Press Esc to resume", UiTheme.MUTED), WIDTH / 2, 267, 17, 22);

        resume = new UiButton(card, assets, body, "Resume", UiTheme.GOLD, UiTheme.GOLD_HOVER);
        restart = new UiButton(card, assets, body, "Restart", UiTheme.SOFT_BLUE, UiTheme.WHITE);
        leaderboard = new UiButton(card, assets, body, "Leaderboard", UiTheme.SOFT_BLUE, UiTheme.WHITE);
        home = new UiButton(card, assets, body, "Home screen", UiTheme.SOFT_BLUE, UiTheme.WHITE);
        resume.layout(64, 190, 23, 302, 46, 23);
        restart.layout(64, 138, 23, 302, 43, 21);
        leaderboard.layout(64, 86, 23, 302, 43, 21);
        home.layout(64, 34, 23, 302, 43, 21);
    }

    // stretch the shade to the window edges and fit the card in the center.
    void layout(float width, float height) {
        UiTheme.place(shade, 0, 0, 20, width, height);
        scale = Math.min(1f, Math.min(width / (WIDTH + 36), height / (HEIGHT + 36)));
        card.setLocalScale(scale, scale, 1);
        card.setLocalTranslation((width - WIDTH * scale) / 2, (height - HEIGHT * scale) / 2, 0);
    }

    // hide the card behind the leaderboard without removing the shade.
    void setCardVisible(boolean visible) {
        card.setCullHint(visible ? CullHint.Inherit : CullHint.Always);
    }

    // translate the cursor into the card's local coordinates before checking the buttons.
    void hover(float x, float y) {
        float localX = (x - card.getLocalTranslation().x) / scale;
        float localY = (y - card.getLocalTranslation().y) / scale;
        resume.hover(localX, localY);
        restart.hover(localX, localY);
        leaderboard.hover(localX, localY);
        home.hover(localX, localY);
    }

    // dispatch the selected action to Main, which owns the run and screen changes.
    void click(float x, float y, Main game) {
        float localX = (x - card.getLocalTranslation().x) / scale;
        float localY = (y - card.getLocalTranslation().y) / scale;
        if (resume.contains(localX, localY)) {
            game.resumeGame();
        } else if (restart.contains(localX, localY)) {
            game.restartGame();
        } else if (leaderboard.contains(localX, localY)) {
            game.showLeaderboard();
        } else if (home.contains(localX, localY)) {
            game.showStartMenu();
        }
    }
}
