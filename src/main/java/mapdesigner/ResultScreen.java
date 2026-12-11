package mapdesigner;

import com.jme3.asset.AssetManager;
import com.jme3.font.BitmapFont;
import com.jme3.font.BitmapText;
import com.jme3.material.RenderState.BlendMode;
import com.jme3.scene.Geometry;
import com.jme3.scene.Node;

// shows win or loss details and lets the player replay, return to the menu, or retry saving a score (dang you firebase)
final class ResultScreen extends Node {
    private final Node card = new Node("Result card");
    private final UiButton restart;
    private final UiButton menu;
    private final UiButton retry;
    private final BitmapText onlineStatus;
    private final Geometry shade;
    private float scale = 1f;

    // build the final card using the round, lives, score and time from the finished run.
    ResultScreen(AssetManager assets, BitmapFont display, BitmapFont body, Difficulty difficulty,
                 boolean won, int round, int lives, RunStats stats) {
        super("Result screen");
        var shadeColor = UiTheme.DEEP.clone();
        shadeColor.a = 0.75f;
        var shadeMaterial = UiTheme.solid(assets, shadeColor);
        shadeMaterial.getAdditionalRenderState().setBlendMode(BlendMode.Alpha);
        shade = UiTheme.image(this, "Result scrim", shadeMaterial);
        attachChild(card);
        UiTheme.place(UiTheme.panel(card, "Result surface", assets, UiTheme.PAPER), 0f, 0f, 21f, 540f, 305f);
        UiTheme.center(UiTheme.label(card, display, won ? "Victory!" : "Game Over", UiTheme.INK),
                270f, 274f, 52f, 22f);
        UiTheme.center(UiTheme.label(card, body, difficulty == Difficulty.EASY ? "Easy" : "Hard", UiTheme.MUTED),
                270f, 206f, 18f, 22f);
        String details = won ? round + " rounds cleared  /  " + lives + " lives left"
                : "The robots broke through on round " + round + ".";
        UiTheme.center(UiTheme.label(card, body, details, UiTheme.INK), 270f, 175f, 23f, 22f);
        UiTheme.center(UiTheme.label(card, body, "Score " + stats.score() + "   /   Time " + RunStats.clock(stats.seconds()),
                UiTheme.SLATE), 270f, 140f, 21f, 22f);
        restart = new UiButton(card, assets, body, "Play again", UiTheme.GOLD, UiTheme.GOLD_HOVER);
        menu = new UiButton(card, assets, body, "Main menu", UiTheme.SOFT_BLUE, UiTheme.WHITE);
        restart.layout(52f, 23f, 23f, 216f, 50f, 23f);
        menu.layout(282f, 23f, 23f, 206f, 50f, 23f);
        onlineStatus = UiTheme.label(card, body, "", UiTheme.MUTED);
        retry = new UiButton(card, assets, body, "Retry", UiTheme.GOLD, UiTheme.WHITE);
        retry.layout(406f, 81f, 23f, 82f, 30f, 17f);
        retry.setVisible(false);
    }

    // show the latest save status and move the message to make room for Retry when that action is available.
    void setOnlineStatus(String message, boolean canRetry) {
        onlineStatus.setText(message);
        if (canRetry) {
            UiTheme.text(onlineStatus, 52f, 106f, 16f, 24f);
        } else {
            UiTheme.center(onlineStatus, 270f, 106f, 17f, 24f);
        }
        retry.setVisible(canRetry);
    }

    // cover the old playfield with a shade and center the results at the new window size.
    void layout(float width, float height) {
        UiTheme.place(shade, 0f, 0f, 20f, width, height);
        scale = Math.min(1f, Math.min(width / 580f, height / 345f));
        card.setLocalScale(scale, scale, 1f);
        card.setLocalTranslation((width - 540f * scale) / 2f, (height - 305f * scale) / 2f, 0f);
    }

    // recalculate button hover colors using coordinates relative to the card.
    void hover(float x, float y) {
        float localX = (x - card.getLocalTranslation().x) / scale;
        float localY = (y - card.getLocalTranslation().y) / scale;
        restart.hover(localX, localY);
        menu.hover(localX, localY);
        retry.hover(localX, localY);
    }

    // ask Main to restart the same setup, leave for the title, or try submitting the same run again.
    void click(float x, float y, Main game) {
        float localX = (x - card.getLocalTranslation().x) / scale;
        float localY = (y - card.getLocalTranslation().y) / scale;
        if (restart.contains(localX, localY)) {
            game.restartGame();
        } else if (menu.contains(localX, localY)) {
            game.showStartMenu();
        } else if (retry.contains(localX, localY)) {
            game.submitScore();
        }
    }
}
