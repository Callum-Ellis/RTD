package mapdesigner;

import com.jme3.asset.AssetManager;
import com.jme3.font.BitmapFont;
import com.jme3.font.BitmapText;
import com.jme3.input.KeyInput;
import com.jme3.input.event.KeyInputEvent;
import com.jme3.math.ColorRGBA;
import com.jme3.scene.Geometry;
import com.jme3.scene.Node;

// the leaderboard panel shows either the sign-in form or the scores for the selected difficulty.
final class LeaderboardScreen extends Node {
    private static final float WIDTH = 600f;
    private static final float HEIGHT = 454f;
    private static final ColorRGBA HOVER = UiTheme.GOLD_HOVER;

    private final Main game;
    private final CloudLeaderboard cloud;
    private final UiButton back;
    private final UiButton signIn;
    private final UiButton register;
    private final UiButton easy;
    private final UiButton hard;
    private final UiButton signOut;
    private final Geometry usernameBox;
    private final Geometry passwordBox;
    private final BitmapText usernameText;
    private final BitmapText passwordText;
    private final BitmapText status;
    private final BitmapText names;
    private final BitmapText scores;
    private final BitmapText times;
    // keep the form controls together so the game can hide them all when the rankings are shown.
    private final Node form = new Node("Login form");
    private final Node rankings = new Node("Rankings");
    private final StringBuilder username = new StringBuilder();
    private final StringBuilder password = new StringBuilder();

    private boolean passwordSelected;
    private boolean busy;
    private float scale = 1f;

    // create the controls once and let showView decide which ones to display.
    LeaderboardScreen(AssetManager assets, BitmapFont display, BitmapFont body, Main game, CloudLeaderboard cloud) {
        super("Leaderboard screen");
        this.game = game;
        this.cloud = cloud;
        UiTheme.place(UiTheme.panel(this, "Leaderboard panel", assets, UiTheme.PAPER), 0, 0, 1, WIDTH, HEIGHT);
        UiTheme.text(UiTheme.label(this, display, "Leaderboard", UiTheme.INK), 30, 425, 44, 3);
        status = UiTheme.label(this, body, "", UiTheme.MUTED);
        status.setName("Leaderboard status");
        UiTheme.text(status, 30, 83, 17, 3);
        back = button(this, assets, body, "Back", UiTheme.SOFT_BLUE, 30, 23, 95);
        attachChild(form);
        attachChild(rankings);

        UiTheme.text(UiTheme.label(form, body, "Sign in with a game username. No email needed.", UiTheme.MUTED),
                30, 364, 20, 3);
        UiTheme.text(UiTheme.label(form, body, "Username", UiTheme.INK), 30, 317, 19, 3);
        UiTheme.text(UiTheme.label(form, body, "Password", UiTheme.INK), 30, 231, 19, 3);
        usernameBox = UiTheme.panel(form, "Username field", assets, UiTheme.WHITE);
        passwordBox = UiTheme.panel(form, "Password field", assets, UiTheme.WHITE);
        UiTheme.place(usernameBox, 30, 252, 2, 540, 43);
        UiTheme.place(passwordBox, 30, 166, 2, 540, 43);
        usernameText = UiTheme.label(form, body, "", UiTheme.INK);
        passwordText = UiTheme.label(form, body, "", UiTheme.INK);
        usernameText.setName("Account username");
        passwordText.setName("Masked password");
        UiTheme.text(usernameText, 43, 283, 21, 3);
        UiTheme.text(passwordText, 43, 197, 17, 3);
        signIn = button(form, assets, body, "Sign in", UiTheme.GOLD, 30, 104, 128);
        register = button(form, assets, body, "Create account", UiTheme.SOFT_BLUE, 170, 104, 155);

        easy = button(rankings, assets, body, "Easy", UiTheme.SOFT_BLUE, 30, 311, 103);
        hard = button(rankings, assets, body, "Hard", UiTheme.SOFT_BLUE, 143, 311, 103);
        signOut = button(rankings, assets, body, "Sign out", UiTheme.SOFT_BLUE, 452, 23, 118);
        UiTheme.text(UiTheme.label(rankings, body, "Player", UiTheme.MUTED), 30, 294, 17, 3);
        UiTheme.text(UiTheme.label(rankings, body, "Score", UiTheme.MUTED), 340, 294, 17, 3);
        UiTheme.text(UiTheme.label(rankings, body, "Time", UiTheme.MUTED), 484, 294, 17, 3);
        names = UiTheme.label(rankings, body, "", UiTheme.INK);
        scores = UiTheme.label(rankings, body, "", UiTheme.INK);
        times = UiTheme.label(rankings, body, "", UiTheme.INK);
        UiTheme.text(names, 30, 267, 19, 3);
        UiTheme.text(scores, 340, 267, 19, 3);
        UiTheme.text(times, 484, 267, 19, 3);

        showView();
        updateFields();
        if (rankingsVisible()) {
            load(Difficulty.EASY);
        }
    }

    // make and place one of the panel's standard buttons.
    private UiButton button(Node parent, AssetManager assets, BitmapFont font, String title,
                            ColorRGBA color, float x, float y, float width) {
        UiButton button = new UiButton(parent, assets, font, title, color, HOVER);
        button.layout(x, y, 4, width, 38, 18);
        return button;
    }

    // choose what to draw based on the online configuration and whether the player has signed in.
    private void showView() {
        boolean signedIn = !cloud.username().isEmpty();
        form.setCullHint(cloud.isConfigured() && !signedIn ? CullHint.Inherit : CullHint.Always);
        rankings.setCullHint(cloud.isConfigured() && signedIn ? CullHint.Inherit : CullHint.Always);
        status.setText(cloud.isConfigured() ? "" : "Online setup is required. You can play as a guest.");
    }

    // center the panel and shrink it
    void layout(float width, float height) {
        scale = Math.min(1f, Math.min(width / (WIDTH + 36), height / (HEIGHT + 36)));
        setLocalScale(scale, scale, 1);
        setLocalTranslation((width - WIDTH * scale) / 2, (height - HEIGHT * scale) / 2, getLocalTranslation().z);
    }

    // convert a screen click into panel coordinates. allow Back even if an request is still going.
    void click(float x, float y) {
        float localX = (x - getLocalTranslation().x) / scale;
        float localY = (y - getLocalTranslation().y) / scale;
        if (back.contains(localX, localY)) {
            game.closeLeaderboard();
        } else if (busy) {
            return;
        } else if (rankingsVisible()) {
            if (easy.contains(localX, localY)) {
                load(Difficulty.EASY);
            } else if (hard.contains(localX, localY)) {
                load(Difficulty.HARD);
            } else if (signOut.contains(localX, localY)) {
                cloud.signOut();
                showView();
                status.setText("Signed out.");
            }
        } else if (form.getLocalCullHint() != CullHint.Always) {
            if (signIn.contains(localX, localY) || register.contains(localX, localY)) {
                authenticate(register.contains(localX, localY));
            } else if (UiTheme.contains(usernameBox, localX, localY) || UiTheme.contains(passwordBox, localX, localY)) {
                passwordSelected = UiTheme.contains(passwordBox, localX, localY);
                updateFields();
            }
        }
    }

    // color only the buttons that belong to the currently visible panel.
    void hover(float x, float y) {
        float localX = (x - getLocalTranslation().x) / scale;
        float localY = (y - getLocalTranslation().y) / scale;
        back.hover(localX, localY);
        if (rankingsVisible()) {
            easy.hover(localX, localY);
            hard.hover(localX, localY);
            signOut.hover(localX, localY);
        } else if (form.getLocalCullHint() != CullHint.Always) {
            signIn.hover(localX, localY);
            register.hover(localX, localY);
        }
    }

    // send typed letters and editing keys to the chosen text box while the sign-in form is active.
    void key(KeyInputEvent event) {
        if (busy || !event.isPressed() || form.getLocalCullHint() == CullHint.Always) {
            return;
        }
        StringBuilder field = passwordSelected ? password : username;
        char typed = event.getKeyChar();
        switch (event.getKeyCode()) {
            case KeyInput.KEY_TAB -> passwordSelected = !passwordSelected;
            case KeyInput.KEY_RETURN, KeyInput.KEY_NUMPADENTER -> {
                if (passwordSelected) {
                    authenticate(false);
                } else {
                    passwordSelected = true;
                }
            }
            case KeyInput.KEY_BACK -> {
                if (!field.isEmpty()) {
                    field.setLength(field.length() - 1);
                }
            }
            default -> {
                if (passwordSelected && field.length() < 64 && typed >= 32 && typed <= 126) {
                    field.append(typed);
                } else if (!passwordSelected && field.length() < 20
                        && (typed >= 'a' && typed <= 'z' || typed >= 'A' && typed <= 'Z'
                        || typed >= '0' && typed <= '9' || typed == '_')) {
                    field.append(typed);
                }
            }
        }
        updateFields();
    }


    private boolean rankingsVisible() {
        return rankings.getLocalCullHint() != CullHint.Always;
    }

    private void updateFields() {
        usernameText.setText(username.toString());
        passwordText.setText("*".repeat(password.length()));
        usernameBox.getMaterial().setColor("Color", passwordSelected ? UiTheme.WHITE : UiTheme.SOFT_BLUE);
        passwordBox.getMaterial().setColor("Color", passwordSelected ? UiTheme.SOFT_BLUE : UiTheme.WHITE);
    }

    // submit the form in the background and clear the password from the editable field.
    private void authenticate(boolean create) {
        busy = true;
        status.setText(create ? "Creating account..." : "Signing in...");
        var result = cloud.signIn(username.toString(), password.toString(), create);
        for (int i = 0; i < password.length(); i++) {
            password.setCharAt(i, '\0');
        }
        password.setLength(0);
        updateFields();

        result.whenComplete((unused, error) -> game.enqueue(() -> {
            if (getParent() == null) {
                return;
            }
            busy = false;
            if (error == null) {
                showView();
                load(Difficulty.EASY);
            } else {
                status.setText(CloudLeaderboard.errorMessage(error));
            }
        }));
    }


    private void load(Difficulty mode) {
        busy = true;
        easy.style("Easy", mode == Difficulty.EASY ? UiTheme.GOLD : UiTheme.SOFT_BLUE, HOVER, true);
        hard.style("Hard", mode == Difficulty.HARD ? UiTheme.GOLD : UiTheme.SOFT_BLUE, HOVER, true);
        names.setText("");
        scores.setText("");
        times.setText("");
        status.setText("Loading scores...");
        cloud.rankings(mode).whenComplete((entries, error) -> game.enqueue(() -> {
            if (getParent() == null) {
                return;
            }
            busy = false;
            if (error != null) {
                showView();
                status.setText(CloudLeaderboard.errorMessage(error));
                return;
            }

            // assemble one line per player into each of the three columns.
            var nameColumn = new StringBuilder();
            var scoreColumn = new StringBuilder();
            var timeColumn = new StringBuilder();
            int rank = 1;
            for (var entry : entries) {
                nameColumn.append(rank++).append(".  ").append(entry.username()).append('\n');
                scoreColumn.append(entry.score()).append('\n');
                timeColumn.append(RunStats.clock(entry.seconds())).append('\n');
            }
            names.setText(nameColumn.toString());
            scores.setText(scoreColumn.toString());
            times.setText(timeColumn.toString());
            status.setText(entries.isEmpty() ? "No scores yet. Play a game to post yours." : "Signed in as " + cloud.username());
        }));
    }
}
