package mapdesigner;

import com.jme3.asset.AssetManager;
import com.jme3.font.BitmapFont;
import com.jme3.font.BitmapText;
import com.jme3.scene.Geometry;
import com.jme3.scene.Node;

// the heads-up display shows lives, gold, score, time, round progress, and the two play controls.
final class GameHud extends Node {
    private final Geometry header;
    private final Geometry accent;
    private final Geometry lifeChip;
    private final Geometry goldChip;
    private final Geometry track;
    private final Geometry progress;
    private final BitmapText lifeLabel;
    private final BitmapText lifeValue;
    private final BitmapText goldLabel;
    private final BitmapText goldValue;
    private final Geometry statsChip;
    private final BitmapText scoreValue;
    private final BitmapText timeValue;
    private final BitmapText roundLabel;
    private final UiButton start;
    private final UiButton speed;
    // cache the last values shown. if something has not changed, dont redraw
    private int lives = -1;
    private int gold = -1;
    private int score = -1;
    private int seconds = -1;
    private int round = -1;
    private RoundManager.Phase phase;
    private boolean canStartRound;
    private float width;
    private float height;
    private float scale = 1f;

    // build the panel pieces, counters and buttons before placing them on screen.
    GameHud(AssetManager assets, BitmapFont display, BitmapFont body) {
        super("Game HUD");
        header = UiTheme.image(this, "HUD background", UiTheme.solid(assets, UiTheme.DEEP));
        accent = UiTheme.image(this, "HUD edge", UiTheme.solid(assets, UiTheme.SOFT_BLUE));
        lifeChip = UiTheme.panel(this, "Lives panel", assets, UiTheme.SLATE);
        goldChip = UiTheme.panel(this, "Gold panel", assets, UiTheme.SLATE);
        statsChip = UiTheme.panel(this, "Score and time panel", assets, UiTheme.SLATE);
        track = UiTheme.panel(this, "Round progress track", assets, UiTheme.SLATE);
        progress = UiTheme.panel(this, "Rounds cleared", assets, UiTheme.GOLD);
        lifeLabel = UiTheme.label(this, body, "Lives", UiTheme.SOFT_BLUE);
        lifeValue = UiTheme.label(this, display, "", UiTheme.WHITE);
        lifeValue.setName("Lives counter");
        goldLabel = UiTheme.label(this, body, "Gold", UiTheme.GOLD);
        goldValue = UiTheme.label(this, display, "", UiTheme.WHITE);
        goldValue.setName("Gold counter");
        scoreValue = UiTheme.label(this, body, "", UiTheme.GOLD);
        scoreValue.setName("Score counter");
        timeValue = UiTheme.label(this, body, "", UiTheme.SOFT_BLUE);
        timeValue.setName("Time counter");
        roundLabel = UiTheme.label(this, display, "", UiTheme.WHITE);
        roundLabel.setName("Round status");
        start = new UiButton(this, assets, body, "Start round [Space]", UiTheme.GOLD, UiTheme.GOLD_HOVER);
        speed = new UiButton(this, assets, body, "Speed 1x", UiTheme.SOFT_BLUE, UiTheme.WHITE);
    }

    // Main uses the same height to keep the map and shop below the header.
    static float headerHeight(float width, float height) {
        return 72f * scale(width, height);
    }

    // make the header smaller if the window lacks the width or height for its full design.
    private static float scale(float width, float height) {
        return Math.min(1f, Math.min(width / 865f, height / 355f));
    }

    // place the header and counters using screen pixels, then lay out the round and speed controls.
    void layout(float width, float height, RoundManager rounds) {
        this.width = width;
        this.height = height;
        scale = scale(width, height);
        float bottom = height - headerHeight(width, height);
        float left = 14f * scale;
        UiTheme.place(header, 0f, bottom, 12f, width, height - bottom);
        UiTheme.place(accent, 0f, bottom, 13f, width, 2f * scale);
        UiTheme.place(lifeChip, left, bottom + 10f * scale, 13f, 87f * scale, 53f * scale);
        UiTheme.place(goldChip, left + 97f * scale, bottom + 10f * scale, 13f, 111f * scale, 53f * scale);
        UiTheme.place(statsChip, left + 218f * scale, bottom + 10f * scale, 13f, 125f * scale, 53f * scale);
        UiTheme.text(lifeLabel, left + 12f * scale, height - 13f * scale, 15f * scale, 14f);
        UiTheme.text(goldLabel, left + 109f * scale, height - 13f * scale, 15f * scale, 14f);
        UiTheme.text(lifeValue, left + 12f * scale, height - 32f * scale, 24f * scale, 14f);
        UiTheme.text(goldValue, left + 109f * scale, height - 32f * scale, 24f * scale, 14f);
        UiTheme.text(scoreValue, left + 230f * scale, height - 14f * scale, 16f * scale, 14f);
        UiTheme.text(timeValue, left + 230f * scale, height - 37f * scale, 16f * scale, 14f);
        UiTheme.place(track, width / 2f - 79f * scale, bottom + 15f * scale, 13f, 158f * scale, 6f * scale);
        layoutRound(rounds);
        layoutSpeed();
    }

    // refresh only the values that changed and choose the round button's label and availability.
    void update(int lives, int gold, RunStats stats, RoundManager rounds, boolean canStartRound) {
        if (this.lives != lives) {
            this.lives = lives;
            lifeValue.setText(Integer.toString(lives));
            lifeValue.setColor(lives <= 20 ? UiTheme.CORAL : UiTheme.WHITE);
        }
        if (this.gold != gold) {
            this.gold = gold;
            goldValue.setText(Integer.toString(gold));
        }
        if (score != stats.score()) {
            score = stats.score();
            scoreValue.setText("Score " + score);
        }
        if (seconds != stats.seconds()) {
            seconds = stats.seconds();
            timeValue.setText("Time " + RunStats.clock(seconds));
        }
        if (round != rounds.round() || phase != rounds.phase() || this.canStartRound != canStartRound) {
            round = rounds.round();
            phase = rounds.phase();
            this.canStartRound = canStartRound;
            roundLabel.setText("Round " + round + " / " + rounds.totalRounds());
            boolean ready = phase == RoundManager.Phase.READY && canStartRound;
            // the button can ask the player to start, tell them to follow the tutorial, or show the current round status.
            String action = switch (phase) {
                case READY -> ready ? "Start round [Space]" : "Follow the tutorial";
                case ACTIVE -> "Round in progress";
                case WON -> "Campaign complete";
                case LOST -> "Game over";
            };
            start.style(action,
                    ready ? UiTheme.GOLD : UiTheme.SOFT_BLUE, UiTheme.GOLD_HOVER, ready);
            layoutRound(rounds);
        }
    }

    // draw the progress bar as the fraction of the campaign already cleared.
    private void layoutRound(RoundManager rounds) {
        UiTheme.center(roundLabel, width / 2f, height - 20f * scale, 26f * scale, 14f);
        int cleared = rounds.phase() == RoundManager.Phase.WON ? rounds.totalRounds() : rounds.round() - 1;
        progress.setCullHint(cleared == 0 ? CullHint.Always : CullHint.Inherit);
        UiTheme.place(progress, width / 2f - 79f * scale, height - 57f * scale, 14f,
                158f * scale * cleared / rounds.totalRounds(), 6f * scale);
        start.layout(width - 184f * scale, height - 56f * scale, 13f, 170f * scale, 40f * scale, 16f * scale);
    }

    // anchor the speed button near the lower right and scale it with the shop.
    private void layoutSpeed() {
        float size = TowerShop.shopScale(width, height - headerHeight(width, height));
        speed.layout(width - 128f * size, 12f * size, 13f, 112f * size, 40f * size, 18f * size);
    }

    // change the button's label and color.
    void setDoubleSpeed(boolean enabled) {
        speed.style(enabled ? "Speed 2x" : "Speed 1x",
                enabled ? UiTheme.GOLD : UiTheme.SOFT_BLUE,
                enabled ? UiTheme.GOLD_HOVER : UiTheme.WHITE, true);
        layoutSpeed();
    }

    // tell Main when a click lands inside the speed button.
    boolean speedButtonContains(float x, float y) {
        return speed.contains(x, y);
    }

    // tell Main when a click activates the enabled round button.
    boolean click(float x, float y) {
        return start.contains(x, y);
    }

    // update the colors of the two play buttons based on cursor position.
    void hover(float x, float y) {
        start.hover(x, y);
        speed.hover(x, y);
    }
}
